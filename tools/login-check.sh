#!/usr/bin/env bash
# ------------------------------------------------------------------
# login-check.sh
# ログインが必要なページの確認スクリプト（ローカルのDocker環境に対して実行する）
#
# 確認すること
#   1. ログインしていないと、ログイン後のページは、すべてトップページへリダイレクトされること
#   2. ログインしていなくても、トップページ・ログイン・新規登録・ヘルスチェックは開けること
#   3. ログインすれば、ログイン後のページを開けること
#
# 使い方
#   docker compose up -d --build
#   bash tools/login-check.sh
#
# ※本番環境では実行しないこと（テスト用のユーザーが作られるため）
# ------------------------------------------------------------------
set -uo pipefail

BASE="${1:-http://localhost:8080/TaskManager}"
PASS='Passw0rd!'
USER_ID="logincheck$(date +%s)"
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

# GETして、「トップへ」（トップページへのリダイレクト）か、ステータスコードを返す（$1=Cookieファイル, $2=パス）
open_page() {
	local code location
	read -r code location < <(curl -s -o /dev/null -w '%{http_code} %{redirect_url}\n' -b "$1" -c "$1" -A 'login-check' "$BASE$2")
	if [[ "$code" == 302 && "$location" == *"/TopPageServlet"* ]]; then
		echo "トップへ"
	else
		echo "$code"
	fi
}

token() {
	curl -s -b "$1" -c "$1" -A 'login-check' "$BASE/RegisterUserServlet?action=input" \
		| grep -o 'name="csrfToken" value="[^"]*"' | head -1 | sed 's/.*value="\([^"]*\)"/\1/'
}

post() {
	local jar="$1" url="$2"; shift 2
	local t; t="$(token "$jar")"
	curl -s -o /dev/null -b "$jar" -c "$jar" -A 'login-check' -X POST "$url" --data-urlencode "csrfToken=$t" "$@"
}

# ログイン後のページ（パラメータは、それぞれのページを開くときのもの）
PROTECTED=(
	"/MainMenuServlet"
	"/TaskMenuServlet"
	"/UserMenuServlet"
	"/AddTaskServlet?action=input"
	"/EditPassWordServlet?action=input"
	"/LogoutServlet?action=confirm"
)

echo "対象：$BASE"
echo

echo "[ログインしていないとき：ログイン後のページ]"
JAR="$WORK/anonymous.txt"
for path in "${PROTECTED[@]}"; do
	check "$path" "トップへ" "$(open_page "$JAR" "$path")"
done

echo
echo "[ログインしていないとき：ログインが不要なページ]"
check "/TopPageServlet" 200 "$(open_page "$JAR" "/TopPageServlet")"
check "/LoginServlet" 200 "$(open_page "$JAR" "/LoginServlet")"
check "/RegisterUserServlet?action=input" 200 "$(open_page "$JAR" "/RegisterUserServlet?action=input")"
check "/health" 200 "$(open_page "$JAR" "/health")"

echo
echo "[ログインしたとき（$USER_ID）]"
JAR="$WORK/user.txt"
post "$JAR" "$BASE/RegisterUserServlet" --data-urlencode "user-ID=$USER_ID" \
	--data-urlencode "pass-word=$PASS" --data-urlencode "pass-word-confirm=$PASS"
post "$JAR" "$BASE/RegisterUserServlet" --data-urlencode "action=register"
for path in "${PROTECTED[@]}"; do
	check "$path" 200 "$(open_page "$JAR" "$path")"
done

echo
if [[ "$FAILED" == 0 ]]; then
	echo "結果：すべて期待どおりです"
else
	echo "結果：期待と異なる項目があります"
fi
exit "$FAILED"
