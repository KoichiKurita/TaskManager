#!/usr/bin/env bash
# ------------------------------------------------------------------
# authz-check.sh
# 認可（アクセス制御）の確認スクリプト
# 「他のユーザーのタスクを、閲覧・編集・削除できないこと」をcurlで確認する
#
# 使い方（ローカルのDocker環境に対して実行する）
#   docker compose up -d --build
#   bash tools/authz-check.sh                       # http://localhost:8080/TaskManager に対して実行
#   bash tools/authz-check.sh http://localhost:8080/TaskManager
#
# 処理の流れ
#   1. テスト用ユーザーA・Bを登録してログインする（登録済みならログインだけ）
#   2. ユーザーAでタスクを1件登録し、そのタスクIDを調べる
#   3. ユーザーAで、自分のタスクの編集画面・削除確認画面が開けること（200）を確認する
#   4. ユーザーBで、Aのタスクの編集画面・削除確認画面・編集の登録・削除が
#      できないこと（404・400）を確認する
#
# POSTリクエストには、CSRF対策のトークンを付けて送る（トークンは新規登録画面のフォームから取り出す）
#   5. Aのタスクが残っていること（Bに削除されていないこと）を確認する
#
# ※本番環境では実行しないこと（テスト用のユーザーとタスクが作られるため）
# ------------------------------------------------------------------
set -uo pipefail

BASE="${1:-http://localhost:8080/TaskManager}"
PASS='Passw0rd!'
USER_A='authzalice01'
USER_B='authzbob0001'
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

FAILED=0

# ---- 共通関数 ----
# HTTPステータスコードだけを返す（$1=Cookieファイル, 残り=curlの引数）
status() {
	local jar="$1"; shift
	curl -s -o /dev/null -w '%{http_code}' -b "$jar" -c "$jar" -A 'authz-check' "$@"
}

# 画面のフォームに埋め込まれたCSRFトークンを取り出す（$1=Cookieファイル）
# 新規登録画面から取る。ログイン画面を開くと AutoDeleteRegisterUserFilter が
# 登録途中のユーザー情報（registerUser）をセッションから消し、登録が失敗するため
token() {
	curl -s -b "$1" -c "$1" -A 'authz-check' "$BASE/RegisterUserServlet?action=input" \
		| grep -o 'name="csrfToken" value="[^"]*"' | head -1 | sed 's/.*value="\([^"]*\)"/\1/'
}

# CSRFトークンを付けてPOSTし、ステータスコードを返す（$1=Cookieファイル, $2=URL, 残り=curlの引数）
post() {
	local jar="$1" url="$2"; shift 2
	local t; t="$(token "$jar")"
	status "$jar" -X POST "$url" --data-urlencode "csrfToken=$t" "$@"
}

# 本文を返す
body() {
	local jar="$1"; shift
	curl -s -b "$jar" -c "$jar" -A 'authz-check' "$@"
}

# 期待した結果かを判定して表示する
check() {
	local label="$1" expected="$2" actual="$3"
	if [[ "$actual" == "$expected" ]]; then
		printf '  OK   %-52s（期待 %s / 実際 %s）\n' "$label" "$expected" "$actual"
	else
		printf '  NG   %-52s（期待 %s / 実際 %s）\n' "$label" "$expected" "$actual"
		FAILED=1
	fi
}

# ユーザー登録（登録済みの場合は失敗するが、無視してよい）とログイン
register_and_login() {
	local jar="$1" user="$2"
	post "$jar" "$BASE/RegisterUserServlet" \
		--data-urlencode "user-ID=$user" --data-urlencode "pass-word=$PASS" \
		--data-urlencode "pass-word-confirm=$PASS" >/dev/null
	post "$jar" "$BASE/RegisterUserServlet" --data-urlencode "action=register" >/dev/null
	post "$jar" "$BASE/LoginServlet" \
		--data-urlencode "user-ID=$user" --data-urlencode "pass-word=$PASS" >/dev/null
}

echo "対象：$BASE"
echo

