#!/usr/bin/env bash
# ------------------------------------------------------------------
# password-check.sh
# パスワードの保存方式の確認スクリプト（ローカルのDocker環境に対して、リポジトリのフォルダで実行する）
#
# 確認すること
#   1. 既存ユーザー（旧方式）が、ログインすると新方式（PBKDF2）に移行されること
#   2. 移行後も同じパスワードでログインでき、違うパスワードでは失敗すること
#   3. 新規登録したユーザーは、最初から新方式で保存されること
#   4. パスワード変更で、現在のパスワードをDBのハッシュ値と照合していること
#   5. ログイン中にログイン画面を開いても、パスワードがHTMLに埋め込まれないこと
#
# 使い方
#   docker compose up -d --build
#   bash tools/password-check.sh
#
# ※本番環境では実行しないこと（テスト用のユーザーが作られ、DBを直接参照するため）
# ------------------------------------------------------------------
set -uo pipefail

BASE="${1:-http://localhost:8080/TaskManager}"
PASS='Passw0rd!'
USER_ID='authzalice01'					# authz-check.sh などで作られる既存のテスト用ユーザー
NEW_USER="pwcheck$(date +%s)"			# このスクリプトで新しく作るユーザー
NEW_PASS='N3w-Passw0rd!'
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

FAILED=0

check() {
	local label="$1" expected="$2" actual="$3"
	if [[ "$actual" == "$expected" ]]; then
		printf '  OK   %-52s（期待 %s / 実際 %s）\n' "$label" "$expected" "$actual"
	else
		printf '  NG   %-52s（期待 %s / 実際 %s）\n' "$label" "$expected" "$actual"
		FAILED=1
	fi
}

# DBに保存されている値の方式（先頭14文字が pbkdf2_sha256$ なら新方式）
stored_format() {
	local v
	v="$(docker compose exec -T db mysql -u taskmanager -plocalpass links_prog_exercise -N -B \
		-e "SELECT LEFT(pass_word, 14) FROM users WHERE user_id = '$1'" 2>/dev/null)"
	case "$v" in
		'pbkdf2_sha256$') echo "新方式" ;;
		'') echo "ユーザーなし" ;;
		*) echo "旧方式" ;;
	esac
}

token() {
	curl -s -b "$1" -c "$1" -A 'password-check' "$BASE/RegisterUserServlet?action=input" \
		| grep -o 'name="csrfToken" value="[^"]*"' | head -1 | sed 's/.*value="\([^"]*\)"/\1/'
}

# CSRFトークンを付けてPOSTし、本文を返す（$1=Cookieファイル, $2=URL, 残り=curlの引数）
post() {
	local jar="$1" url="$2"; shift 2
	local t; t="$(token "$jar")"
	curl -s -b "$jar" -c "$jar" -A 'password-check' -X POST "$url" --data-urlencode "csrfToken=$t" "$@"
}

# ログインを試し、タスク一覧に入れるか（200）で成否を返す
login_status() {
	local jar="$WORK/$1-$RANDOM.txt"
	post "$jar" "$BASE/LoginServlet" --data-urlencode "user-ID=$1" --data-urlencode "pass-word=$2" >/dev/null
	curl -s -o /dev/null -w '%{http_code}' -b "$jar" -A 'password-check' "$BASE/TaskMenuServlet"
}

echo "対象：$BASE"
echo

# ---- 1・2. 既存ユーザーの移行 ----
echo "[既存ユーザーの移行（$USER_ID）]"
JAR="$WORK/setup.txt"
post "$JAR" "$BASE/RegisterUserServlet" --data-urlencode "user-ID=$USER_ID" \
	--data-urlencode "pass-word=$PASS" --data-urlencode "pass-word-confirm=$PASS" >/dev/null
post "$JAR" "$BASE/RegisterUserServlet" --data-urlencode "action=register" >/dev/null
echo "  ログイン前の保存方式：$(stored_format "$USER_ID")（PR⑦より前に作ったユーザーなら「旧方式」）"
check "違うパスワードではログインできない" 302 "$(login_status "$USER_ID" 'Wrong-Passw0rd!')"
check "正しいパスワードでログインできる" 200 "$(login_status "$USER_ID" "$PASS")"
check "ログイン後の保存方式" "新方式" "$(stored_format "$USER_ID")"
check "新方式になった後も、同じパスワードでログインできる" 200 "$(login_status "$USER_ID" "$PASS")"
check "新方式になった後も、違うパスワードではログインできない" 302 "$(login_status "$USER_ID" 'Wrong-Passw0rd!')"

# ---- 3. 新規登録は最初から新方式 ----
echo
echo "[新規登録（$NEW_USER）]"
JAR="$WORK/new.txt"
post "$JAR" "$BASE/RegisterUserServlet" --data-urlencode "user-ID=$NEW_USER" \
	--data-urlencode "pass-word=$PASS" --data-urlencode "pass-word-confirm=$PASS" >/dev/null
post "$JAR" "$BASE/RegisterUserServlet" --data-urlencode "action=register" >/dev/null
check "登録直後の保存方式" "新方式" "$(stored_format "$NEW_USER")"

# ---- 5. ログイン中のログイン画面にパスワードが埋め込まれない ----
if curl -s -b "$JAR" -A 'password-check' "$BASE/LoginServlet" | grep -qF "$PASS"; then
	check "ログイン中にログイン画面を開いても、パスワードが埋め込まれない" "埋め込まれない" "埋め込まれている"
else
	check "ログイン中にログイン画面を開いても、パスワードが埋め込まれない" "埋め込まれない" "埋め込まれない"
fi

# ---- 4. パスワード変更（現在のパスワードはDBと照合する） ----
echo
echo "[パスワード変更（$NEW_USER）]"
BODY="$(post "$JAR" "$BASE/EditPassWordServlet" --data-urlencode "current-pass-word=Wrong-Passw0rd!" \
	--data-urlencode "new-pass-word=$NEW_PASS" --data-urlencode "new-pass-word-confirm=$NEW_PASS")"
if grep -q '現在のパスワードが誤って' <<<"$BODY"; then
	check "現在のパスワードが違うと、変更できない" "エラー表示" "エラー表示"
else
	check "現在のパスワードが違うと、変更できない" "エラー表示" "エラーなし"
fi
post "$JAR" "$BASE/EditPassWordServlet" --data-urlencode "current-pass-word=$PASS" \
	--data-urlencode "new-pass-word=$NEW_PASS" --data-urlencode "new-pass-word-confirm=$NEW_PASS" >/dev/null
post "$JAR" "$BASE/EditPassWordServlet" --data-urlencode "action=register" >/dev/null
check "変更後のパスワードでログインできる" 200 "$(login_status "$NEW_USER" "$NEW_PASS")"
check "変更前のパスワードではログインできない" 302 "$(login_status "$NEW_USER" "$PASS")"
check "変更後の保存方式" "新方式" "$(stored_format "$NEW_USER")"

echo
if [[ "$FAILED" == 0 ]]; then
	echo "結果：すべて期待どおりです"
else
	echo "結果：期待と異なる項目があります"
fi
exit "$FAILED"
