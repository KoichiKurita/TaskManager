#!/usr/bin/env bash
# ------------------------------------------------------------------
# task-sort-check.sh
# タスク一覧の並び替え・絞り込みの確認スクリプト（ローカルのDocker環境に対して、リポジトリのフォルダで実行する）
#
# 4件のタスクを登録し、タスク一覧に表示される順番を確かめる
#   A：期限 10日後・優先度 低・未完了
#   B：期限  1日後・優先度 高・完了
#   C：期限  5日後・優先度 中・未完了
#   D：期限  1日後・優先度 中・未完了（B と同じ期限。登録は B より後）
#
# 確認すること
#   1. 並び順（期限が近い順・遠い順・優先度が高い順・登録が新しい順）
#   2. 絞り込み（状態・優先度・その組み合わせ）
#   3. 選択肢に無い値（SQLの断片を含む）は、既定の並び順・絞り込みなしになる
#   4. ほかのユーザーのタスクは表示されない
#
# 使い方
#   docker compose up -d --build
#   bash tools/task-sort-check.sh
#
# ※本番環境では実行しないこと（テスト用のユーザーが作られ、DBを直接参照するため）
# ------------------------------------------------------------------
set -uo pipefail

BASE="${1:-http://localhost:8080/TaskManager}"
PASS='Passw0rd!'
STAMP="$(date +%s)"
USER_A="sortcheck${STAMP}a"
USER_B="sortcheck${STAMP}b"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

FAILED=0

check() {
	local label="$1" expected="$2" actual="$3"
	if [[ "$actual" == "$expected" ]]; then
		printf '  OK   %-40s（期待 %s / 実際 %s）\n' "$label" "$expected" "$actual"
	else
		printf '  NG   %-40s（期待 %s / 実際 %s）\n' "$label" "$expected" "$actual"
		FAILED=1
	fi
}

db_value() {
	docker compose exec -T db mysql -u taskmanager -plocalpass links_prog_exercise -N -B -e "$1" 2>/dev/null
}

token() {
	curl -s -b "$1" -c "$1" -A 'task-sort-check' "$BASE/RegisterUserServlet?action=input" \
		| grep -o 'name="csrfToken" value="[^"]*"' | head -1 | sed 's/.*value="\([^"]*\)"/\1/'
}

post() {
	local jar="$1" url="$2"; shift 2
	local t; t="$(token "$jar")"
	curl -s -o /dev/null -w '%{http_code}' -b "$jar" -c "$jar" -A 'task-sort-check' \
		-X POST "$url" --data-urlencode "csrfToken=$t" "$@"
}

register() {
	post "$1" "$BASE/RegisterUserServlet" --data-urlencode "user-ID=$2" \
		--data-urlencode "pass-word=$PASS" --data-urlencode "pass-word-confirm=$PASS" >/dev/null
	post "$1" "$BASE/RegisterUserServlet" --data-urlencode "action=register" >/dev/null
}

# タスクを登録する（$1=Cookieファイル, $2=名前, $3=何日後, $4=優先度）
add_task() {
	post "$1" "$BASE/AddTaskServlet" --data-urlencode "title=$2" --data-urlencode "contents=task-sort-check" \
		--data-urlencode "deadline=$(date -d "+$3 day" +%F)" --data-urlencode "priority=$4" >/dev/null
	post "$1" "$BASE/AddTaskServlet" --data-urlencode "action=register" >/dev/null
}

# タスク一覧を開き、表示されたタスクの名前（A〜D・X）を、表示された順に並べて返す（$1=クエリ文字列）
shown() {
	curl -s -b "$JAR_A" -A 'task-sort-check' "$BASE/TaskMenuServlet$1" \
		| grep -o "sortitem[A-DX]" | sed 's/sortitem//' | tr -d '\n'
}

echo "対象：$BASE"
if [[ "$(curl -s -o /dev/null -w '%{http_code}' "$BASE/health")" != 200 ]]; then
	echo "アプリに接続できないか、ヘルスチェックがOKになりません。docker compose ps を確認してください。"
	exit 2
fi
echo

JAR_A="$WORK/a.txt"; JAR_B="$WORK/b.txt"
register "$JAR_A" "$USER_A"
register "$JAR_B" "$USER_B"
add_task "$JAR_A" sortitemA 10 low
add_task "$JAR_A" sortitemB 1 high
add_task "$JAR_A" sortitemC 5 middle
add_task "$JAR_A" sortitemD 1 middle
add_task "$JAR_B" sortitemX 1 high
# B を完了にする
TASK_B="$(db_value "SELECT task_id FROM tasks WHERE user_id = '$USER_A' AND title = 'sortitemB'")"
post "$JAR_A" "$BASE/CompleteTaskServlet" --data-urlencode "taskId=$TASK_B" --data-urlencode "completed=true" >/dev/null

echo "[並び順]"
check "指定なし（期限が近い順）" "BDCA" "$(shown "")"
check "期限が近い順" "BDCA" "$(shown "?sort=deadline_asc")"
check "期限が遠い順" "ACDB" "$(shown "?sort=deadline_desc")"
check "優先度が高い順（同じ優先度は期限が近い順）" "BDCA" "$(shown "?sort=priority")"
check "登録が新しい順" "DCBA" "$(shown "?sort=created_desc")"

echo
echo "[絞り込み]"
check "未完了だけ" "DCA" "$(shown "?status=incomplete")"
check "完了だけ" "B" "$(shown "?status=completed")"
check "優先度が中だけ" "DC" "$(shown "?priority=middle")"
check "未完了・優先度が高だけ（該当なし）" "" "$(shown "?status=incomplete&priority=high")"
check "該当なしのときのメッセージ" "あり" \
	"$(grep -q '条件に合うタスクはありません' <<<"$(curl -s -b "$JAR_A" "$BASE/TaskMenuServlet?status=incomplete&priority=high")" && echo あり || echo なし)"
check "登録が新しい順・未完了だけ" "DCA" "$(shown "?sort=created_desc&status=incomplete")"

echo
echo "[選択肢に無い値]"
check "おかしな並び順は、期限が近い順" "BDCA" "$(shown "?sort=title")"
start=$(date +%s)
result="$(shown "?sort=%28SELECT%20SLEEP%283%29%29")"
elapsed=$(( $(date +%s) - start ))
check "SQLの断片は使われない（並び順）" "BDCA" "$result"
check "SQLの断片は実行されない（3秒待たない）" "待たない" "$([[ $elapsed -lt 3 ]] && echo 待たない || echo "${elapsed}秒待った")"
check "おかしな状態・優先度は、絞り込まない" "BDCA" "$(shown "?status=done%27%20OR%20%271%27%3D%271&priority=urgent")"

echo
echo "[ほかのユーザー]"
check "ほかのユーザーのタスク（X）は表示されない" "BDCA" "$(shown "?priority=all")"

echo
if [[ "$FAILED" == 0 ]]; then
	echo "結果：すべて期待どおりです"
else
	echo "結果：期待と異なる項目があります"
fi
exit "$FAILED"
