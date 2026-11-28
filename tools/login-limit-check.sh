#!/usr/bin/env bash
# ------------------------------------------------------------------
# login-limit-check.sh
# ログインの試行回数の制限の確認スクリプト（ローカルのDocker環境に対して、リポジトリのフォルダで実行する）
#
# 確認すること
#   1. 同じユーザーIDで5回失敗すると、正しいパスワードでもログインできなくなること（429）
#   2. 大文字・小文字を変えたユーザーIDでも、制限を逃れられないこと
#   3. ほかのユーザーIDは、制限されないこと
#   4. 同じIPアドレスから20回失敗すると、そのIPアドレスからはログインできなくなること
#   5. ほかのIPアドレスからは、ログインできること
#
# 接続元のIPアドレスは、X-Forwarded-For ヘッダーで毎回変える。
# ローカルでは、Dockerのネットワーク（172.16.0.0/12 など）から届くリクエストを、
# 本番のApacheと同じ「信用できるプロキシ」として扱うため、このヘッダーの値が接続元として使われる。
# そのため、このスクリプトで制限がかかっても、ほかの確認スクリプト（ヘッダーなし）には影響しない。
#
# 使い方
#   docker compose up -d --build
#   bash tools/login-limit-check.sh
#
# ※本番環境では実行しないこと（テスト用のユーザーが作られるため）
# ------------------------------------------------------------------
set -uo pipefail

BASE="${1:-http://localhost:8080/TaskManager}"
PASS='Passw0rd!'
STAMP="$(date +%s)"
USER_ID="limit${STAMP}"			# 制限を確認するユーザー
OTHER_USER="limitok${STAMP}"	# 制限されないことを確認するユーザー
NET="198.18.$((RANDOM % 256))"	# このスクリプトで使うIPアドレス（ベンチマーク用のアドレス範囲）
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

FAILED=0

check() {
	local label="$1" expected="$2" actual="$3"
	if [[ "$actual" == "$expected" ]]; then
		printf '  OK   %-50s（期待 %s / 実際 %s）\n' "$label" "$expected" "$actual"
	else
		printf '  NG   %-50s（期待 %s / 実際 %s）\n' "$label" "$expected" "$actual"
		FAILED=1
	fi
}

token() {
	curl -s -b "$1" -c "$1" -A 'login-limit-check' "$BASE/RegisterUserServlet?action=input" \
		| grep -o 'name="csrfToken" value="[^"]*"' | head -1 | sed 's/.*value="\([^"]*\)"/\1/'
}

# 新規登録する（$1=ユーザーID）
register() {
	local jar="$WORK/reg-$RANDOM.txt" t
	for action in "" "register"; do
		t="$(token "$jar")"
		if [[ -z "$action" ]]; then
			curl -s -o /dev/null -b "$jar" -c "$jar" -A 'login-limit-check' -X POST "$BASE/RegisterUserServlet" \
				--data-urlencode "csrfToken=$t" --data-urlencode "user-ID=$1" \
				--data-urlencode "pass-word=$PASS" --data-urlencode "pass-word-confirm=$PASS"
		else
			curl -s -o /dev/null -b "$jar" -c "$jar" -A 'login-limit-check' -X POST "$BASE/RegisterUserServlet" \
				--data-urlencode "csrfToken=$t" --data-urlencode "action=register"
		fi
	done
}

# ログインを試し、「HTTPステータス 結果」を返す（$1=ユーザーID, $2=パスワード, $3=接続元のIPアドレス）
# 結果：成功（ログインできた）・失敗（IDかパスワードの誤り）・制限（試行回数の制限）
login_try() {
	local jar="$WORK/login-$RANDOM$RANDOM.txt" t code result
	t="$(token "$jar")"
	code="$(curl -s -o "$WORK/body.html" -D "$WORK/headers.txt" -w '%{http_code}' -b "$jar" -c "$jar" \
		-A 'login-limit-check' -H "X-Forwarded-For: $3" -X POST "$BASE/LoginServlet" \
		--data-urlencode "csrfToken=$t" --data-urlencode "user-ID=$1" --data-urlencode "pass-word=$2")"
	if grep -q '一時的にログインを制限' "$WORK/body.html"; then
		result="制限"
	elif grep -q '誤っております' "$WORK/body.html"; then
		result="失敗"
	elif [[ "$(curl -s -o /dev/null -w '%{http_code}' -b "$jar" -A 'login-limit-check' "$BASE/TaskMenuServlet")" == 200 ]]; then
		result="成功"
	else
		result="不明"
	fi
	echo "$code $result"
}

echo "対象：$BASE"
echo "接続元のIPアドレス：$NET.*（X-Forwarded-For）"
echo

register "$USER_ID"
register "$OTHER_USER"

# ---- 1・2・3. ユーザーID単位の制限 ----
echo "[ユーザーID単位の制限（$USER_ID）]"
for i in 1 2 3 4 5; do
	check "${i}回目：違うパスワード（IPアドレスは毎回変える）" "200 失敗" "$(login_try "$USER_ID" 'Wrong-Passw0rd!' "$NET.$i")"
done
check "6回目：正しいパスワードでも、ログインできない" "429 制限" "$(login_try "$USER_ID" "$PASS" "$NET.6")"
retry="$(grep -i '^Retry-After:' "$WORK/headers.txt" | tr -d '\r' | awk '{print $2}')"
check "Retry-After ヘッダーで、待ち時間（秒）を返す" "あり" "$([[ "$retry" =~ ^[0-9]+$ ]] && echo あり || echo なし)"
check "大文字にしたユーザーIDでも、ログインできない" "429 制限" "$(login_try "${USER_ID^^}" "$PASS" "$NET.7")"
check "ほかのユーザーIDは、ログインできる" "200 成功" "$(login_try "$OTHER_USER" "$PASS" "$NET.8")"

# ---- 4・5. IPアドレス単位の制限 ----
echo
echo "[IPアドレス単位の制限（$NET.100）]"
fails=0
for i in $(seq 1 20); do
	[[ "$(login_try "nosuch${STAMP}u$i" 'Wrong-Passw0rd!' "$NET.100")" == "200 失敗" ]] && fails=$((fails + 1))
done
check "存在しないユーザーIDで20回失敗する" 20 "$fails"
check "同じIPアドレスからは、正しいパスワードでもログインできない" "429 制限" "$(login_try "$OTHER_USER" "$PASS" "$NET.100")"
check "ほかのIPアドレスからは、ログインできる" "200 成功" "$(login_try "$OTHER_USER" "$PASS" "$NET.101")"

echo
if [[ "$FAILED" == 0 ]]; then
	echo "結果：すべて期待どおりです"
else
	echo "結果：期待と異なる項目があります"
fi
exit "$FAILED"
