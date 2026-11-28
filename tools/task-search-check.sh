#!/usr/bin/env bash
# ------------------------------------------------------------------
# task-search-check.sh
# タスクのキーワード検索の確認スクリプト（ローカルのDocker環境に対して、リポジトリのフォルダで実行する）
#
# テスト用のタスク（ユーザーA。期限は A が1日後 … F が6日後なので、表示は A→F の順）
#   A：タスク名「searchA-買い物」  内容「牛乳と卵」
#   B：タスク名「searchB-会議資料」内容「10%値上げの説明」
#   C：タスク名「searchC-メモ_下線」内容「特になし」
#   D：タスク名「searchD-メモ」    内容「<b>太字</b>」
#   E：タスク名「searchE-記号」    内容「a&b」
#   F：タスク名「searchF-Meeting」 内容「english」
#   X：ユーザーBのタスク「searchX-会議」（ユーザーAの検索には出ない）
#
# 確認すること
#   1. タスク名・タスク内容に含むタスクが見つかる（大文字・小文字は区別しない）
#   2. % や _ は「何でもよい文字」ではなく、ただの文字として探す
#   3. < や & も、入力した文字のまま探せる（#78 で、入力のまま保存するようにしたため）
#   4. 並び替え・絞り込みと組み合わせられ、完了の切り替え後もキーワードを引き継ぐ
#   5. キーワードは、画面にエスケープして表示する（XSSにならない）
#
# 使い方
#   docker compose up -d --build --force-recreate app && sleep 20
#   bash tools/task-search-check.sh
#
# ※本番環境では実行しないこと（テスト用のユーザーが作られ、DBを直接参照するため）
# ------------------------------------------------------------------
set -uo pipefail

BASE="${1:-http://localhost:8080/TaskManager}"
PASS='Passw0rd!'
STAMP="$(date +%s)"
USER_A="searchcheck${STAMP}a"
USER_B="searchcheck${STAMP}b"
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

db_value() {
	docker compose exec -T db mysql -u taskmanager -plocalpass links_prog_exercise -N -B -e "$1" 2>/dev/null
}

token() {
	curl -s -b "$1" -c "$1" -A 'task-search-check' "$BASE/RegisterUserServlet?action=input" \
		| grep -o 'name="csrfToken" value="[^"]*"' | head -1 | sed 's/.*value="\([^"]*\)"/\1/'
}

# POSTを送り、リダイレクト先のURLを返す（リダイレクトしないときは、ステータスコードを返す）
post() {
	local jar="$1" url="$2"; shift 2
	local t; t="$(token "$jar")"
	curl -s -o /dev/null -w '%{redirect_url}|%{http_code}' -b "$jar" -c "$jar" -A 'task-search-check' \
		-X POST "$url" --data-urlencode "csrfToken=$t" "$@" | sed 's/^|//; s/|[0-9]*$//'
}

register() {
	post "$1" "$BASE/RegisterUserServlet" --data-urlencode "user-ID=$2" \
		--data-urlencode "pass-word=$PASS" --data-urlencode "pass-word-confirm=$PASS" >/dev/null
	post "$1" "$BASE/RegisterUserServlet" --data-urlencode "action=register" >/dev/null
}

# タスクを登録する（$1=Cookieファイル, $2=タスク名, $3=内容, $4=何日後）
add_task() {
	post "$1" "$BASE/AddTaskServlet" --data-urlencode "title=$2" --data-urlencode "contents=$3" \
		--data-urlencode "deadline=$(date -d "+$4 day" +%F)" --data-urlencode "priority=middle" >/dev/null
	post "$1" "$BASE/AddTaskServlet" --data-urlencode "action=register" >/dev/null
}

# キーワードで検索し、表示されたタスク（A〜F・X）を、表示された順に並べて返す（$1=キーワード, $2=ほかの条件）
search() {
	curl -s -G -b "$JAR_A" -A 'task-search-check' "$BASE/TaskMenuServlet" --data-urlencode "keyword=$1" ${2:+--data "$2"} \
		| grep -o "search[A-FX]-" | sed 's/search//; s/-//' | tr -d '\n'
}

# キーワードで検索した画面の中身を返す
search_html() {
	curl -s -G -b "$JAR_A" -A 'task-search-check' "$BASE/TaskMenuServlet" --data-urlencode "keyword=$1"
}

