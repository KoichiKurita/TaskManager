#!/usr/bin/env bash
# ------------------------------------------------------------------
# task-paging-check.sh
# タスク一覧のページ分け（ページング）の確認スクリプト（ローカルのDocker環境に対して、リポジトリのフォルダで実行する）
#
# 23件のタスク（pageitem01〜23。期限は 1〜23日後）を登録し、1ページ10件で表示されることを確かめる
#   1ページ目：01〜10　2ページ目：11〜20　3ページ目：21〜23
#
# 確認すること
#   1. ページごとに、正しいタスクが表示される（全ページを合わせると、重複も抜けも無い）
#   2. おかしなページ番号は1ページ目、ページ数を超える番号は最後のページになる
#   3. ページのリンクが、並び替え・絞り込みの条件を引き継ぐ
#   4. 完了／未完了を切り替えた後、同じ条件・ページの一覧に戻る（おかしな値はURLに入らない）
#   5. ほかのユーザーのタスクは、件数にも入らない
#
# 使い方
#   docker compose up -d --build
#   bash tools/task-paging-check.sh
#
# ※本番環境では実行しないこと（テスト用のユーザーが作られ、DBを直接参照するため）
# ------------------------------------------------------------------
set -uo pipefail

BASE="${1:-http://localhost:8080/TaskManager}"
PASS='Passw0rd!'
STAMP="$(date +%s)"
USER_A="pagecheck${STAMP}a"
USER_B="pagecheck${STAMP}b"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

FAILED=0

check() {
	local label="$1" expected="$2" actual="$3"
	if [[ "$actual" == "$expected" ]]; then
		printf '  OK   %s\n         （%s）\n' "$label" "$actual"
	else
		printf '  NG   %s\n         期待：%s\n         実際：%s\n' "$label" "$expected" "$actual"
		FAILED=1
	fi
}

db_value() {
	docker compose exec -T db mysql -u taskmanager -plocalpass links_prog_exercise -N -B -e "$1" 2>/dev/null
}

token() {
	curl -s -b "$1" -c "$1" -A 'task-paging-check' "$BASE/RegisterUserServlet?action=input" \
		| grep -o 'name="csrfToken" value="[^"]*"' | head -1 | sed 's/.*value="\([^"]*\)"/\1/'
}

# POSTを送り、リダイレクト先のURLを返す（リダイレクトしないときは、ステータスコードを返す）
post() {
	local jar="$1" url="$2"; shift 2
	local t; t="$(token "$jar")"
	curl -s -o /dev/null -w '%{redirect_url}|%{http_code}' -b "$jar" -c "$jar" -A 'task-paging-check' \
		-X POST "$url" --data-urlencode "csrfToken=$t" "$@" | sed 's/^|//; s/|[0-9]*$//'
}

register() {
	post "$1" "$BASE/RegisterUserServlet" --data-urlencode "user-ID=$2" \
		--data-urlencode "pass-word=$PASS" --data-urlencode "pass-word-confirm=$PASS" >/dev/null
	post "$1" "$BASE/RegisterUserServlet" --data-urlencode "action=register" >/dev/null
}

# タスクを登録する（$1=Cookieファイル, $2=名前, $3=何日後）
add_task() {
	post "$1" "$BASE/AddTaskServlet" --data-urlencode "title=$2" --data-urlencode "contents=task-paging-check" \
		--data-urlencode "deadline=$(date -d "+$3 day" +%F)" --data-urlencode "priority=middle" >/dev/null
	post "$1" "$BASE/AddTaskServlet" --data-urlencode "action=register" >/dev/null
}

# タスク一覧を開き、表示されたタスクの番号を、表示された順に並べて返す（$1=Cookieファイル, $2=クエリ文字列）
shown() {
	curl -s -b "$1" -A 'task-paging-check' "$BASE/TaskMenuServlet$2" \
		| grep -o "pageitem[0-9X][0-9X]*" | sed 's/pageitem//' | tr '\n' ' ' | sed 's/ $//'
}

# 期待する番号の並び（$1〜$2。$1 > $2 なら逆順）
range() {
	if (( $1 <= $2 )); then seq -f '%02g' "$1" "$2"; else seq -f '%02g' "$1" -1 "$2"; fi | tr '\n' ' ' | sed 's/ $//'
}

page_html() {
	curl -s -b "$1" -A 'task-paging-check' "$BASE/TaskMenuServlet$2"
}

echo "対象：$BASE"
if [[ "$(curl -s -o /dev/null -w '%{http_code}' "$BASE/health")" != 200 ]]; then
	echo "アプリに接続できないか、ヘルスチェックがOKになりません。docker compose ps を確認してください。"
	exit 2
fi

JAR_A="$WORK/a.txt"; JAR_B="$WORK/b.txt"
register "$JAR_A" "$USER_A"
register "$JAR_B" "$USER_B"
echo "テスト用のタスクを23件登録しています（少し時間がかかります）..."
for i in $(seq 1 23); do
	add_task "$JAR_A" "pageitem$(printf '%02d' "$i")" "$i"
