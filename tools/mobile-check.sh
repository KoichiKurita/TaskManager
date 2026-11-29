#!/usr/bin/env bash
# ------------------------------------------------------------------
# mobile-check.sh
# スマホ対応（#72）の確認スクリプト（ローカルのDocker環境に対して、リポジトリのフォルダで実行する）
#
# 主な画面を開いて、次のことを確かめる
#   1. viewport の指定がある（スマホで、画面の幅に合わせて表示される）
#   2. style.css を、バージョン付きのURL（style.css?v=…）で読み込んでいる（#83）
#   3. HTMLに style 属性・align 属性・border 属性が残っていない（見た目は style.css にまとめる）
#   4. style.css 自体が配信されていて、狭い画面向けの指定（@media）がある
#
# 使い方
#   docker compose up -d --build --force-recreate app && sleep 20
#   bash tools/mobile-check.sh
#
# ※本番環境では実行しないこと（テスト用のユーザーが作られるため）
# ------------------------------------------------------------------
set -uo pipefail

BASE="${1:-http://localhost:8080/TaskManager}"
PASS='Passw0rd!'
USER_A="mobilecheck$(date +%s)"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
JAR="$WORK/a.txt"

FAILED=0

token() {
	curl -s -b "$JAR" -c "$JAR" -A 'mobile-check' "$BASE/RegisterUserServlet?action=input" \
		| grep -o 'name="csrfToken" value="[^"]*"' | head -1 | sed 's/.*value="\([^"]*\)"/\1/'
}

post() {
	local url="$1"; shift
	local t; t="$(token)"
	curl -s -o /dev/null -b "$JAR" -c "$JAR" -A 'mobile-check' -X POST "$url" --data-urlencode "csrfToken=$t" "$@"
}

# 画面を開き、viewport・style.css・残っている style/align/border 属性を1行にまとめて返す
inspect() {
	local html
	html="$(curl -s -b "$JAR" -A 'mobile-check' "$BASE/$1")"
	local vp css inline
	vp="$(grep -qF 'name="viewport" content="width=device-width, initial-scale=1"' <<<"$html" && echo あり || echo なし)"
	css="$(grep -qE '/css/style\.css\?v=[0-9a-z]+"' <<<"$html" && echo あり || echo なし)"
	inline="$(grep -oiE '[[:space:]](style|align|border)=' <<<"$html" | wc -l | tr -d ' ')"
	echo "viewport:$vp css:$css 属性:${inline}"
}

check_page() {
	local path="$1" actual
	actual="$(inspect "$path")"
	if [[ "$actual" == "viewport:あり css:あり 属性:0" ]]; then
		printf '  OK   %-36s（%s）\n' "$path" "$actual"
	else
		printf '  NG   %-36s（期待 viewport:あり css:あり 属性:0 / 実際 %s）\n' "$path" "$actual"
		FAILED=1
	fi
}

echo "対象：$BASE"
if [[ "$(curl -s -o /dev/null -w '%{http_code}' "$BASE/health")" != 200 ]]; then
	echo "アプリに接続できないか、ヘルスチェックがOKになりません。docker compose ps を確認してください。"
	exit 2
fi

echo
echo "[ログインしていない画面]"
for path in TopPageServlet LoginServlet "RegisterUserServlet?action=input"; do
	check_page "$path"
done

post "$BASE/RegisterUserServlet" --data-urlencode "user-ID=$USER_A" \
	--data-urlencode "pass-word=$PASS" --data-urlencode "pass-word-confirm=$PASS"
post "$BASE/RegisterUserServlet" --data-urlencode "action=register"
post "$BASE/AddTaskServlet" --data-urlencode "title=mobile-check" --data-urlencode "contents=x" \
	--data-urlencode "deadline=$(date -d '+2 day' +%F)" --data-urlencode "priority=high"
post "$BASE/AddTaskServlet" --data-urlencode "action=register"

echo
echo "[ログインした画面（$USER_A）]"
for path in MainMenuServlet TaskMenuServlet UserMenuServlet "AddTaskServlet?action=input" \
	"EditPassWordServlet?action=input" "EditUserIdServlet?action=input" "DeleteUserServlet?action=confirm" "LogoutServlet?action=confirm"; do
	check_page "$path"
done

echo
echo "[style.css]"
CSS="$(curl -s "$BASE/css/style.css")"
for want in '@media (max-width: 600px)' '.table-scroll' '.error-message' '.cell-red'; do
	if grep -qF -- "$want" <<<"$CSS"; then
		printf '  OK   %-36s（あり）\n' "$want"
	else
		printf '  NG   %-36s（期待 あり / 実際 なし）\n' "$want"
		FAILED=1
	fi
done

echo
if [[ "$FAILED" == 0 ]]; then
	echo "結果：すべて期待どおりです"
else
	echo "結果：期待と異なる項目があります"
fi
exit "$FAILED"
