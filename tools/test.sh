#!/usr/bin/env bash
# ------------------------------------------------------------------
# test.sh
# テスト（src/test/java）を、Dockerの中のMavenで実行する（リポジトリのフォルダで実行する）
#
# 使い方
#   bash tools/test.sh                                   # すべてのテストを実行する（mvn test）
#   bash tools/test.sh -Dtest=InputIdCheckLogicTest      # 1つのテストクラスだけ実行する
#
# 手元に Java や Maven を入れなくても、GitHub Actions と同じ Java 17・Maven でテストできる。
# リポジトリのフォルダは読み取り専用でマウントし、コンテナの中にコピーしてから実行する
# （そのまま実行すると、target/ がrootの所有になり、後から消しにくくなるため）。
# ダウンロードしたライブラリは、Dockerのボリューム taskmanager-m2 に残すので、2回目以降は速い。
# ------------------------------------------------------------------
set -euo pipefail

cd "$(dirname "$0")/.."

docker run --rm \
	-v "$PWD":/src:ro \
	-v taskmanager-m2:/root/.m2 \
	maven:3.9-eclipse-temurin-17 \
	sh -c 'mkdir /app && tar -C /src --exclude=./target --exclude=./.git -cf - . | tar -C /app -xf - && cd /app && mvn -B test "$@"' sh "$@"
