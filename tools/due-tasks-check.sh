#!/usr/bin/env bash
# ------------------------------------------------------------------
# due-tasks-check.sh
# メインメニューの「期限が近いタスク」の確認スクリプト（#71）
# （ローカルのDocker環境に対して、リポジトリのフォルダで実行する）
#
# テスト用のタスク（ユーザーA）
#   dueO1〜dueO6：期限が 6日前〜1日前（期限切れ。O1 がいちばん古い）
#   dueT0       ：期限が今日
#   dueS3       ：期限が3日後（タスク名に <b> を含む）
#   dueF4       ：期限が4日後（まだ表示しない）
#   dueC1       ：期限が3日前だが、完了にする（表示しない）
#   dueX1       ：ユーザーBのタスク（期限が昨日。ユーザーAには表示しない）
#
# 確認すること
#   1. 期限切れは、件数と、古い順に5件まで（残りは「ほか○件」）
#   2. 期限が近い（今日〜3日後）は、件数と、近い順に（今日は「今日まで」、ほかは「あと○日」）
#   3. 完了したタスク・期限がまだ先のタスク・ほかのユーザーのタスクは出さない
#   4. 該当が無いユーザーには「ありません」のメッセージ
#
# 使い方
#   docker compose up -d --build --force-recreate app && sleep 20
#   bash tools/due-tasks-check.sh
#
# ※本番環境では実行しないこと（テスト用のユーザーが作られ、DBを直接参照するため）
# ------------------------------------------------------------------
set -uo pipefail

BASE="${1:-http://localhost:8080/TaskManager}"
PASS='Passw0rd!'
STAMP="$(date +%s)"
USER_A="duecheck${STAMP}a"
USER_B="duecheck${STAMP}b"
USER_C="duecheck${STAMP}c"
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
	curl -s -b "$1" -c "$1" -A 'due-tasks-check' "$BASE/RegisterUserServlet?action=input" \
		| grep -o 'name="csrfToken" value="[^"]*"' | head -1 | sed 's/.*value="\([^"]*\)"/\1/'
}

post() {
	local jar="$1" url="$2"; shift 2
	local t; t="$(token "$jar")"
	curl -s -o /dev/null -b "$jar" -c "$jar" -A 'due-tasks-check' -X POST "$url" --data-urlencode "csrfToken=$t" "$@"
}

register() {
	post "$1" "$BASE/RegisterUserServlet" --data-urlencode "user-ID=$2" \
		--data-urlencode "pass-word=$PASS" --data-urlencode "pass-word-confirm=$PASS"
	post "$1" "$BASE/RegisterUserServlet" --data-urlencode "action=register"
}

# タスクを登録する（$1=Cookieファイル, $2=タスク名, $3=何日後。マイナスなら過去）
add_task() {
	post "$1" "$BASE/AddTaskServlet" --data-urlencode "title=$2" --data-urlencode "contents=due-tasks-check" \
		--data-urlencode "deadline=$(date -d "$3 day" +%F)" --data-urlencode "priority=middle"
	post "$1" "$BASE/AddTaskServlet" --data-urlencode "action=register"
}

# メインメニューの、id="$2" の一覧に出ているタスクを、表示された順に返す
listed() {
	sed -n "/id=\"$2\"/,/<\/ul>/p" <<<"$1" | grep -o 'due[A-Z][0-9]' | sed 's/due//' | tr '\n' ' ' | sed 's/ $//'
}

has() {
	grep -qF -- "$1" <<<"$2" && echo あり || echo なし
}

echo "対象：$BASE"
if [[ "$(curl -s -o /dev/null -w '%{http_code}' "$BASE/health")" != 200 ]]; then
	echo "アプリに接続できないか、ヘルスチェックがOKになりません。docker compose ps を確認してください。"
	exit 2
fi

JAR_A="$WORK/a.txt"; JAR_B="$WORK/b.txt"; JAR_C="$WORK/c.txt"
register "$JAR_A" "$USER_A"
register "$JAR_B" "$USER_B"
register "$JAR_C" "$USER_C"
echo "テスト用のタスクを登録しています..."
for i in 1 2 3 4 5 6; do
	add_task "$JAR_A" "dueO$i" "-$((7 - i))"
done
add_task "$JAR_A" "dueT0" 0
add_task "$JAR_A" "dueS3-<b>" 3
add_task "$JAR_A" "dueF4" 4
add_task "$JAR_A" "dueC1" -3
ID_C1="$(db_value "SELECT task_id FROM tasks WHERE user_id = '$USER_A' AND title = 'dueC1'")"
post "$JAR_A" "$BASE/CompleteTaskServlet" --data-urlencode "taskId=$ID_C1" --data-urlencode "completed=true"
add_task "$JAR_B" "dueX1" -1

MENU="$(curl -s -b "$JAR_A" -A 'due-tasks-check' "$BASE/MainMenuServlet")"
echo

echo "[期限切れ]"
check "件数" "あり" "$(has '期限切れ：6件' "$MENU")"
check "古い順に5件まで" "O1 O2 O3 O4 O5" "$(listed "$MENU" overdue-tasks)"
check "残りは「ほか○件」" "あり" "$(has 'ほか1件' "$MENU")"
check "超過した日数（O1 は6日）" "あり" "$(has 'dueO1（6日超過）' "$MENU")"

echo
echo "[期限が近い（今日〜3日後）]"
check "件数" "あり" "$(has '3日以内：2件' "$MENU")"
check "近い順" "T0 S3" "$(listed "$MENU" due-soon-tasks)"
check "今日が期限なら「今日まで」" "あり" "$(has 'dueT0（今日まで）' "$MENU")"
check "タスク名はエスケープして「あと○日」" "あり" "$(has 'dueS3-&lt;b&gt;（あと3日）' "$MENU")"

echo
echo "[表示しないタスク]"
check "完了したタスク（C1）" "なし" "$(has 'dueC1' "$MENU")"
check "期限がまだ先のタスク（F4）" "なし" "$(has 'dueF4' "$MENU")"
check "ほかのユーザーのタスク（X1）" "なし" "$(has 'dueX1' "$MENU")"
check "未完了のタスク一覧へのリンク" "あり" "$(has 'href="TaskMenuServlet?sort=deadline_asc&status=incomplete"' "$MENU")"

echo
echo "[該当が無いユーザー]"
check "「ありません」のメッセージ" "あり" \
	"$(has '期限切れのタスクと、3日以内に期限が来るタスクはありません' "$(curl -s -b "$JAR_C" -A 'due-tasks-check' "$BASE/MainMenuServlet")")"

echo
if [[ "$FAILED" == 0 ]]; then
	echo "結果：すべて期待どおりです"
else
	echo "結果：期待と異なる項目があります"
fi
exit "$FAILED"
