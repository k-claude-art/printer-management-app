# プリンター管理ダッシュボード

架空の会社「ミナト商事株式会社（架空）」のプリンターを管理する、ポートフォリオ用の Web アプリです。
表示しているデータはすべて架空のもので、実在の会社・製品・システムとは関係ありません。

**▶ 公開中のアプリ：https://printer-management-app.onrender.com/**

> 無料のサーバー（Render の Free プラン）で動かしているため、しばらく使われていないと停止します。最初の表示に30秒〜1分ほどかかることがあります。
> データは見ている人全員で共通です。30分ごと（毎時0分・30分）に初期状態へ戻ります。

- フロントエンド：Angular 22 / TypeScript（`printer-dashboard/`）
- バックエンド：Spring Boot 4 / Java 17（`api/`）
- 自動テスト：JUnit（バックエンド）、Vitest（フロントエンド）
- 開発：Claude Code（開発ルールは `printer-dashboard/CLAUDE.md`）

## できること

- プリンターの状態一覧（印刷中・待機中・エラー・用紙切れ・トナー切れ・オフライン）、検索・絞り込み
- 印刷ジョブの順番待ち（並べ替え・キャンセル）、トナー・用紙の残量、エラー履歴
- システム設定（ポップアップ）：プリンターの登録・編集・削除、日本語／英語の切り替え、画面の更新間隔
- スマホ対応
- 印刷の進行・紙詰まり・消耗品の減少は、サーバー側のシミュレーションで再現

## 構成

```
index.html           自己紹介ページ（作者 KOJ のスキル・経歴。HTML と CSS だけの1ページ）
printer-dashboard/   Angular（画面）
api/                 Spring Boot（REST API とシミュレーション）
Dockerfile           公開用：画面と API を1つのアプリにまとめる
```

- 開発中は、画面（localhost:4200）と API（localhost:8080）を別々に起動します。画面の `/api` は API に転送されます。
- 公開時は、Angular のビルド結果を Spring Boot に入れて、1つのサーバーから画面と API の両方を返します。
- 公開デモのデータは全員で共有するため、30分ごとに初期データへ戻します（`printer.demo.reset-cron`）。

## 開発環境で動かす

必要なもの：Node.js 24 以上、Java 17 以上

```bash
# API（api フォルダで）
./mvnw spring-boot:run        # Windows は .\mvnw.cmd spring-boot:run

# 画面（printer-dashboard フォルダで。別のターミナルで）
npm install
npm start                     # http://localhost:4200
```

テスト：

```bash
cd api && ./mvnw test
cd printer-dashboard && npx ng test --watch=false
```

## 公開する（Render の例）

`Dockerfile` を使うと、Docker に対応したどのサービスでも公開できます。ここでは Render を例にします。

1. このフォルダを GitHub のリポジトリにする（push する）。
2. [Render](https://render.com/) にサインインし、**New → Web Service** を選ぶ。
3. GitHub のリポジトリを選ぶ。
4. 設定：
   - **Language / Runtime**：Docker
   - **Root Directory**：空のまま（`Dockerfile` がある場所）
   - **Instance Type**：Free
5. **Create Web Service** を押す。ビルド（テストを含む）が終わると、`https://〜.onrender.com` で開けます。

補足：

- ポートは公開先が環境変数 `PORT` で指定し、アプリはそれに従います（なければ 8080）。
- 無料枠は、しばらくアクセスがないと停止し、次のアクセスで起動するまで数十秒かかります。
- Free プランでも、作成時にクレジットカードの登録（確認のための一時的な仮押さえ）を求められることがあります。Instance Type を Free のままにしておけば料金はかかりません。
- GitHub の `main` ブランチに push すると、Render が自動で再ビルド・再公開します。
- 自動リセットの間隔は、環境変数 `PRINTER_DEMO_RESET_CRON` で変えられます（例：`0 0 * * * *` で1時間ごと、`-` で無効）。

### 手元で Docker を使って確認する場合

```bash
docker build -t printer-dashboard .
docker run -p 8080:8080 printer-dashboard   # http://localhost:8080
```
