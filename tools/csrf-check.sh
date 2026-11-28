#!/usr/bin/env bash
# ------------------------------------------------------------------
# csrf-check.sh
# CSRF対策の確認スクリプト（ローカルのDocker環境に対して実行する）
#
# 確認すること
#   1. データを変更する操作は、GETでは実行できない（405）
#   2. CSRFトークンが無い・違うPOSTは拒否される（403）
#   3. 正しいトークンを付けたPOSTは受け付けられる
#   4. 画面の再読み込みなどで同じPOSTをもう一度送っても、二重に登録されない
#   5. 日本語の入力が文字化けしない（CSRFフィルターが文字コードより先に動いても問題ない）
#   6. ログインでCSRFトークンが新しくなる
#
# 使い方
#   docker compose up -d --build
#   bash tools/csrf-check.sh
#
# ※本番環境では実行しないこと（テスト用のユーザーとタスクが作られるため）
# ------------------------------------------------------------------
set -uo pipefail

BASE="${1:-http://localhost:8080/TaskManager}"
PASS='Passw0rd!'
USER_ID='authzalice01'	# authz-check.sh と同じテスト用ユーザー
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
JAR="$WORK/jar.txt"

FAILED=0

check() {
	local label="$1" expected="$2" actual="$3"
	if [[ "$actual" == "$expected" ]]; then
		printf '  OK   %-50s（期待 %s / 実際 %s）\n' "$label" "$expected" "$actual"
	else
		printf '  NG   %-50s（期待 %s / 実際 %s）\n' "$label" "$expected" "$actual"
		FAILED=1
	fi
}

# 画面のフォームに埋め込まれたCSRFトークンを取り出す（新規登録画面から取る）
# ※ログイン画面は使わない：ログイン画面を開くと AutoDeleteRegisterUserFilter が
#   登録途中のユーザー情報（registerUser）をセッションから消し、登録が失敗するため
token() {
	curl -s -b "$JAR" -c "$JAR" -A 'csrf-check' "$BASE/RegisterUserServlet?action=input" \
		| grep -o 'name="csrfToken" value="[^"]*"' | head -1 | sed 's/.*value="\([^"]*\)"/\1/'
}

# ステータスコードを返す
status() {
	curl -s -o /dev/null -w '%{http_code}' -b "$JAR" -c "$JAR" -A 'csrf-check' "$@"
}

# 正しいトークンを付けてPOSTし、ステータスコードを返す（$1=URL, 残り=curlの引数）
post() {
	local url="$1"; shift
	local t; t="$(token)"
	status -X POST "$url" --data-urlencode "csrfToken=$t" "$@"
}

echo "対象：$BASE"
echo

# ---- 準備：テスト用ユーザーでログイン ----
post "$BASE/RegisterUserServlet" --data-urlencode "user-ID=$USER_ID" \
	--data-urlencode "pass-word=$PASS" --data-urlencode "pass-word-confirm=$PASS" >/dev/null
post "$BASE/RegisterUserServlet" --data-urlencode "action=register" >/dev/null
TOKEN_BEFORE_LOGIN="$(token)"
post "$BASE/LoginServlet" --data-urlencode "user-ID=$USER_ID" --data-urlencode "pass-word=$PASS" >/dev/null
TOKEN_AFTER_LOGIN="$(token)"
if [[ "$(status "$BASE/TaskMenuServlet")" != "200" ]]; then
	echo "エラー：ログインできませんでした（アプリが起動しているか確認してください）"
	exit 2
fi

# ---- 1. GETではデータを変更できない ----
echo "[GETによるデータの変更（罠のリンクや画像から送られる想定）]"
check "GET AddTaskServlet?action=register" 405 "$(status "$BASE/AddTaskServlet?action=register")"
check "GET EditTaskServlet?action=register" 405 "$(status "$BASE/EditTaskServlet?action=register")"
check "GET DeleteTaskServlet?action=delete" 405 "$(status "$BASE/DeleteTaskServlet?action=delete")"
check "GET EditPassWordServlet?action=register" 405 "$(status "$BASE/EditPassWordServlet?action=register")"
check "GET RegisterUserServlet?action=register" 405 "$(status "$BASE/RegisterUserServlet?action=register")"
check "GET LogoutServlet?action=logout" 405 "$(status "$BASE/LogoutServlet?action=logout")"
check "GETでのログアウトの後も、ログインしたまま" 200 "$(status "$BASE/TaskMenuServlet")"

