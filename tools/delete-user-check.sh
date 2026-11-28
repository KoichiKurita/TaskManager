#!/usr/bin/env bash
# ------------------------------------------------------------------
# delete-user-check.sh
# ユーザー削除の確認スクリプト（ローカルのDocker環境に対して、リポジトリのフォルダで実行する）
#
# 確認すること
#   1. ログインしていないと、削除の確認画面は開けない（トップページへ戻される）
#   2. GETでは削除できない（405）・CSRFトークンが無いPOSTでは削除できない（403）
#   3. パスワードが違うと、削除されない
#   4. 正しいパスワードなら、ユーザーとそのタスクが削除され、ログアウトされる
#   5. ほかのユーザーのタスクは、削除されない
#   6. 削除したユーザーでは、ログインできない
#
# 使い方
#   docker compose up -d --build
#   bash tools/delete-user-check.sh
#
# ※本番環境では実行しないこと（テスト用のユーザーが作られ、DBを直接参照するため）
# ------------------------------------------------------------------
set -uo pipefail

BASE="${1:-http://localhost:8080/TaskManager}"
PASS='Passw0rd!'
STAMP="$(date +%s)"
USER_A="delcheck${STAMP}a"		# 削除するユーザー
USER_B="delcheck${STAMP}b"		# 削除しないユーザー（タスクが残ることを確かめる）
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

FAILED=0

check() {
	local label="$1" expected="$2" actual="$3"
	if [[ "$actual" == "$expected" ]]; then
		printf '  OK   %-44s（期待 %s / 実際 %s）\n' "$label" "$expected" "$actual"
	else
		printf '  NG   %-44s（期待 %s / 実際 %s）\n' "$label" "$expected" "$actual"
		FAILED=1
	fi
}

# DBの件数を数える（$1=SQL）
db_count() {
	docker compose exec -T db mysql -u taskmanager -plocalpass links_prog_exercise -N -B -e "$1" 2>/dev/null
}

token() {
	curl -s -b "$1" -c "$1" -A 'delete-user-check' "$BASE/RegisterUserServlet?action=input" \
		| grep -o 'name="csrfToken" value="[^"]*"' | head -1 | sed 's/.*value="\([^"]*\)"/\1/'
}

# CSRFトークンを付けてPOSTし、本文を $WORK/body.html に保存して、ステータスコードを返す
post() {
	local jar="$1" url="$2"; shift 2
	local t; t="$(token "$jar")"
	curl -s -o "$WORK/body.html" -w '%{http_code}' -b "$jar" -c "$jar" -A 'delete-user-check' \
		-X POST "$url" --data-urlencode "csrfToken=$t" "$@"
}

# GETして、「トップへ」（トップページへのリダイレクト）か、ステータスコードを返す
open_page() {
	local code location
	read -r code location < <(curl -s -o "$WORK/body.html" -w '%{http_code} %{redirect_url}\n' -b "$1" -c "$1" -A 'delete-user-check' "$BASE$2")
	if [[ "$code" == 302 && "$location" == *"/TopPageServlet"* ]]; then echo "トップへ"; else echo "$code"; fi
}

# 新規登録して（ログイン状態になる）、タスクを2件登録する（$1=Cookieファイル, $2=ユーザーID）
register_with_tasks() {
	post "$1" "$BASE/RegisterUserServlet" --data-urlencode "user-ID=$2" \
		--data-urlencode "pass-word=$PASS" --data-urlencode "pass-word-confirm=$PASS" >/dev/null
	post "$1" "$BASE/RegisterUserServlet" --data-urlencode "action=register" >/dev/null
	for i in 1 2; do
		post "$1" "$BASE/AddTaskServlet" --data-urlencode "title=削除の確認$i" --data-urlencode "contents=delete-user-check" \
			--data-urlencode "deadline=$(date -d '+7 day' +%F)" --data-urlencode "priority=high" >/dev/null
		post "$1" "$BASE/AddTaskServlet" --data-urlencode "action=register" >/dev/null
	done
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
echo "[準備]"
check "削除するユーザーのタスク" 2 "$(db_count "SELECT COUNT(*) FROM tasks WHERE user_id = '$USER_A'")"
check "削除しないユーザーのタスク" 2 "$(db_count "SELECT COUNT(*) FROM tasks WHERE user_id = '$USER_B'")"

echo
echo "[削除できない場合]"
check "ログインしていないと、確認画面を開けない" "トップへ" "$(open_page "$WORK/anonymous.txt" "/DeleteUserServlet?action=confirm")"
check "ログインしていれば、確認画面を開ける" 200 "$(open_page "$JAR_A" "/DeleteUserServlet?action=confirm")"
check "GETでは削除できない" 405 "$(open_page "$JAR_A" "/DeleteUserServlet?action=delete")"
check "CSRFトークンが無いPOSTでは削除できない" 403 \
	"$(curl -s -o /dev/null -w '%{http_code}' -b "$JAR_A" -X POST "$BASE/DeleteUserServlet" --data 'action=delete' --data-urlencode "pass-word=$PASS")"
code="$(post "$JAR_A" "$BASE/DeleteUserServlet" --data-urlencode "action=delete" --data-urlencode 'pass-word=Wrong-Passw0rd!')"
check "パスワードが違うと、エラーを表示する" "200 エラー" "$code $(grep -q '誤っております' "$WORK/body.html" && echo エラー || echo なし)"
check "パスワードが違うと、ユーザーは削除されない" 1 "$(db_count "SELECT COUNT(*) FROM users WHERE user_id = '$USER_A'")"

echo
echo "[正しいパスワードで削除する]"
code="$(post "$JAR_A" "$BASE/DeleteUserServlet" --data-urlencode "action=delete" --data-urlencode "pass-word=$PASS")"
check "削除の完了画面を表示する" "200 完了" "$code $(grep -q 'ユーザー削除完了' "$WORK/body.html" && echo 完了 || echo なし)"
check "ユーザーが削除される" 0 "$(db_count "SELECT COUNT(*) FROM users WHERE user_id = '$USER_A'")"
check "そのユーザーのタスクも削除される" 0 "$(db_count "SELECT COUNT(*) FROM tasks WHERE user_id = '$USER_A'")"
check "ほかのユーザーのタスクは残る" 2 "$(db_count "SELECT COUNT(*) FROM tasks WHERE user_id = '$USER_B'")"
check "ログアウトされる（タスク一覧を開けない）" "トップへ" "$(open_page "$JAR_A" "/TaskMenuServlet")"
JAR_L="$WORK/login.txt"
post "$JAR_L" "$BASE/LoginServlet" --data-urlencode "user-ID=$USER_A" --data-urlencode "pass-word=$PASS" >/dev/null
check "削除したユーザーでは、ログインできない" "トップへ" "$(open_page "$JAR_L" "/TaskMenuServlet")"

echo
if [[ "$FAILED" == 0 ]]; then
	echo "結果：すべて期待どおりです"
else
	echo "結果：期待と異なる項目があります"
fi
exit "$FAILED"
