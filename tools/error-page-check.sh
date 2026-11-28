#!/usr/bin/env bash
# ------------------------------------------------------------------
# error-page-check.sh
# エラーページの確認スクリプト（ローカルのDocker環境に対して、リポジトリのフォルダで実行する）
#
# 確認すること
#   1. 404・405・400・403 のとき、共通のエラーページが表示され、ステータスコードはそのままであること
#   2. エラーの画面に、Tomcatのバージョンや例外の内容（スタックトレース）が出ないこと
#   3. アプリに届く前のエラー（不正なURL）でも、Tomcatのバージョンが出ないこと
#   4. DBが止まっているとき、「パスワードが違う」ではなく、500のエラーページが表示されること
#      （このスクリプトは、確認のために、DBのコンテナを一時的に止めて、最後に起動し直す）
#
# 使い方
#   docker compose up -d --build
#   bash tools/error-page-check.sh
#
# ※本番環境では実行しないこと
# ------------------------------------------------------------------
set -uo pipefail

BASE="${1:-http://localhost:8080/TaskManager}"
WORK="$(mktemp -d)"
# 途中で失敗しても、DBのコンテナは必ず起動し直す
trap 'docker compose start db >/dev/null 2>&1; rm -rf "$WORK"' EXIT

FAILED=0

check() {
	local label="$1" expected="$2" actual="$3"
	if [[ "$actual" == "$expected" ]]; then
		printf '  OK   %-46s（期待 %s / 実際 %s）\n' "$label" "$expected" "$actual"
	else
		printf '  NG   %-46s（期待 %s / 実際 %s）\n' "$label" "$expected" "$actual"
		FAILED=1
	fi
}

# リクエストを送り、「ステータスコード 画面の種類」を返す（残りの引数はcurlにそのまま渡す）
# 画面の種類：
#   内部情報（Tomcatのバージョンや例外の内容が見える）・共通（共通のエラーページ）・
#   標準（Tomcatの標準の画面だが、内部情報は見えない）・その他
fetch() {
	local code kind
	code="$(curl -s -o "$WORK/body.html" -w '%{http_code}' -A 'error-page-check' "$@")"
	if grep -q -E 'Apache Tomcat/|Exception|\.java:[0-9]+' "$WORK/body.html"; then
		kind="内部情報"
	elif grep -q 'エラーコード' "$WORK/body.html"; then
		kind="共通"
	elif grep -q 'HTTP Status' "$WORK/body.html"; then
		kind="標準"
		kind="共通"
	else
		kind="その他"
	fi
	echo "$code $kind"
}

# CSRFトークンを取り出す（$1=Cookieファイル）
token() {
	curl -s -b "$1" -c "$1" -A 'error-page-check' "$BASE/RegisterUserServlet?action=input" \
		| grep -o 'name="csrfToken" value="[^"]*"' | head -1 | sed 's/.*value="\([^"]*\)"/\1/'
}

echo "対象：$BASE"
echo

# アプリが動いていなければ、確認できないので止まる（DBのコンテナが止まったままにならないよう、ここで確かめる）
if [[ "$(curl -s -o /dev/null -w '%{http_code}' "$BASE/health")" != 200 ]]; then
	echo "アプリに接続できないか、ヘルスチェックがOKになりません。"
	echo "docker compose ps で、db が healthy・app が Up になっているか確認してください。"
	trap - EXIT
	rm -rf "$WORK"
	exit 2
fi

echo "[アプリのエラー]"
check "存在しないURL" "404 共通" "$(fetch "$BASE/no-such-page")"
check "POSTだけの操作をGETで送る" "405 共通" "$(fetch "$BASE/RegisterUserServlet?action=register")"
check "想定していないパラメータ" "400 共通" "$(fetch "$BASE/RegisterUserServlet?action=unknown")"
check "CSRFトークンの無いPOST" "403 共通" "$(fetch -X POST "$BASE/LoginServlet" --data 'user-ID=x')"
check "/error を直接開く" "404 共通" "$(fetch "$BASE/error")"

echo
echo "[アプリに届く前のエラー]"
result="$(fetch "$BASE/%ZZ")"
check "不正なURLは、400になる" "400" "${result%% *}"
check "不正なURLの画面に、バージョンや例外の内容が無い" "なし" "$([[ "${result#* }" == "内部情報" ]] && echo あり || echo なし)"

echo
echo "[DBが止まっているとき]"
docker compose stop db >/dev/null 2>&1
JAR="$WORK/jar.txt"
T="$(token "$JAR")"
check "ログインすると、500のエラーページになる" "500 共通" \
	"$(fetch -b "$JAR" -c "$JAR" -X POST "$BASE/LoginServlet" --data-urlencode "csrfToken=$T" \
		--data-urlencode 'user-ID=errorcheck01' --data-urlencode 'pass-word=Passw0rd!')"
check "「パスワードが違う」とは表示しない" "表示しない" \
	"$(grep -q '誤っております' "$WORK/body.html" && echo 表示する || echo 表示しない)"
# ログは一度ファイルに保存してから探す
# （パイプで grep -q に渡すと、grep が先に終わったときに docker compose logs がエラーで終わり、
#   set -o pipefail のため、見つかっていても「失敗」と判定されてしまう）
docker compose logs app --no-log-prefix --since 1m > "$WORK/app.log" 2>/dev/null
check "ログに、例外の内容が ERROR で残る" "あり" \
	"$(grep -q 'ERROR.*ErrorPageServlet.*例外が発生しました' "$WORK/app.log" && echo あり || echo なし)"
docker compose start db >/dev/null 2>&1
# MySQLの準備ができるまで（ヘルスチェックが200になるまで）、最大60秒待つ
for _ in $(seq 1 30); do
	[[ "$(curl -s -o /dev/null -w '%{http_code}' "$BASE/health")" == 200 ]] && break
	sleep 2
done
echo "  （DBのコンテナを起動し直しました。ヘルスチェック：$(curl -s -o /dev/null -w '%{http_code}' "$BASE/health")）"

echo
if [[ "$FAILED" == 0 ]]; then
	echo "結果：すべて期待どおりです"
else
	echo "結果：期待と異なる項目があります"
fi
exit "$FAILED"
