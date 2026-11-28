#!/usr/bin/env bash
# ------------------------------------------------------------------
# edit-user-id-check.sh
# ユーザID変更の確認スクリプト（ローカルのDocker環境に対して、リポジトリのフォルダで実行する）
#
# 確認すること
#   1. ログインしていないと、入力画面は開けない・GETやCSRFトークンの無いPOSTでは変更できない
#   2. パスワードが違う・使えない文字・今と同じ・すでに使われている（大文字・小文字の違いを含む）場合は、変更されない
#   3. 正しく入力すれば、ユーザIDとそのユーザーのタスクの持ち主が変わり、ほかのユーザーは変わらない
#   4. 変更の後は、セッションIDが変わり、ログインしたまま使える
#   5. 古いユーザIDではログインできず、新しいユーザIDでログインできる
#
# 使い方
#   docker compose up -d --build
#   bash tools/edit-user-id-check.sh
#
# ※本番環境では実行しないこと（テスト用のユーザーが作られ、DBを直接参照するため）
# ------------------------------------------------------------------
set -uo pipefail

BASE="${1:-http://localhost:8080/TaskManager}"
PASS='Passw0rd!'
STAMP="$(date +%s)"
USER_A="idcheck${STAMP}a"		# ユーザIDを変更するユーザー
USER_B="idcheck${STAMP}b"		# 変更しないユーザー（このユーザIDには変更できないことも確かめる）
NEW_ID="idcheck${STAMP}new"		# 変更後のユーザID
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

FAILED=0

check() {
	local label="$1" expected="$2" actual="$3"
	if [[ "$actual" == "$expected" ]]; then
		printf '  OK   %-48s（期待 %s / 実際 %s）\n' "$label" "$expected" "$actual"
	else
		printf '  NG   %-48s（期待 %s / 実際 %s）\n' "$label" "$expected" "$actual"
		FAILED=1
	fi
}

db_count() {
	docker compose exec -T db mysql -u taskmanager -plocalpass links_prog_exercise -N -B -e "$1" 2>/dev/null
}

token() {
	curl -s -b "$1" -c "$1" -A 'edit-user-id-check' "$BASE/RegisterUserServlet?action=input" \
		| grep -o 'name="csrfToken" value="[^"]*"' | head -1 | sed 's/.*value="\([^"]*\)"/\1/'
}

post() {
	local jar="$1" url="$2"; shift 2
	local t; t="$(token "$jar")"
	curl -s -o "$WORK/body.html" -w '%{http_code}' -b "$jar" -c "$jar" -A 'edit-user-id-check' \
		-X POST "$url" --data-urlencode "csrfToken=$t" "$@"
}

open_page() {
	local code location
	read -r code location < <(curl -s -o "$WORK/body.html" -w '%{http_code} %{redirect_url}\n' -b "$1" -c "$1" -A 'edit-user-id-check' "$BASE$2")
	if [[ "$code" == 302 && "$location" == *"/TopPageServlet"* ]]; then echo "トップへ"; else echo "$code"; fi
}

session_id() {
	awk '$6 == "JSESSIONID" {print $7}' "$1" | tail -1
}

register_with_tasks() {
	post "$1" "$BASE/RegisterUserServlet" --data-urlencode "user-ID=$2" \
		--data-urlencode "pass-word=$PASS" --data-urlencode "pass-word-confirm=$PASS" >/dev/null
	post "$1" "$BASE/RegisterUserServlet" --data-urlencode "action=register" >/dev/null
	for i in 1 2; do
		post "$1" "$BASE/AddTaskServlet" --data-urlencode "title=ID変更の確認$i" --data-urlencode "contents=edit-user-id-check" \
			--data-urlencode "deadline=$(date -d '+7 day' +%F)" --data-urlencode "priority=high" >/dev/null
		post "$1" "$BASE/AddTaskServlet" --data-urlencode "action=register" >/dev/null
	done
}

# ユーザIDの変更を送り、「エラーの文言の一部」か「完了」を返す（$1=新しいユーザID, $2=パスワード）
edit_id() {
	post "$JAR_A" "$BASE/EditUserIdServlet" --data-urlencode "action=edit" \
		--data-urlencode "new-user-ID=$1" --data-urlencode "pass-word=$2" >/dev/null
	if grep -q 'ユーザID変更完了' "$WORK/body.html"; then echo "完了"
	elif grep -q 'パスワードが誤って' "$WORK/body.html"; then echo "パスワード"
	elif grep -q 'すでに使われて' "$WORK/body.html"; then echo "使用済み"
	elif grep -q '今のユーザIDと同じ' "$WORK/body.html"; then echo "同じ"
	elif grep -q '半角英数字と' "$WORK/body.html"; then echo "使えない文字"
	else echo "不明"; fi
}