echo "対象：$BASE"
if [[ "$(curl -s -o /dev/null -w '%{http_code}' "$BASE/health")" != 200 ]]; then
	echo "アプリに接続できないか、ヘルスチェックがOKになりません。docker compose ps を確認してください。"
	exit 2
fi

JAR_A="$WORK/a.txt"; JAR_B="$WORK/b.txt"
register "$JAR_A" "$USER_A"
register "$JAR_B" "$USER_B"
add_task "$JAR_A" "searchA-買い物" "牛乳と卵" 1
add_task "$JAR_A" "searchB-会議資料" "10%値上げの説明" 2
add_task "$JAR_A" "searchC-メモ_下線" "特になし" 3
add_task "$JAR_A" "searchD-メモ" "<b>太字</b>" 4
add_task "$JAR_A" "searchE-記号" "a&b" 5
add_task "$JAR_A" "searchF-Meeting" "english" 6
add_task "$JAR_B" "searchX-会議" "Bの会議" 1
echo

echo "[タスク名・タスク内容で探す]"
check "キーワードなしは、すべて" "ABCDEF" "$(search "")"
check "タスク名に含む（会議）" "B" "$(search "会議")"
check "タスク内容に含む（牛乳）" "A" "$(search "牛乳")"
check "どちらかに含む（メモ）" "CD" "$(search "メモ")"
check "大文字・小文字は区別しない（meeting）" "F" "$(search "meeting")"
check "前後の空白（全角も）は取り除く" "B" "$(search '　会議 ')"
check "見つからないキーワード" "" "$(search "存在しないキーワード")"
check "見つからないときのメッセージ" "あり" \
	"$(grep -q 'キーワード「存在しないキーワード」を含むタスクが見つかりませんでした' <<<"$(search_html "存在しないキーワード")" && echo あり || echo なし)"

echo
echo "[LIKE の特別な文字]"
check "% は、ただの文字（何でもよい、にならない）" "B" "$(search "%")"
check "_ は、ただの文字（何でもよい1文字、にならない）" "C" "$(search "_")"

echo
echo "[HTML特殊文字（入力のまま保存しているので、そのまま探せる）]"
check "<b> で探せる" "D" "$(search "<b>")"
check "& で探せる" "E" "$(search "&")"
check "amp では見つからない（&amp; の形で保存していない）" "" "$(search "amp")"

echo
echo "[ほかの条件との組み合わせ]"
ID_B="$(db_value "SELECT task_id FROM tasks WHERE user_id = '$USER_A' AND title LIKE 'searchB-%'")"
REDIRECT="$(post "$JAR_A" "$BASE/CompleteTaskServlet" --data-urlencode "taskId=$ID_B" --data-urlencode "completed=true" \
	--data-urlencode "sort=deadline_asc" --data-urlencode "status=all" --data-urlencode "priority=all" \
	--data-urlencode "keyword=会議" --data-urlencode "page=1")"
check "完了の切り替え後も、キーワードを引き継ぐ" \
	"$BASE/TaskMenuServlet?sort=deadline_asc&status=all&priority=all&keyword=%E4%BC%9A%E8%AD%B0&page=1" "$REDIRECT"
check "キーワード＋完了だけ" "B" "$(search "会議" "status=completed")"
check "キーワード＋未完了だけ（該当なし）" "" "$(search "会議" "status=incomplete")"
check "キーワード＋期限が遠い順" "DC" "$(search "メモ" "sort=deadline_desc")"
check "ほかのユーザーのタスク（X）は出ない" "B" "$(search "会議")"

echo
echo "[おかしな入力]"
check "SQLの断片（' OR '1'='1）は、SQLとして使われない" "" "$(search "' OR '1'='1")"
XSS='"><script>alert(1)</script>'
check "キーワードは、エスケープして画面に表示する" "なし" \
	"$(grep -qF '<script>alert(1)</script>' <<<"$(search_html "$XSS")" && echo あり || echo なし)"
check "とても長いキーワード（300文字）でもエラーにならない" "200" \
	"$(curl -s -o /dev/null -w '%{http_code}' -G -b "$JAR_A" "$BASE/TaskMenuServlet" --data-urlencode "keyword=$(printf 'あ%.0s' $(seq 1 300))")"

echo
if [[ "$FAILED" == 0 ]]; then
	echo "結果：すべて期待どおりです"
else
	echo "結果：期待と異なる項目があります"
fi
exit "$FAILED"
