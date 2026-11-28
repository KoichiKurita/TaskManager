# Dockerfile
# ローカル開発用：ソースコードからWARをビルドし、Tomcat 9（Java 17）で動かす
# 本番（さくらのVPS）はDockerを使わず、GitHub Actionsでビルドしたwarを配置する

# ---------- ステージ1：ビルド ----------
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app

# 先に依存ライブラリだけ取得しておく（pom.xmlが変わらなければキャッシュが効き、2回目以降が速い）
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

COPY src ./src
RUN mvn -B -q package

# ---------- ステージ2：実行 ----------
FROM tomcat:9.0-jdk17-temurin

# Tomcat自体のエラー画面（アプリに届く前に起きたエラー）に、例外の内容やTomcatのバージョンを出さない
# （本番の /opt/tomcat/conf/server.xml にも、同じ設定を入れる）
RUN sed -i 's#</Host>#  <Valve className="org.apache.catalina.valves.ErrorReportValve" showReport="false" showServerInfo="false" />\n      </Host>#' /usr/local/tomcat/conf/server.xml \
 && grep -q 'showServerInfo="false"' /usr/local/tomcat/conf/server.xml

# Tomcat付属のサンプルアプリを削除し、ビルドしたWARだけを配置する
RUN rm -rf /usr/local/tomcat/webapps/*
COPY --from=build /app/target/TaskManager.war /usr/local/tomcat/webapps/TaskManager.war

EXPOSE 8080
