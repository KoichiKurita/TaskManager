#!/usr/bin/env bash
# ------------------------------------------------------------------
# password-check.sh
# パスワードの保存方式の確認スクリプト（ローカルのDocker環境に対して、リポジトリのフォルダで実行する）
#
# 確認すること
#   1. 新規登録したユーザーは、新方式（PBKDF2）で保存され、正しいパスワードでだけログインできること
#   2. DBに旧方式の値が残っていても、その値ではログインできないこと（旧方式の照合を削除したため）
#   3. ログイン中にログイン画面を開いても、パスワードがHTMLに埋め込まれないこと
#   4. パスワード変更で、現在のパスワードをDBのハッシュ値と照合していること
#   5. & などの記号を含むパスワードの文字数を、エスケープする前の文字数で数えること（#45）
#
# 使い方
#   docker compose up -d --build
#   bash tools/password-check.sh
#
# ※本番環境では実行しないこと（テスト用のユーザーが作られ、DBを直接参照するため）
# ------------------------------------------------------------------
set -uo pipefail

BASE="${1:-http://localhost:8080/TaskManager}"
PASS='Passw0rd!'
NEW_USER="pwcheck$(date +%s)"			# このスクリプトで新しく作るユーザー
LEGACY_USER="pwlegacy$(date +%s)"		# 旧方式の値を入れて確認するユーザー
AMP_USER="pwamp$(date +%s)"				# & を含むパスワードで登録するユーザー
AMP_PASS='Pa&&&&&0rd!x'					# 12文字（エスケープすると & が &amp; になり、32文字になる）
NEW_PASS='N3w-Passw0rd!'
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

FAILED=0

check() {
	local label="$1" expected="$2" actual="$3"
	if [[ "$actual" == "$expected" ]]; then
		printf '  OK   %-52s（期待 %s / 実際 %s）\n' "$label" "$expected" "$actual"
	else
		printf '  NG   %-52s（期待 %s / 実際 %s）\n' "$label" "$expected" "$actual"
		FAILED=1
	fi
}

# DBに保存されている値の方式（先頭14文字が pbkdf2_sha256$ なら新方式）
stored_format() {
	local v
	v="$(docker compose exec -T db mysql -u taskmanager -plocalpass links_prog_exercise -N -B \
		-e "SELECT LEFT(pass_word, 14) FROM users WHERE user_id = '$1'" 2>/dev/null)"
	case "$v" in
		'pbkdf2_sha256$') echo "新方式" ;;
		'') echo "ユーザーなし" ;;
		*) echo "旧方式" ;;
	esac
}

token() {
	curl -s -b "$1" -c "$1" -A 'password-check' "$BASE/RegisterUserServlet?action=input" \
		| grep -o 'name="csrfToken" value="[^"]*"' | head -1 | sed 's/.*value="\([^"]*\)"/\1/'
}

# CSRFトークンを付けてPOSTし、本文を返す（$1=Cookieファイル, $2=URL, 残り=curlの引数）
post() {
	local jar="$1" url="$2"; shift 2
	local t; t="$(token "$jar")"
	curl -s -b "$jar" -c "$jar" -A 'password-check' -X POST "$url" --data-urlencode "csrfToken=$t" "$@"
}

# ログインを試し、タスク一覧に入れるか（200）で成否を返す
login_status() {
	local jar="$WORK/$1-$RANDOM.txt"
	post "$jar" "$BASE/LoginServlet" --data-urlencode "user-ID=$1" --data-urlencode "pass-word=$2" >/dev/null
	curl -s -o /dev/null -w '%{http_code}' -b "$jar" -A 'password-check' "$BASE/TaskMenuServlet"
}

echo "対象：$BASE"
echo

# 新規登録する（$1=Cookieファイル, $2=ユーザーID, $3=パスワード（省略すると $PASS））
register() {
	local pw="${3:-$PASS}"
	post "$1" "$BASE/RegisterUserServlet" --data-urlencode "user-ID=$2" \
		--data-urlencode "pass-word=$pw" --data-urlencode "pass-word-confirm=$pw" >/dev/null
	post "$1" "$BASE/RegisterUserServlet" --data-urlencode "action=register" >/dev/null
}

