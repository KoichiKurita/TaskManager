#!/usr/bin/env bash
# ------------------------------------------------------------------
# deploy-taskmanager.sh
# さくらのVPS上で実行するデプロイスクリプト（GitHub ActionsからSSH経由で呼ばれる）
#
# 処理の流れ
#   1. 現在動いているWARをバックアップ（最新5世代を保持）
#   2. アップロードされた新しいWARを webapps に配置（Tomcatが自動で再デプロイする）
#   3. /health に問い合わせ、新しいコミットのWARが起動してDBに接続できるか確認
#   4. 確認できなければ、バックアップしたWARに戻す（自動ロールバック）
#
# 使い方（deployユーザーから sudo で実行）
#   sudo /usr/local/bin/deploy-taskmanager.sh <コミットID(40桁)>
#
# 配置場所：/usr/local/bin/deploy-taskmanager.sh（所有者root、権限755）
# ------------------------------------------------------------------
set -euo pipefail

# ===== 設定（サーバーの環境に合わせて変更する） =====
APP_NAME="TaskManager"                              # WARファイル名 = コンテキストパス
TOMCAT_USER="tomcat"                                # Tomcatを動かしているOSユーザー
WEBAPPS_DIR="/opt/tomcat/webapps"                   # Tomcatのwebappsディレクトリ
UPLOAD_WAR="/home/deploy/upload/${APP_NAME}.war"    # GitHub Actionsがアップロードする場所
BACKUP_DIR="/opt/tomcat-backup/${APP_NAME}"         # バックアップの保存先
BACKUP_KEEP=5                                       # バックアップの保持世代数
HEALTH_URL="http://localhost:8080/${APP_NAME}/health"
HEALTH_RETRY=24                                     # ヘルスチェックの試行回数
HEALTH_INTERVAL=5                                   # 試行の間隔（秒）→ 最大 24×5 = 120秒待つ
# ===================================================

log() { echo "[$(date '+%Y-%m-%d %H:%M:%S')] $*"; }

# ----- 引数チェック（sudoで実行されるため、想定外の値は受け付けない） -----
EXPECTED_COMMIT="${1:-}"
if [[ ! "$EXPECTED_COMMIT" =~ ^[0-9a-f]{40}$ ]]; then
	log "エラー：引数にコミットID（40桁の16進数）を指定してください"
	exit 2
fi

if [[ ! -f "$UPLOAD_WAR" ]]; then
	log "エラー：アップロードされたWARがありません：${UPLOAD_WAR}"
	exit 1
fi

DEPLOYED_WAR="${WEBAPPS_DIR}/${APP_NAME}.war"
TMP_WAR="${WEBAPPS_DIR}/.${APP_NAME}.war.tmp"   # .warで終わらない名前なのでTomcatは無視する

# ----- 1. バックアップ -----
mkdir -p "$BACKUP_DIR"
BACKUP_FILE=""
if [[ -f "$DEPLOYED_WAR" ]]; then
	BACKUP_FILE="${BACKUP_DIR}/${APP_NAME}.war.$(date '+%Y%m%d%H%M%S')"
	cp -p "$DEPLOYED_WAR" "$BACKUP_FILE"
	log "バックアップしました：${BACKUP_FILE}"

	# 古いバックアップを削除（ファイル名の日時で新しい順に並べ、BACKUP_KEEP件より後を削除）
	mapfile -t BACKUPS < <(printf '%s\n' "${BACKUP_DIR}/${APP_NAME}.war."* | sort -r)
	for OLD in "${BACKUPS[@]:BACKUP_KEEP}"; do
		rm -f -- "$OLD"
		log "古いバックアップを削除しました：${OLD}"
	done
else
	log "既存のWARが無いため、バックアップはスキップします（初回デプロイ）"
fi

# ----- 2. 新しいWARを配置 -----
# 一時ファイルにコピーしてから mv で置き換える（同じディレクトリ内の mv は一瞬で終わるため、
# Tomcatが書き込み途中のWARを読み込んでしまうことを防げる）
install -o "$TOMCAT_USER" -g "$TOMCAT_USER" -m 640 "$UPLOAD_WAR" "$TMP_WAR"
mv -f "$TMP_WAR" "$DEPLOYED_WAR"
rm -f "$UPLOAD_WAR"
log "新しいWARを配置しました（commit=${EXPECTED_COMMIT}）。Tomcatの再デプロイを待ちます"

# ----- 3. ヘルスチェック -----
# 古いWARが応答している間は commit が一致しないので、新しいWARに切り替わるまで待つ
for i in $(seq 1 "$HEALTH_RETRY"); do
	sleep "$HEALTH_INTERVAL"
	# 503（DB接続NG）の場合も本文をログに残したいので、curlの -f（エラー時に本文を捨てる）は付けない
	BODY="$(curl -sS --max-time 5 "$HEALTH_URL" 2>/dev/null || true)"
	if [[ "$BODY" == *"status=OK"* && "$BODY" == *"commit=${EXPECTED_COMMIT}"* ]]; then
		log "ヘルスチェックOK（${i}回目）：${BODY}"
		log "デプロイが完了しました"
		exit 0
	fi
	log "ヘルスチェック待機中（${i}/${HEALTH_RETRY}）：${BODY:-応答なし}"
done

# ----- 4. ロールバック -----
log "エラー：ヘルスチェックが規定時間内に成功しませんでした"
if [[ -n "$BACKUP_FILE" ]]; then
	install -o "$TOMCAT_USER" -g "$TOMCAT_USER" -m 640 "$BACKUP_FILE" "$TMP_WAR"
	mv -f "$TMP_WAR" "$DEPLOYED_WAR"
	log "バックアップのWARに戻しました：${BACKUP_FILE}"
else
	log "戻すバックアップが無いため、ロールバックはできません"
fi
exit 1
