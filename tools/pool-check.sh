#!/usr/bin/env bash
# ------------------------------------------------------------------
# pool-check.sh
# DBへの接続の使い回し（コネクションプール）の確認スクリプト
# （ローカルのDocker環境に対して、リポジトリのフォルダで実行する）
#
# 確認すること
#   ヘルスチェック（/health）に続けてアクセスしたとき、DBへの新しい接続が、毎回は作られないこと
#   MySQLの状態変数 Connections（起動してから受け付けた接続の数）の増え方で確かめる
#
# 使い方
#   docker compose up -d --build
#   bash tools/pool-check.sh
# ------------------------------------------------------------------
set -uo pipefail

BASE="${1:-http://localhost:8080/TaskManager}"
REQUESTS=20

# MySQLが受け付けた接続の数（この問い合わせ自体も、1回の接続として数えられる）
connections() {
	docker compose exec -T db mysql -u taskmanager -plocalpass -N -B \
		-e "SHOW GLOBAL STATUS LIKE 'Connections'" 2>/dev/null | awk '{print $2}'
}

echo "対象：$BASE"
if [[ "$(curl -s -o /dev/null -w '%{http_code}' "$BASE/health")" != 200 ]]; then
	echo "アプリに接続できないか、ヘルスチェックがOKになりません。docker compose ps を確認してください。"
	exit 2
fi

before="$(connections)"
for _ in $(seq 1 "$REQUESTS"); do
	curl -s -o /dev/null "$BASE/health"
done
after="$(connections)"

# 2回の問い合わせ（before・after）の分を引く
opened=$(( after - before - 1 ))
echo "ヘルスチェック ${REQUESTS}回で、新しく作られたDBへの接続：${opened}回"

if (( opened < REQUESTS / 2 )); then
	echo "  OK   接続を使い回している（1回ごとに新しく接続していない）"
	echo
	echo "結果：すべて期待どおりです"
	exit 0
else
	echo "  NG   アクセスのたびに、新しく接続している"
	echo
	echo "結果：期待と異なる項目があります"
	exit 1
fi