# ---- 1. 新規登録は新方式 ----
echo "[新規登録（$NEW_USER）]"
JAR="$WORK/new.txt"
register "$JAR" "$NEW_USER"
check "登録直後の保存方式" "新方式" "$(stored_format "$NEW_USER")"
check "正しいパスワードでログインできる" 200 "$(login_status "$NEW_USER" "$PASS")"
check "違うパスワードではログインできない" 302 "$(login_status "$NEW_USER" 'Wrong-Passw0rd!')"

# ---- 2. 旧方式の値ではログインできない ----
echo
echo "[旧方式の値（$LEGACY_USER）]"
register "$WORK/legacy.txt" "$LEGACY_USER"
docker compose exec -T db mysql -u taskmanager -plocalpass links_prog_exercise \
	-e "UPDATE users SET pass_word = 'old-format-hash-value' WHERE user_id = '$LEGACY_USER'" 2>/dev/null
check "DBの値を旧方式の値に書き換えた" "旧方式" "$(stored_format "$LEGACY_USER")"
check "旧方式の値では、正しいパスワードでもログインできない" 302 "$(login_status "$LEGACY_USER" "$PASS")"
check "ログインを試しても、新方式に書き換わらない" "旧方式" "$(stored_format "$LEGACY_USER")"

# ---- 3. ログイン中のログイン画面にパスワードが埋め込まれない ----
if grep -qF "$PASS" <<<"$(curl -s -b "$JAR" -A 'password-check' "$BASE/LoginServlet")"; then
	check "ログイン中にログイン画面を開いても、パスワードが埋め込まれない" "埋め込まれない" "埋め込まれている"
else
	check "ログイン中にログイン画面を開いても、パスワードが埋め込まれない" "埋め込まれない" "埋め込まれない"
fi

# ---- 4. パスワード変更（現在のパスワードはDBと照合する） ----
echo
echo "[パスワード変更（$NEW_USER）]"
BODY="$(post "$JAR" "$BASE/EditPassWordServlet" --data-urlencode "current-pass-word=Wrong-Passw0rd!" \
	--data-urlencode "new-pass-word=$NEW_PASS" --data-urlencode "new-pass-word-confirm=$NEW_PASS")"
if grep -q '現在のパスワードが誤って' <<<"$BODY"; then
	check "現在のパスワードが違うと、変更できない" "エラー表示" "エラー表示"
else
	check "現在のパスワードが違うと、変更できない" "エラー表示" "エラーなし"
fi
post "$JAR" "$BASE/EditPassWordServlet" --data-urlencode "current-pass-word=$PASS" \
	--data-urlencode "new-pass-word=$NEW_PASS" --data-urlencode "new-pass-word-confirm=$NEW_PASS" >/dev/null
post "$JAR" "$BASE/EditPassWordServlet" --data-urlencode "action=register" >/dev/null
check "変更後のパスワードでログインできる" 200 "$(login_status "$NEW_USER" "$NEW_PASS")"
check "変更前のパスワードではログインできない" 302 "$(login_status "$NEW_USER" "$PASS")"
check "変更後の保存方式" "新方式" "$(stored_format "$NEW_USER")"

# ---- 5. & を含むパスワードの文字数（#45） ----
echo
echo "[& を含むパスワード（$AMP_USER）]"
register "$WORK/amp.txt" "$AMP_USER" "$AMP_PASS"
check "& を5つ含む12文字のパスワードで、登録できる" "新方式" "$(stored_format "$AMP_USER")"
check "そのパスワードで、ログインできる" 200 "$(login_status "$AMP_USER" "$AMP_PASS")"

echo
if [[ "$FAILED" == 0 ]]; then
	echo "結果：すべて期待どおりです"
else
	echo "結果：期待と異なる項目があります"
fi
exit "$FAILED"
