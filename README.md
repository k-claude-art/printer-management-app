# プリンター管理ダッシュボード

架空の会社「ミナト商事株式会社（架空）」のプリンターを管理する、ポートフォリオ用の Web アプリです。
表示しているデータはすべて架空のもので、実在の会社・製品・システムとは関係ありません。

**▶ 公開中のアプリ：https://printer-management-app.onrender.com/**（ログインのパスワードは `123`。デモ用で、ログイン画面にも表示しています）

[![テスト](https://github.com/k-claude-art/printer-management-app/actions/workflows/test.yml/badge.svg)](https://github.com/k-claude-art/printer-management-app/actions/workflows/test.yml)

> 無料のサーバー（Render の Free プラン）で動かしているため、しばらく使われていないと停止します。最初の表示に30秒〜1分ほどかかることがあります。
> データは見ている人全員で共通です。30分ごと（毎時0分・30分）に初期状態へ戻ります。

- フロントエンド：Angular 22 / TypeScript（`printer-dashboard/`）
- バックエンド：Spring Boot 4 / Java 17（`api/`）
- 自動テスト：JUnit（バックエンド76件）、Vitest（フロントエンド27件）。GitHub Actions で push のたびに実行
- 開発：Claude Code（開発ルールは `printer-dashboard/CLAUDE.md`）
- 作者：KOJ（自己紹介ページ：https://k-claude-art.github.io/ ）

## なぜ Angular を選んだか

- **AI が書いたコードを、自分が責任を持ってレビューできるから。** 業務で約5年使ってきた Angular なら、コードの良し悪しを判断できる。AI と開発するほど、レビューする人が得意な技術を選ぶことが品質に直結すると考えた。
- **書き方の型がはっきりしているから。** 画面（コンポーネント）・処理（サービス）・依存性の注入など、Angular は作り方の決まりが多い。AI が書くコードの形がそろいやすく、レビューもしやすい。
- **業務の管理画面に向いているから。** TypeScript の厳しい型チェック、フォーム、HTTP 通信、ルーティングが最初からそろっている。今回のような業務用のダッシュボードに合う。

## AI 駆動開発での工夫（自動化と品質の両立）

AI に任せる部分と、人が決めて確かめる部分を分けている。

- **決めるのは人：** 何を作るか・仕様・設計の方針は自分で決めて、言葉にして AI に渡す。開発のルール（書き方・禁止事項・テストの書き方・セキュリティの決まり）は `printer-dashboard/CLAUDE.md` にまとめ、毎回同じ基準で作らせる。
- **品質は「先にテスト」で守る：** 機能追加や不具合の修正では、先にテストを書いて失敗することを確かめてから、AI に実装させる（テスト駆動）。AI が書いたコードが正しいかを、人の目だけでなくテストで判定できる。
- **間違いを仕組みで止める：** push のたびに GitHub Actions がバックエンドとフロントエンドのテスト・ビルドを自動で実行する。画面の文言の訳し忘れはビルドエラーになる。公開用の Docker イメージも、テストが1件でも失敗したら作られない。
- **最後は自分で触る：** 実際のブラウザ（PC・スマホの大きさ）で操作し、使いにくさや見た目は自分で判断して直す。

## できること

- ログイン：パスワードはサーバー側（Spring Security）で確認。詳しくは下の「セキュリティ」
- プリンターの状態一覧（印刷中・待機中・エラー・用紙切れ・トナー切れ・オフライン）、検索・絞り込み
- 印刷ジョブの順番待ち（並べ替え・キャンセル）、トナー・用紙の残量、エラー履歴
- システム設定（ポップアップ）：プリンターの登録・編集・削除、日本語／英語の切り替え、画面の更新間隔
- スマホ対応
- 印刷の進行・紙詰まり・消耗品の減少は、サーバー側のシミュレーションで再現

## 構成

```
printer-dashboard/   Angular（画面）
api/                 Spring Boot（REST API とシミュレーション）
Dockerfile           公開用：画面と API を1つのアプリにまとめる
```

- 開発中は、画面（localhost:4200）と API（localhost:8080）を別々に起動します。画面の `/api` は API に転送されます。
- 公開時は、Angular のビルド結果を Spring Boot に入れて、1つのサーバーから画面と API の両方を返します。
- 公開デモのデータは全員で共有するため、30分ごとに初期データへ戻します（`printer.demo.reset-cron`）。

## セキュリティ（ログイン）

- パスワードの確認はサーバーだけで行う。画面（JavaScript）にはパスワードもハッシュも持たせない。
- サーバーにはパスワードそのものではなく、BCrypt のハッシュだけを置く（`printer.auth.password-hash`）。
- ログインの状態はサーバーのセッションで持つ。Cookie は `HttpOnly`（JavaScript から読めない）・`SameSite=Strict`、HTTPS では `Secure`。
- ログインに成功したら、セッション ID と CSRF トークンを作り直す（セッション固定攻撃の対策）。
- CSRF 対策：サーバーが渡す `XSRF-TOKEN` Cookie の値を、Angular が `X-XSRF-TOKEN` ヘッダーに入れて送る。トークンのない POST などは 403。
- 総当たり対策：同じ接続元から続けて5回間違えると、5分間ログインできない（429）。
- 公開デモでは、ログイン画面にパスワードの案内を出す。案内はサーバーの設定（`printer.auth.demo-hint`、環境変数 `PRINTER_AUTH_DEMO_HINT`）から `GET /api/auth/demo-hint` で渡し、画面（JavaScript）にはパスワードを書かない。設定を空にすれば案内は出ない。
- `/api/**` はログインしないと 401。セッションが切れたら画面はログイン画面に戻る。操作がないまま30分たつとログアウト。
- `Content-Security-Policy`（自分のサイトのスクリプトだけ実行）、`X-Frame-Options: DENY` などのヘッダーを付ける。

パスワードを変えるときは、新しいパスワードの BCrypt ハッシュを環境変数 `PRINTER_AUTH_PASSWORD_HASH` に設定する（Render では Environment から）。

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
