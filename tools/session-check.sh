#!/usr/bin/env bash
# ------------------------------------------------------------------
# session-check.sh
# セッション管理の確認スクリプト（ローカルのDocker環境に対して実行する）
#
# 確認すること
#   1. セッション固定攻撃：ログイン前のセッションIDが、ログイン後に使えなくなること
#   2. セッションIDのCookie（JSESSIONID）に HttpOnly・Secure・SameSite=Lax が付いていること
#   3. セッションIDがURLに埋め込まれない（;jsessionid=...）こと
#   4. ログアウト後は、そのセッションIDが使えなくなること
#
# 使い方
#   docker compose up -d --build
#   bash tools/session-check.sh
#   bash tools/session-check.sh http://localhost:8080/TaskManager
#
# ※本番環境では実行しないこと（テスト用のユーザーが作られるため）
# ------------------------------------------------------------------
set -uo pipefail

BASE="${1:-http://localhost:8080/TaskManager}"
PASS='Passw0rd!'
USER_ID='authzalice01'	# authz-check.sh と同じテスト用ユーザー
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

FAILED=0

check() {
	local label="$1" expected="$2" actual="$3"
	if [[ "$actual" == "$expected" ]]; then
		printf '  OK   %-46s（期待 %s / 実際 %s）\n' "$label" "$expected" "$actual"
	else
		printf '  NG   %-46s（期待 %s / 実際 %s）\n' "$label" "$expected" "$actual"
		FAILED=1
	fi
}

# Cookieファイル（Netscape形式）から JSESSIONID の値を取り出す
session_id() {
	awk '$6 == "JSESSIONID" { print $7 }' "$1" | tail -1
}

# 画面のフォームに埋め込まれたCSRFトークンを取り出す（$1=Cookieファイル）
# 新規登録画面から取る。ログイン画面を開くと AutoDeleteRegisterUserFilter が
# 登録途中のユーザー情報（registerUser）をセッションから消し、登録が失敗するため
token() {
	curl -s -b "$1" -c "$1" -A 'session-check' "$BASE/RegisterUserServlet?action=input" \
		| grep -o 'name="csrfToken" value="[^"]*"' | head -1 | sed 's/.*value="\([^"]*\)"/\1/'
}

# 指定したセッションIDだけを付けて、ステータスコードを返す（攻撃者の視点）
status_with_id() {
	curl -s -o /dev/null -w '%{http_code}' -A 'session-check' -H "Cookie: JSESSIONID=$1" "$2"
}

echo "対象：$BASE"
echo

JAR="$WORK/victim.txt"

# テスト用ユーザーが無ければ登録しておく（登録済みなら失敗するが、無視してよい）
curl -s -o /dev/null -c "$JAR" -b "$JAR" -X POST "$BASE/RegisterUserServlet" \
	--data-urlencode "csrfToken=$(token "$JAR")" \
	--data-urlencode "user-ID=$USER_ID" --data-urlencode "pass-word=$PASS" \
	--data-urlencode "pass-word-confirm=$PASS"
curl -s -o /dev/null -c "$JAR" -b "$JAR" -X POST "$BASE/RegisterUserServlet" \
	--data-urlencode "csrfToken=$(token "$JAR")" --data-urlencode "action=register"
rm -f "$JAR"

# ---- 1. ログイン前のセッションIDを取得（攻撃者が用意して、相手に使わせるID） ----
curl -s -o "$WORK/login_form.html" -D "$WORK/h_before.txt" -c "$JAR" -b "$JAR" -A 'session-check' "$BASE/LoginServlet"
BEFORE_ID="$(session_id "$JAR")"
if [[ -z "$BEFORE_ID" ]]; then
	echo "エラー：ログイン画面でセッションIDを取得できませんでした（アプリが起動しているか確認してください）"
	exit 2
fi

# ---- 2. そのセッションIDのまま、相手（被害者）がログインする ----
LOGIN_TOKEN="$(grep -o 'name="csrfToken" value="[^"]*"' "$WORK/login_form.html" | head -1 | sed 's/.*value="\([^"]*\)"/\1/')"
curl -s -o /dev/null -D "$WORK/h_login.txt" -c "$JAR" -b "$JAR" -A 'session-check' -X POST "$BASE/LoginServlet" \
	--data-urlencode "csrfToken=$LOGIN_TOKEN" \
	--data-urlencode "user-ID=$USER_ID" --data-urlencode "pass-word=$PASS"
AFTER_ID="$(session_id "$JAR")"

echo "[セッション固定攻撃]"
echo "  ログイン前のセッションID：${BEFORE_ID:0:8}..."
echo "  ログイン後のセッションID：${AFTER_ID:0:8}..."
if [[ "$BEFORE_ID" != "$AFTER_ID" ]]; then
	check "ログインでセッションIDが変わる" "変わる" "変わる"
else
	check "ログインでセッションIDが変わる" "変わる" "変わらない"
fi
check "本人は新しいIDでタスク一覧を開ける" 200 "$(status_with_id "$AFTER_ID" "$BASE/TaskMenuServlet")"
# 302 = ログインしていないので、トップページへリダイレクトされる
check "攻撃者はログイン前のIDでは入れない" 302 "$(status_with_id "$BEFORE_ID" "$BASE/TaskMenuServlet")"

# ---- 3. Cookieの属性 ----
echo
echo "[セッションIDのCookieの属性]"
SET_COOKIE="$(grep -i '^set-cookie: *JSESSIONID=' "$WORK/h_before.txt" | tail -1 | tr -d '\r')"
echo "  ${SET_COOKIE}"
for attr in HttpOnly Secure 'SameSite=Lax'; do
	if grep -qi "; *${attr}" <<<"$SET_COOKIE"; then
		check "Cookieに ${attr} が付いている" "あり" "あり"
	else
		check "Cookieに ${attr} が付いている" "あり" "なし"
	fi
done

# ---- 4. URLにセッションIDが埋め込まれていない ----
echo
echo "[URLへの埋め込み]"
# Cookieを使わないブラウザを想定して、Cookie無しでログイン画面を取得する
curl -s -A 'session-check' "$BASE/LoginServlet" > "$WORK/no_cookie.html"
if grep -qi 'jsessionid=' "$WORK/no_cookie.html"; then
	check "画面のURLに ;jsessionid= が含まれない" "含まれない" "含まれる"
else
	check "画面のURLに ;jsessionid= が含まれない" "含まれない" "含まれない"
fi

# ---- 5. ログアウト後は使えない ----
echo
echo "[ログアウト]"
curl -s -o /dev/null -c "$JAR" -b "$JAR" -A 'session-check' -X POST "$BASE/LogoutServlet" \
	--data-urlencode "csrfToken=$(token "$JAR")" --data-urlencode "action=logout"
check "ログアウト後、そのIDでは入れない" 302 "$(status_with_id "$AFTER_ID" "$BASE/TaskMenuServlet")"

echo
if [[ "$FAILED" == 0 ]]; then
	echo "結果：すべて期待どおりです"
else
	echo "結果：期待と異なる項目があります"
fi
exit "$FAILED"