echo "対象：$BASE"
if [[ "$(curl -s -o /dev/null -w '%{http_code}' "$BASE/health")" != 200 ]]; then
	echo "アプリに接続できないか、ヘルスチェックがOKになりません。docker compose ps を確認してください。"
	exit 2
fi
echo

JAR_A="$WORK/a.txt"; JAR_B="$WORK/b.txt"
register_with_tasks "$JAR_A" "$USER_A"
register_with_tasks "$JAR_B" "$USER_B"

echo "[変更できない場合]"
check "ログインしていないと、入力画面を開けない" "トップへ" "$(open_page "$WORK/anonymous.txt" "/EditUserIdServlet?action=input")"
check "ログインしていれば、入力画面を開ける" 200 "$(open_page "$JAR_A" "/EditUserIdServlet?action=input")"
check "GETでは変更できない" 405 "$(open_page "$JAR_A" "/EditUserIdServlet?action=edit")"
check "CSRFトークンが無いPOSTでは変更できない" 403 \
	"$(curl -s -o /dev/null -w '%{http_code}' -b "$JAR_A" -X POST "$BASE/EditUserIdServlet" --data 'action=edit' --data-urlencode "new-user-ID=$NEW_ID" --data-urlencode "pass-word=$PASS")"
check "パスワードが違う" "パスワード" "$(edit_id "$NEW_ID" 'Wrong-Passw0rd!')"
check "使えない文字（記号）" "使えない文字" "$(edit_id "idcheck.${STAMP}" "$PASS")"
check "今のユーザIDと同じ" "同じ" "$(edit_id "$USER_A" "$PASS")"
check "ほかのユーザーが使っている" "使用済み" "$(edit_id "$USER_B" "$PASS")"
check "ほかのユーザーが使っている（大文字に変えても同じ）" "使用済み" "$(edit_id "${USER_B^^}" "$PASS")"
check "ここまでは、ユーザIDは変わっていない" 1 "$(db_count "SELECT COUNT(*) FROM users WHERE user_id = '$USER_A'")"

echo
echo "[正しく入力して変更する（$USER_A → $NEW_ID）]"
before_sid="$(session_id "$JAR_A")"
check "変更の完了画面を表示する" "完了" "$(edit_id "$NEW_ID" "$PASS")"
check "古いユーザIDのユーザーはいない" 0 "$(db_count "SELECT COUNT(*) FROM users WHERE user_id = '$USER_A'")"
check "新しいユーザIDのユーザーがいる" 1 "$(db_count "SELECT COUNT(*) FROM users WHERE BINARY user_id = '$NEW_ID'")"
check "タスクの持ち主も、新しいユーザIDになる" 2 "$(db_count "SELECT COUNT(*) FROM tasks WHERE user_id = '$NEW_ID'")"
check "古いユーザIDのタスクは残っていない" 0 "$(db_count "SELECT COUNT(*) FROM tasks WHERE user_id = '$USER_A'")"
check "ほかのユーザーのタスクは変わらない" 2 "$(db_count "SELECT COUNT(*) FROM tasks WHERE user_id = '$USER_B'")"
check "セッションIDが変わる" "変わった" "$([[ -n "$before_sid" && "$(session_id "$JAR_A")" != "$before_sid" ]] && echo 変わった || echo 変わらない)"
check "ログインしたまま、タスク一覧を開ける" 200 "$(open_page "$JAR_A" "/TaskMenuServlet")"

echo
echo "[ログイン]"
J1="$WORK/old.txt"; J2="$WORK/new.txt"
post "$J1" "$BASE/LoginServlet" --data-urlencode "user-ID=$USER_A" --data-urlencode "pass-word=$PASS" >/dev/null
check "古いユーザIDでは、ログインできない" "トップへ" "$(open_page "$J1" "/TaskMenuServlet")"
post "$J2" "$BASE/LoginServlet" --data-urlencode "user-ID=$NEW_ID" --data-urlencode "pass-word=$PASS" >/dev/null
check "新しいユーザIDで、同じパスワードでログインできる" 200 "$(open_page "$J2" "/TaskMenuServlet")"

echo
if [[ "$FAILED" == 0 ]]; then
	echo "結果：すべて期待どおりです"
else
	echo "結果：期待と異なる項目があります"
fi
exit "$FAILED"
