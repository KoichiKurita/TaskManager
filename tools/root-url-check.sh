#!/usr/bin/env bash
# ------------------------------------------------------------------
# root-url-check.sh
# アプリのURL（/TaskManager/）を開いたときに、トップページへ移動するかの確認スクリプト（#87）
# （ローカルのDocker環境・本番のどちらにも使える。データは何も変えない）
#
# 使い方
#   bash tools/root-url-check.sh                                                   ← ローカル
#   bash tools/root-url-check.sh https://ik1-128-70577.vs.sakura.ne.jp/TaskManager   ← 本番
# ------------------------------------------------------------------
set -uo pipefail

BASE="${1:-http://localhost:8080/TaskManager}"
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

echo "対象：$BASE"
echo
# アプリのパス（/TaskManager）を取り出す（例：https://example.com/TaskManager → /TaskManager）
APP_PATH="/${BASE#*://*/}"

check "/ はトップページへリダイレクトする" "302 ${APP_PATH}/TopPageServlet" \
	"$(curl -s -o /dev/null -w '%{http_code} %{redirect_url}' "$BASE/" | sed -E 's#^([0-9]+) https?://[^/]+#\1 #')"
check "/ を開くと、最後はトップページ（200）" "200 ${APP_PATH}/TopPageServlet" \
	"$(curl -s -L -o /dev/null -w '%{http_code} %{url_effective}' "$BASE/" | sed -E 's#^([0-9]+) https?://[^/]+#\1 #')"
check "最後の / が無くても、トップページ（200）" "200 ${APP_PATH}/TopPageServlet" \
	"$(curl -s -L -o /dev/null -w '%{http_code} %{url_effective}' "$BASE" | sed -E 's#^([0-9]+) https?://[^/]+#\1 #')"
check "トップページは今までどおり（200）" "200" "$(curl -s -o /dev/null -w '%{http_code}' "$BASE/TopPageServlet")"
check "存在しないページは、今までどおり404" "404" "$(curl -s -o /dev/null -w '%{http_code}' "$BASE/no-such-page")"

echo
if [[ "$FAILED" == 0 ]]; then
	echo "結果：すべて期待どおりです"
else
	echo "結果：期待と異なる項目があります"
fi
exit "$FAILED"