# ---- 2. トークンが無い・違うPOSTは拒否される ----
DEADLINE="$(date -d '+7 day' +%F)"
TITLE="CSRF確認用タスク-$(date +%s)"
TASK_ARGS=(--data-urlencode "title=$TITLE" --data-urlencode "contents=日本語の内容" \
	--data-urlencode "deadline=$DEADLINE" --data-urlencode "priority=high")
echo
echo "[CSRFトークンの検証（罠のページのフォームから送られる想定）]"
check "トークン無しでタスクの入力を送信" 403 "$(status -X POST "$BASE/AddTaskServlet" "${TASK_ARGS[@]}")"
check "違うトークンでタスクの入力を送信" 403 \
	"$(status -X POST "$BASE/AddTaskServlet" --data-urlencode "csrfToken=attacker-guess" "${TASK_ARGS[@]}")"
check "トークン無しでログアウトを送信" 403 "$(status -X POST "$BASE/LogoutServlet" --data-urlencode "action=logout")"

# ---- 3. 正しいトークンなら受け付けられる。4. 二重送信されない ----
echo
echo "[正しいトークンでの操作]"
check "正しいトークンでタスクの入力を送信（確認画面へ）" 200 "$(post "$BASE/AddTaskServlet" "${TASK_ARGS[@]}")"
check "正しいトークンで登録" 200 "$(post "$BASE/AddTaskServlet" --data-urlencode "action=register")"
check "同じ登録をもう一度送信（再読み込みの想定）" 400 "$(post "$BASE/AddTaskServlet" --data-urlencode "action=register")"

TASK_LIST="$(curl -s -b "$JAR" -c "$JAR" -A 'csrf-check' "$BASE/TaskMenuServlet")"
COUNT="$(grep -o "$TITLE" <<<"$TASK_LIST" | wc -l)"
check "登録したタスクが1件だけある（二重登録されていない）" 1 "$COUNT"

# ---- 5. 日本語が文字化けしない ----
if [[ "$COUNT" -ge 1 ]]; then
	check "日本語のタスク名が文字化けしない" "そのまま" "そのまま"
else
	check "日本語のタスク名が文字化けしない" "そのまま" "見つからない"
fi

# 後片付け：登録したタスクを削除する
TASK_ID="$(grep -o 'taskId=[0-9]*' <<<"$TASK_LIST" | cut -d= -f2 | sort -n | tail -1)"
if [[ -n "$TASK_ID" ]]; then
	status "$BASE/DeleteTaskServlet?action=confirm&taskId=$TASK_ID" >/dev/null
	check "正しいトークンで削除" 200 "$(post "$BASE/DeleteTaskServlet" --data-urlencode "action=delete")"
fi

# ---- 6. ログインでトークンが新しくなる ----
echo
echo "[ログインとトークン]"
if [[ -n "$TOKEN_BEFORE_LOGIN" && "$TOKEN_BEFORE_LOGIN" != "$TOKEN_AFTER_LOGIN" ]]; then
	check "ログインでCSRFトークンが変わる" "変わる" "変わる"
else
	check "ログインでCSRFトークンが変わる" "変わる" "変わらない"
fi
check "正しいトークンでログアウト" 200 "$(post "$BASE/LogoutServlet" --data-urlencode "action=logout")"
check "ログアウト後はタスク一覧に入れない" 302 "$(status "$BASE/TaskMenuServlet")"

echo
if [[ "$FAILED" == 0 ]]; then
	echo "結果：すべて期待どおりです"
else
	echo "結果：期待と異なる項目があります"
fi
exit "$FAILED"