# ---- 1. ユーザーA・Bでログイン ----
JAR_A="$WORK/a.txt"; JAR_B="$WORK/b.txt"
register_and_login "$JAR_A" "$USER_A"
register_and_login "$JAR_B" "$USER_B"

if [[ "$(status "$JAR_A" "$BASE/TaskMenuServlet")" != "200" ]]; then
	echo "エラー：ユーザーAでログインできませんでした（アプリが起動しているか確認してください）"
	exit 2
fi

# ---- 2. ユーザーAでタスクを登録し、タスクIDを調べる ----
DEADLINE="$(date -d '+7 day' +%F)"
TITLE="authz-check-$(date +%s)"
post "$JAR_A" "$BASE/AddTaskServlet" \
	--data-urlencode "title=$TITLE" --data-urlencode "contents=認可の確認用" \
	--data-urlencode "deadline=$DEADLINE" --data-urlencode "priority=high" >/dev/null
post "$JAR_A" "$BASE/AddTaskServlet" --data-urlencode "action=register" >/dev/null

TASK_ID="$(body "$JAR_A" "$BASE/TaskMenuServlet" | grep -o 'taskId=[0-9]*' | cut -d= -f2 | sort -n | tail -1)"
if [[ -z "$TASK_ID" ]]; then
	echo "エラー：ユーザーAのタスクIDを取得できませんでした"
	exit 2
fi
echo "ユーザーA（$USER_A）のタスクID：$TASK_ID"
echo

# ---- 3. 本人（ユーザーA）は操作できること ----
echo "[本人のタスク]"
check "Aが自分のタスクの編集画面を開く" 200 \
	"$(status "$JAR_A" "$BASE/EditTaskServlet?action=input&taskId=$TASK_ID")"
check "Aが自分のタスクの削除確認画面を開く" 200 \
	"$(status "$JAR_A" "$BASE/DeleteTaskServlet?action=confirm&taskId=$TASK_ID")"
status "$JAR_A" "$BASE/TaskMenuServlet" >/dev/null	# セッションの編集中タスクを片付ける

# ---- 4. 他人（ユーザーB）は操作できないこと ----
echo
echo "[他人のタスク：ユーザーB（$USER_B）からAのタスクを操作]"
check "BがAのタスクの編集画面を開く" 404 \
	"$(status "$JAR_B" "$BASE/EditTaskServlet?action=input&taskId=$TASK_ID")"
check "BがAのタスクの削除確認画面を開く" 404 \
	"$(status "$JAR_B" "$BASE/DeleteTaskServlet?action=confirm&taskId=$TASK_ID")"
check "Bが確認画面を経由せずに編集の登録を実行する" 400 \
	"$(post "$JAR_B" "$BASE/EditTaskServlet" --data-urlencode "action=register")"
check "Bが確認画面を経由せずに削除を実行する" 400 \
	"$(post "$JAR_B" "$BASE/DeleteTaskServlet" --data-urlencode "action=delete")"
check "Bが不正なタスクIDを指定する" 400 \
	"$(status "$JAR_B" "$BASE/DeleteTaskServlet?action=confirm&taskId=1%20OR%201%3D1")"

# ---- 5. Aのタスクが残っていること ----
echo
echo "[データの確認]"
if grep -q "$TITLE" <<<"$(body "$JAR_A" "$BASE/TaskMenuServlet")"; then
	check "Aのタスクが残っている" "残っている" "残っている"
else
	check "Aのタスクが残っている" "残っている" "消えている"
fi

# 後片付け：Aのテスト用タスクを削除する
status "$JAR_A" "$BASE/DeleteTaskServlet?action=confirm&taskId=$TASK_ID" >/dev/null
post "$JAR_A" "$BASE/DeleteTaskServlet" --data-urlencode "action=delete" >/dev/null

echo
if [[ "$FAILED" == 0 ]]; then
	echo "結果：すべて期待どおりです"
else
	echo "結果：期待と異なる項目があります"
fi
exit "$FAILED"
