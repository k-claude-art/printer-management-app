# プリンター管理ダッシュボードを、1つのアプリ（Spring Boot が画面と API の両方を返す）にまとめて動かす。
# 3段階で作る：① Angular をビルド → ② Spring Boot に画面を入れてビルド・テスト → ③ 実行に必要なものだけの小さいイメージ

# ① 画面（Angular）をビルドする
FROM node:24-alpine AS web
WORKDIR /web
# 先に package*.json だけをコピーして npm ci する（ソースだけ変えたときは、この層が再利用されて速い）
COPY printer-dashboard/package.json printer-dashboard/package-lock.json ./
RUN npm ci
COPY printer-dashboard/ ./
RUN npx ng build

# ② API（Spring Boot）をビルドする。画面のファイルを static/ に入れると、Spring Boot が配信する
FROM eclipse-temurin:17-jdk AS api
WORKDIR /api
COPY api/ ./
COPY --from=web /web/dist/printer-dashboard/browser/ src/main/resources/static/
# テストも実行し、1件でも失敗したらイメージを作らない
RUN chmod +x mvnw && ./mvnw -B package

# ③ 実行用。JDK ではなく JRE だけにして小さくする
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=api /api/target/*.jar app.jar
# 公開先が PORT 環境変数でポートを指定してくる（application.properties の server.port=${PORT:8080}）
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
