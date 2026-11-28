#!/usr/bin/env bash
# ------------------------------------------------------------------
# task-status-check.sh
# タスクの完了／未完了の確認スクリプト（ローカルのDocker環境に対して、リポジトリのフォルダで実行する）
#
# 確認すること
#   1. 新しいタスクは未完了で、「完了にする」で完了・「未完了に戻す」で未完了になる
#   2. 切り替えた後は、タスク一覧にリダイレクトされ、一覧に状態が表示される
#   3. ログインしていない・GET・CSRFトークンなし・おかしな値では切り替えられない
#   4. 他のユーザーのタスクは切り替えられない（404）
#
# 使い方
#   docker compose up -d --build
#   bash tools/task-status-check.sh
#
# ※本番環境では実行しないこと（テスト用のユーザーが作られ、DBを直接参照するため）
# ------------------------------------------------------------------
set -uo pipefail

BASE="${1:-http://localhost:8080/TaskManager}"
PASS='Passw0rd!'
STAMP="$(date +%s)"
USER_A="stcheck${STAMP}a"
USER_B="stcheck${STAMP}b"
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
	curl -s -b "$1" -c "$1" -A 'task-status-check' "$BASE/RegisterUserServlet?action=input" \
		| grep -o 'name="csrfToken" value="[^"]*"' | head -1 | sed 's/.*value="\([^"]*\)"/\1/'
}

post() {
	local jar="$1" url="$2"; shift 2
	local t; t="$(token "$jar")"
	curl -s -o "$WORK/body.html" -w '%{http_code}' -b "$jar" -c "$jar" -A 'task-status-check' \
		-X POST "$url" --data-urlencode "csrfToken=$t" "$@"
}

# 完了／未完了を切り替え、「ステータスコード（リダイレクトなら → 先）」を返す（$1=Cookieファイル, $2=タスクID, $3=true/false）
# 戻り先には、一覧の条件とページが付く（例：TaskMenuServlet?sort=...&page=1。#20）ので、? 以降は見ない
set_status() {
	local t; t="$(token "$1")"
	curl -s -o /dev/null -w '%{http_code}%{redirect_url}' -b "$1" -c "$1" -A 'task-status-check' -X POST "$BASE/CompleteTaskServlet" \
		--data-urlencode "csrfToken=$t" --data-urlencode "taskId=$2" --data-urlencode "completed=$3" \
		| sed -E 's#^302.*/TaskMenuServlet(\?.*)?$#302 一覧へ#'
}

register() {
	post "$1" "$BASE/RegisterUserServlet" --data-urlencode "user-ID=$2" \
		--data-urlencode "pass-word=$PASS" --data-urlencode "pass-word-confirm=$PASS" >/dev/null
	post "$1" "$BASE/RegisterUserServlet" --data-urlencode "action=register" >/dev/null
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
post "$JAR_A" "$BASE/AddTaskServlet" --data-urlencode "title=状態の確認" --data-urlencode "contents=task-status-check" \
	--data-urlencode "deadline=$(date -d '+7 day' +%F)" --data-urlencode "priority=high" >/dev/null
post "$JAR_A" "$BASE/AddTaskServlet" --data-urlencode "action=register" >/dev/null
TASK_ID="$(db_value "SELECT MAX(task_id) FROM tasks WHERE user_id = '$USER_A'")"
if [[ -z "$TASK_ID" || "$TASK_ID" == "NULL" ]]; then
	echo "エラー：タスクを登録できませんでした"
	exit 2
fi
status_in_db() { db_value "SELECT completed FROM tasks WHERE task_id = $TASK_ID"; }

echo "[完了／未完了の切り替え（タスクID：$TASK_ID）]"
check "新しいタスクは未完了" 0 "$(status_in_db)"
check "「完了にする」で、タスク一覧に戻る" "302 一覧へ" "$(set_status "$JAR_A" "$TASK_ID" true)"
check "DBで完了になる" 1 "$(status_in_db)"
check "一覧に「未完了に戻す」ボタンが出る" "あり" \
	"$(grep -q '未完了に戻す' <<<"$(curl -s -b "$JAR_A" "$BASE/TaskMenuServlet")" && echo あり || echo なし)"
check "「未完了に戻す」で、タスク一覧に戻る" "302 一覧へ" "$(set_status "$JAR_A" "$TASK_ID" false)"
check "DBで未完了になる" 0 "$(status_in_db)"

echo
echo "[切り替えられない場合]"
code="$(curl -s -o /dev/null -w '%{http_code}%{redirect_url}' "$BASE/CompleteTaskServlet")"
check "ログインしていない" "トップへ" "$([[ "$code" == 302*TopPageServlet ]] && echo トップへ || echo "$code")"
check "GETでは切り替えられない" 405 "$(curl -s -o /dev/null -w '%{http_code}' -b "$JAR_A" "$BASE/CompleteTaskServlet?taskId=$TASK_ID&completed=true")"
check "CSRFトークンが無い" 403 \
	"$(curl -s -o /dev/null -w '%{http_code}' -b "$JAR_A" -X POST "$BASE/CompleteTaskServlet" --data "taskId=$TASK_ID&completed=true")"
check "completed がおかしな値" 400 "$(set_status "$JAR_A" "$TASK_ID" yes)"
check "taskId が数字でない" 400 "$(set_status "$JAR_A" abc true)"
check "存在しないタスク" 404 "$(set_status "$JAR_A" 999999999 true)"
check "他のユーザーのタスク" 404 "$(set_status "$JAR_B" "$TASK_ID" true)"
check "他のユーザーからは、状態が変わらない" 0 "$(status_in_db)"

echo
if [[ "$FAILED" == 0 ]]; then
	echo "結果：すべて期待どおりです"
else
	echo "結果：期待と異なる項目があります"
fi
exit "$FAILED"