done
add_task "$JAR_B" pageitemX 1
echo

echo "[ページごとの表示（1ページ10件）]"
check "1ページ目（指定なし）は 01〜10" "$(range 1 10)" "$(shown "$JAR_A" "")"
check "2ページ目は 11〜20" "$(range 11 20)" "$(shown "$JAR_A" "?page=2")"
check "3ページ目は 21〜23" "$(range 21 23)" "$(shown "$JAR_A" "?page=3")"
check "全ページを合わせると、重複も抜けも無い" "$(range 1 23)" \
	"$(for p in 1 2 3; do shown "$JAR_A" "?page=$p"; echo; done | tr '\n' ' ' | tr -s ' ' | sed 's/ $//')"
check "件数の表示" "あり" \
	"$(grep -q '全23件中21〜23件目を表示（3/3ページ）' <<<"$(page_html "$JAR_A" "?page=3" | tr -d '\t\n ')" && echo あり || echo なし)"

echo
echo "[おかしなページ番号]"
check "ページ数を超える番号（page=4）は、最後のページ" "$(range 21 23)" "$(shown "$JAR_A" "?page=4")"
check "数字でない番号（page=abc）は、1ページ目" "$(range 1 10)" "$(shown "$JAR_A" "?page=abc")"
check "0・マイナス（page=0・page=-1）は、1ページ目" "$(range 1 10) / $(range 1 10)" \
	"$(shown "$JAR_A" "?page=0") / $(shown "$JAR_A" "?page=-1")"
check "SQLの断片（page=1 OR 1=1）は、1ページ目" "$(range 1 10)" "$(shown "$JAR_A" "?page=1%20OR%201%3D1")"

echo
echo "[条件の引き継ぎ]"
check "期限が遠い順の2ページ目は 13〜04" "$(range 13 4)" "$(shown "$JAR_A" "?sort=deadline_desc&page=2")"
check "期限が遠い順の1ページ目の「次へ」は、並び順を引き継ぐ" "あり" \
	"$(grep -q 'href="TaskMenuServlet?sort=deadline_desc&status=all&priority=all&page=2">次へ' <<<"$(page_html "$JAR_A" "?sort=deadline_desc")" && echo あり || echo なし)"
# 01〜05 を完了にする（未完了は 06〜23 の18件 → 2ページ）
for i in 01 02 03 04 05; do
	id="$(db_value "SELECT task_id FROM tasks WHERE user_id = '$USER_A' AND title = 'pageitem$i'")"
	post "$JAR_A" "$BASE/CompleteTaskServlet" --data-urlencode "taskId=$id" --data-urlencode "completed=true" >/dev/null
done
check "未完了だけの2ページ目は 16〜23" "$(range 16 23)" "$(shown "$JAR_A" "?status=incomplete&page=2")"
check "未完了だけの3ページ目（ページ数を超える）は、最後の2ページ目" "$(range 16 23)" "$(shown "$JAR_A" "?status=incomplete&page=3")"

echo
echo "[完了の切り替え後の戻り先]"
ID_20="$(db_value "SELECT task_id FROM tasks WHERE user_id = '$USER_A' AND title = 'pageitem20'")"
check "同じ条件・ページの一覧に戻る" "$BASE/TaskMenuServlet?sort=deadline_desc&status=incomplete&priority=all&page=2" \
	"$(post "$JAR_A" "$BASE/CompleteTaskServlet" --data-urlencode "taskId=$ID_20" --data-urlencode "completed=true" \
		--data-urlencode "sort=deadline_desc" --data-urlencode "status=incomplete" --data-urlencode "priority=all" --data-urlencode "page=2")"
check "おかしな値は、URLに入らない（既定の条件の1ページ目）" "$BASE/TaskMenuServlet?sort=deadline_asc&status=all&priority=all&page=1" \
	"$(post "$JAR_A" "$BASE/CompleteTaskServlet" --data-urlencode "taskId=$ID_20" --data-urlencode "completed=false" \
		--data-urlencode "sort=//evil.example.com" --data-urlencode "status=all
Set-Cookie: a=b" --data-urlencode "page=https://evil.example.com")"

echo
echo "[ほかのユーザー]"
check "ほかのユーザーのタスク（X）は、件数にも入らない" "あり" \
	"$(grep -q '全23件中1〜10件目を表示（1/3ページ）' <<<"$(page_html "$JAR_A" "" | tr -d '\t\n ')" && echo あり || echo なし)"
check "1ページに収まるときは、ページ移動を出さない" "なし" \
	"$(grep -q 'class="pagination"' <<<"$(page_html "$JAR_B" "")" && echo あり || echo なし)"

echo
if [[ "$FAILED" == 0 ]]; then
	echo "結果：すべて期待どおりです"
else
	echo "結果：期待と異なる項目があります"
fi
exit "$FAILED"
