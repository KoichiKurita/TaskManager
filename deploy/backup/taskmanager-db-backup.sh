#!/usr/bin/env bash
# ------------------------------------------------------------------
# taskmanager-db-backup.sh
# TaskManager のDB（links_prog_exercise）を mysqldump でバックアップする（#68）
#
# 処理の流れ
#   1. mysqldump で、DBの中身をSQLの形で書き出し、gzip で圧縮する
#      （--single-transaction：アプリを止めずに、ある瞬間のそろった中身を取り出す。InnoDBのテーブルで使える）
#   2. 書き出したファイルが壊れていないか確かめる（gzip として読めるか・最後に「Dump completed」があるか）
#   3. 確かめられたら、正式なファイル名に変える（途中で失敗しても、中途半端なファイルが残らない）
#   4. KEEP_DAYS 日より古いバックアップを消す（新しいバックアップが成功したときだけ消す）
#
# 実行するのは systemd（taskmanager-db-backup.timer → taskmanager-db-backup.service）。手動でも実行できる
#   sudo systemctl start taskmanager-db-backup.service
#
# DBへの接続には、バックアップ専用のDBユーザー（読み取りだけの権限）を使う。
# 接続情報は CNF_FILE に置き、このスクリプトやGitには書かない。
#
# 配置場所：/usr/local/bin/taskmanager-db-backup.sh（所有者root、権限755）
# ------------------------------------------------------------------
set -euo pipefail

# ===== 設定（サーバーの環境に合わせて変更する） =====
DB_NAME="links_prog_exercise"                       # バックアップするDB
CNF_FILE="/etc/taskmanager-backup/backup.cnf"       # 接続情報（[client] user= / password=。所有者root、権限600）
BACKUP_DIR="/var/backups/taskmanager"               # 保存先（所有者root、権限700）
KEEP_DAYS=14                                        # 保持する日数
# ===================================================

log() { echo "[$(date '+%Y-%m-%d %H:%M:%S')] $*"; }

# 作るファイルを、root 以外から読めないようにする（DBの中身には、パスワードのハッシュ値などが入っている）
umask 077

if [[ ! -r "$CNF_FILE" ]]; then
	log "エラー：接続情報のファイル $CNF_FILE を読めません"
	exit 1
fi
mkdir -p "$BACKUP_DIR"

STAMP="$(date '+%Y%m%d-%H%M%S')"
FILE="${BACKUP_DIR}/${DB_NAME}-${STAMP}.sql.gz"
TMP_FILE="${FILE}.tmp"
# 途中で失敗したら、作りかけのファイルを消す
trap 'rm -f "$TMP_FILE"' EXIT

log "バックアップを開始します：${DB_NAME} → ${FILE}"

# --defaults-extra-file   ：接続情報をファイルから読む（コマンドラインにパスワードを書くと、ps で見えてしまう）
# --single-transaction    ：アプリを止めずに、ある瞬間のそろった中身を取り出す
# --no-tablespaces        ：テーブルスペースの情報を出さない（出すには PROCESS 権限が必要になるため）
# --set-gtid-purged=OFF   ：レプリケーション用の情報を出さない（別のDBに戻すときに邪魔になるため）
# pipefail なので、mysqldump が失敗すれば、gzip が成功していても、ここで止まる
mysqldump --defaults-extra-file="$CNF_FILE" \
	--single-transaction --no-tablespaces --set-gtid-purged=OFF \
	--default-character-set=utf8mb4 --hex-blob \
	"$DB_NAME" | gzip -9 > "$TMP_FILE"

# 書き出したファイルを確かめる
gzip -t "$TMP_FILE"
LAST_LINE="$(gzip -dc "$TMP_FILE" | tail -n 1)"
if [[ "$LAST_LINE" != "-- Dump completed"* ]]; then
	log "エラー：バックアップが最後まで書き出されていません（最後の行：${LAST_LINE}）"
	exit 1
fi

mv "$TMP_FILE" "$FILE"
log "バックアップが完了しました：$(du -h "$FILE" | cut -f1)"

# 古いバックアップを消す（ここに来るのは、新しいバックアップが成功したときだけ）
DELETED="$(find "$BACKUP_DIR" -maxdepth 1 -name "${DB_NAME}-*.sql.gz" -mtime +"$KEEP_DAYS" -print -delete | wc -l)"
log "${KEEP_DAYS}日より古いバックアップを ${DELETED} 件削除しました"

log "保存しているバックアップ：$(find "$BACKUP_DIR" -maxdepth 1 -name "${DB_NAME}-*.sql.gz" | wc -l) 件（$(du -sh "$BACKUP_DIR" | cut -f1)）"
log "ディスクの空き：$(df -h --output=avail "$BACKUP_DIR" | tail -n 1 | tr -d ' ')"
