#!/usr/bin/env bash
# ------------------------------------------------------------------
# escape-check.sh
# タスク名・タスク内容の HTML特殊文字（& < > " '）の扱いの確認スクリプト（#78）
# （ローカルのDocker環境に対して、リポジトリのフォルダで実行する）
#
# 正しい形：DBには入力のまま保存し、画面に出すときに1回だけエスケープする
#
# 確認すること
#   1. DBに、入力のままの文字列が保存される
#   2. タスク一覧・編集画面・確認画面で、1回だけエスケープして表示される（二重にならない・そのままにもならない）
#   3. 何も変えずに編集して保存しても、DBの文字列が変わらない（編集するたびに崩れない）
#   4. 文字数は入力した文字で数える（& 50個のタスク名を登録できる）
#   5. マイグレーション V4 を実行済み
#
# 使い方
#   docker compose up -d --build --force-recreate app && sleep 20
#   bash tools/escape-check.sh
#
# ※本番環境では実行しないこと（テスト用のユーザーが作られ、DBを直接参照するため）
# ------------------------------------------------------------------
set -uo pipefail

BASE="${1:-http://localhost:8080/TaskManager}"
PASS='Passw0rd!'
USER_A="escapecheck$(date +%s)"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

# 入力する文字列と、画面に出るべき形（c:out は " を &#034;、' を &#039; にする）
RAW_TITLE=$'a&b <i>x</i> "q" \'q\''
SHOWN_TITLE='a&amp;b &lt;i&gt;x&lt;/i&gt; &#034;q&#034; &#039;q&#039;'
RAW_CONTENTS='1 < 2 && 3 > 2'
SHOWN_CONTENTS='1 &lt; 2 &amp;&amp; 3 &gt; 2'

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

db_value() {
	docker compose exec -T db mysql -u taskmanager -plocalpass links_prog_exercise -N -B --raw -e "$1" 2>/dev/null
}

token() {
	curl -s -b "$JAR" -c "$JAR" -A 'escape-check' "$BASE/RegisterUserServlet?action=input" \
		| grep -o 'name="csrfToken" value="[^"]*"' | head -1 | sed 's/.*value="\([^"]*\)"/\1/'
}

# POSTを送り、画面の中身を $WORK/body.html に保存する
post() {
	local url="$1"; shift
	local t; t="$(token)"
	curl -s -o "$WORK/body.html" -b "$JAR" -c "$JAR" -A 'escape-check' -X POST "$url" --data-urlencode "csrfToken=$t" "$@"
}

page() {
	curl -s -b "$JAR" -A 'escape-check' "$BASE/$1"
}

# 画面に、文字列（そのままの形）が含まれていれば「あり」
has() {
	grep -qF -- "$1" <<<"$2" && echo あり || echo なし
}

echo "対象：$BASE"
if [[ "$(curl -s -o /dev/null -w '%{http_code}' "$BASE/health")" != 200 ]]; then
	echo "アプリに接続できないか、ヘルスチェックがOKになりません。docker compose ps を確認してください。"
	exit 2
fi

JAR="$WORK/a.txt"
post "$BASE/RegisterUserServlet" --data-urlencode "user-ID=$USER_A" \
	--data-urlencode "pass-word=$PASS" --data-urlencode "pass-word-confirm=$PASS"
post "$BASE/RegisterUserServlet" --data-urlencode "action=register"

# タスクを登録する（入力画面 → 確認画面 → 登録）
post "$BASE/AddTaskServlet" --data-urlencode "title=$RAW_TITLE" --data-urlencode "contents=$RAW_CONTENTS" \
	--data-urlencode "deadline=$(date -d '+3 day' +%F)" --data-urlencode "priority=middle"
CONFIRM="$(cat "$WORK/body.html")"
post "$BASE/AddTaskServlet" --data-urlencode "action=register"
TASK_ID="$(db_value "SELECT MAX(task_id) FROM tasks WHERE user_id = '$USER_A'")"

echo
echo "[DBへの保存]"
check "タスク名は、入力のまま保存される" "$RAW_TITLE" "$(db_value "SELECT title FROM tasks WHERE task_id = $TASK_ID")"
check "タスク内容は、入力のまま保存される" "$RAW_CONTENTS" "$(db_value "SELECT contents FROM tasks WHERE task_id = $TASK_ID")"

echo
echo "[画面の表示（1回だけエスケープ）]"
LIST="$(page TaskMenuServlet)"
check "登録の確認画面：タスク名" "あり" "$(has "$SHOWN_TITLE" "$CONFIRM")"
check "タスク一覧：タスク名" "あり" "$(has "<td>$SHOWN_TITLE</td>" "$LIST")"
check "タスク一覧：タスク内容" "あり" "$(has "<td>$SHOWN_CONTENTS</td>" "$LIST")"
check "タスク一覧：二重のエスケープ（&amp;amp;）が無い" "なし" "$(has "&amp;amp;" "$LIST")"
check "タスク一覧：そのままのタグ（<i>）が無い" "なし" "$(has "<i>x</i>" "$LIST")"
FORM="$(page "EditTaskServlet?action=input&taskId=$TASK_ID")"
check "編集画面：タスク名の入力欄" "あり" "$(has "value=\"$SHOWN_TITLE\"" "$FORM")"
check "編集画面：タスク内容の入力欄" "あり" "$(has ">$SHOWN_CONTENTS</textarea>" "$FORM")"

echo
echo "[何も変えずに編集して保存]"
post "$BASE/EditTaskServlet" --data-urlencode "title=$RAW_TITLE" --data-urlencode "contents=$RAW_CONTENTS" \
	--data-urlencode "deadline=$(date -d '+3 day' +%F)" --data-urlencode "priority=middle"
check "編集の確認画面：タスク名" "あり" "$(has "$SHOWN_TITLE" "$(cat "$WORK/body.html")")"
post "$BASE/EditTaskServlet" --data-urlencode "action=register"
check "タスク名が変わらない" "$RAW_TITLE" "$(db_value "SELECT title FROM tasks WHERE task_id = $TASK_ID")"
check "タスク内容が変わらない" "$RAW_CONTENTS" "$(db_value "SELECT contents FROM tasks WHERE task_id = $TASK_ID")"

echo
echo "[文字数]"
AMP50="$(printf '&%.0s' $(seq 1 50))"
post "$BASE/AddTaskServlet" --data-urlencode "title=$AMP50" --data-urlencode "contents=x" \
	--data-urlencode "deadline=$(date -d '+3 day' +%F)" --data-urlencode "priority=middle"
post "$BASE/AddTaskServlet" --data-urlencode "action=register"
check "& 50個のタスク名を登録できる（入力した文字で数える）" "1" \
	"$(db_value "SELECT COUNT(*) FROM tasks WHERE user_id = '$USER_A' AND title = REPEAT('&', 50)")"

echo
echo "[マイグレーション]"
check "V4（保存済みのデータを元に戻す）を実行済み" "V4" "$(db_value "SELECT version FROM schema_migrations WHERE version = 'V4'")"

echo
if [[ "$FAILED" == 0 ]]; then
	echo "結果：すべて期待どおりです"
else
	echo "結果：期待と異なる項目があります"
fi
exit "$FAILED"
