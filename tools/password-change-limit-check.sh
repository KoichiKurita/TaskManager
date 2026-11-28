#!/usr/bin/env bash
# ------------------------------------------------------------------
# password-change-limit-check.sh
# パスワード変更の「現在のパスワード」の確認に、試行回数の制限がかかっているかの確認スクリプト
# （ローカルのDocker環境に対して、リポジトリのフォルダで実行する）
#
# 確認すること
#   1. 現在のパスワードを5回まちがえると、6回目は正しいパスワードでも受け付けない（確認画面に進めない）
#   2. 失敗の回数はログインと共通なので、ログインも一時的に制限される
#   3. ほかのユーザーは、制限されずにパスワードを変更できる
#   4. 失敗が5回になる前に正しいパスワードを入れれば、失敗の記録が消える
#
# 使い方
#   docker compose up -d --build   ← アプリを起動し直すと、失敗の記録（メモリ上）が消える
#   bash tools/password-change-limit-check.sh
#
# ※本番環境では実行しないこと（テスト用のユーザーが作られるため）
# ------------------------------------------------------------------
set -uo pipefail

BASE="${1:-http://localhost:8080/TaskManager}"
PASS='Passw0rd!'
NEW_PASS='NewPassw0rd!'
WRONG='Wrong-Passw0rd!'
STAMP="$(date +%s)"
USER_A="pwlimit${STAMP}a"		# 5回まちがえるユーザー
USER_B="pwlimit${STAMP}b"		# ほかのユーザー
USER_C="pwlimit${STAMP}c"		# 4回まちがえてから、正しいパスワードを入れるユーザー
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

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

token() {
	curl -s -b "$1" -c "$1" -A 'password-change-limit-check' "$BASE/RegisterUserServlet?action=input" \
		| grep -o 'name="csrfToken" value="[^"]*"' | head -1 | sed 's/.*value="\([^"]*\)"/\1/'
}

# POSTを送り、画面の中身を $WORK/body.html に保存する
post() {
	local jar="$1" url="$2"; shift 2
	local t; t="$(token "$jar")"
	curl -s -o "$WORK/body.html" -b "$jar" -c "$jar" -A 'password-change-limit-check' \
		-X POST "$url" --data-urlencode "csrfToken=$t" "$@"
}

register() {
	post "$1" "$BASE/RegisterUserServlet" --data-urlencode "user-ID=$2" \
		--data-urlencode "pass-word=$PASS" --data-urlencode "pass-word-confirm=$PASS"
	post "$1" "$BASE/RegisterUserServlet" --data-urlencode "action=register"
}

# パスワード変更の入力画面から送信し、結果を返す（$1=Cookieファイル, $2=現在のパスワードとして入れる値）
#   制限：受け付けを止めている　誤り：現在のパスワードが違う　確認画面：確認画面に進んだ
change_pw() {
	post "$1" "$BASE/EditPassWordServlet" --data-urlencode "current-pass-word=$2" \
		--data-urlencode "new-pass-word=$NEW_PASS" --data-urlencode "new-pass-word-confirm=$NEW_PASS"
	if grep -q '一時的に受け付けを止めています' "$WORK/body.html"; then
		echo "制限"
	elif grep -q '現在のパスワードが誤って' "$WORK/body.html"; then
		echo "誤り"
	elif grep -q 'パスワード変更確認画面' "$WORK/body.html"; then
		echo "確認画面"
	else
		echo "その他"
	fi
}

# ログインを試し、結果を返す（制限・失敗・成功）
login() {
	local jar="$WORK/login-$RANDOM.txt"
	post "$jar" "$BASE/LoginServlet" --data-urlencode "user-ID=$1" --data-urlencode "pass-word=$2"
	if grep -q '一時的にログインを制限' "$WORK/body.html"; then
		echo "制限"
	elif grep -q '誤っております' "$WORK/body.html"; then
		echo "失敗"
	elif [[ "$(curl -s -o /dev/null -w '%{http_code}' -b "$jar" -A 'password-change-limit-check' "$BASE/TaskMenuServlet")" == 200 ]]; then
		echo "成功"
	else
		echo "その他"
	fi
}

echo "対象：$BASE"
if [[ "$(curl -s -o /dev/null -w '%{http_code}' "$BASE/health")" != 200 ]]; then
	echo "アプリに接続できないか、ヘルスチェックがOKになりません。docker compose ps を確認してください。"
	exit 2
fi
echo

JAR_A="$WORK/a.txt"; JAR_B="$WORK/b.txt"; JAR_C="$WORK/c.txt"
register "$JAR_A" "$USER_A"
register "$JAR_B" "$USER_B"
register "$JAR_C" "$USER_C"

echo "[現在のパスワードを5回まちがえる（$USER_A）]"
results=""
for _ in 1 2 3 4 5; do
	results+="$(change_pw "$JAR_A" "$WRONG") "
done
check "1〜5回目は「現在のパスワードが誤り」" "誤り 誤り 誤り 誤り 誤り" "${results% }"
check "6回目は、正しいパスワードでも受け付けない" "制限" "$(change_pw "$JAR_A" "$PASS")"
check "失敗の回数はログインと共通（ログインも制限）" "制限" "$(login "$USER_A" "$PASS")"

echo
echo "[ほかのユーザー（$USER_B）]"
check "制限されずに、確認画面に進める" "確認画面" "$(change_pw "$JAR_B" "$PASS")"

echo
echo "[4回まちがえてから、正しいパスワードを入れる（$USER_C）]"
for _ in 1 2 3 4; do
	change_pw "$JAR_C" "$WRONG" >/dev/null
done
check "5回目に正しいパスワードを入れると、確認画面に進める" "確認画面" "$(change_pw "$JAR_C" "$PASS")"
results=""
for _ in 1 2 3 4; do
	results+="$(change_pw "$JAR_C" "$WRONG") "
done
check "失敗の記録が消えたので、また4回まちがえても制限されない" "誤り 誤り 誤り 誤り" "${results% }"
check "そのあと正しいパスワードで、確認画面に進める" "確認画面" "$(change_pw "$JAR_C" "$PASS")"

echo
if [[ "$FAILED" == 0 ]]; then
	echo "結果：すべて期待どおりです"
else
	echo "結果：期待と異なる項目があります"
fi
exit "$FAILED"
