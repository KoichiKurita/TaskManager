#!/usr/bin/env bash
# ------------------------------------------------------------------
# taskmanager-db-restore-check.sh
# いちばん新しいバックアップを、確認用のDBに戻してみて、本当に戻せるかを確かめる（#68）
#
# 本番のDB（links_prog_exercise）には触れない。確認用のDB（taskmanager_restore_check）を作って戻し、
# テーブルの一覧と件数を、本番のDBと並べて表示する。終わったら確認用のDBは消す。
#
# 「バックアップを取っている」だけでは不十分で、「そのバックアップから戻せる」ことを確かめて初めて意味がある。
# バックアップの仕組みを変えたときや、ときどき（月に1回など）実行する。
#
# 使い方（VPSの centos ユーザーで、sudo を付けずに実行する）
#   taskmanager-db-restore-check.sh
#   ・DBの操作は、centos ユーザーの mysql の設定（login-path）で行う
#   ・バックアップのファイルは root しか読めないので、読むときだけ sudo を使う
#
# 配置場所：/usr/local/bin/taskmanager-db-restore-check.sh（所有者root、権限755）
# ------------------------------------------------------------------
set -euo pipefail

# ===== 設定（taskmanager-db-backup.sh と合わせる） =====
DB_NAME="links_prog_exercise"                       # 本番のDB（比べるだけで、変更しない）
CHECK_DB="taskmanager_restore_check"                # 確認用のDB（毎回作り直し、最後に消す）
BACKUP_DIR="/var/backups/taskmanager"
# ===================================================

log() { echo "[$(date '+%Y-%m-%d %H:%M:%S')] $*"; }

# 念のため：確認用のDBの名前が、本番のDBと同じなら止める（本番のDBを消さないように）
if [[ "$CHECK_DB" == "$DB_NAME" ]]; then
	log "エラー：確認用のDBの名前が、本番のDBと同じです"
	exit 2
fi

LATEST="$(sudo find "$BACKUP_DIR" -maxdepth 1 -name "${DB_NAME}-*.sql.gz" | sort | tail -n 1)"
if [[ -z "$LATEST" ]]; then
	log "エラー：${BACKUP_DIR} にバックアップがありません"
	exit 1
fi
log "戻すバックアップ：${LATEST}"

# 終わったら（途中で失敗しても）、確認用のDBを消す
trap 'mysql -e "DROP DATABASE IF EXISTS \`${CHECK_DB}\`;"' EXIT

mysql -e "DROP DATABASE IF EXISTS \`${CHECK_DB}\`; CREATE DATABASE \`${CHECK_DB}\` CHARACTER SET utf8mb4;"
sudo gzip -dc "$LATEST" | mysql "$CHECK_DB"
log "確認用のDB ${CHECK_DB} に戻しました"

# テーブルの一覧を比べる
tables() {
	mysql -N -B -e "SELECT table_name FROM information_schema.tables WHERE table_schema = '$1' ORDER BY table_name;"
}
LIVE_TABLES="$(tables "$DB_NAME")"
RESTORED_TABLES="$(tables "$CHECK_DB")"

echo
for t in $LIVE_TABLES; do
	live="$(mysql -N -B -e "SELECT COUNT(*) FROM \`${DB_NAME}\`.\`${t}\`;")"
	if grep -qx "$t" <<<"$RESTORED_TABLES"; then
		restored="$(mysql -N -B -e "SELECT COUNT(*) FROM \`${CHECK_DB}\`.\`${t}\`;")"
	else
		restored="（無い）"
	fi
	echo "  ${t}：バックアップ ${restored} 件 / 本番（今） ${live} 件"
done
echo

if [[ "$LIVE_TABLES" == "$RESTORED_TABLES" ]]; then
	log "結果：すべてのテーブルを戻せました（件数の違いは、バックアップの後に増えた・減ったデータです）"
else
	log "結果：テーブルの一覧が本番と違います"
	exit 1
fi
