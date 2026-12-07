# プリンター管理ダッシュボード

架空の会社「ミナト商事株式会社（架空）」のプリンターを管理する、ポートフォリオ用のWebアプリ。
フロントエンドは Angular（このフォルダ）、バックエンドは Spring Boot（隣の `../api` フォルダ）。
本物のプリンターには接続せず、バックエンドのタイマーで印刷の進行・用紙/トナーの消費・紙詰まりを再現する。

## 最重要ルール：データはすべて架空

- 作者の現在・過去の勤務先、取引先、実在の製品名・システム名・社内用語を **絶対に使わない**。
- 業務で扱ったコード・設計書・画面を参考にしたり再現したりしない。一般的なプリンター管理として一から考える。
- 人名はありふれた名字のみ（佐藤、鈴木など）。IPアドレスはプライベート範囲（192.168.x.x）を使う。
- 新しいデータはバックエンドの `../api/src/main/java/com/example/printer/service/MockData.java` に追加する。

## コマンド

バックエンドを先に起動してから、フロントエンドを起動する。

```bash
# バックエンド（../api フォルダで）
.\mvnw.cmd spring-boot:run   # API サーバー（http://localhost:8080）
.\mvnw.cmd test              # 単体テスト（JUnit）

# フロントエンド（このフォルダで）
npm start                    # 開発サーバー（http://localhost:4200）。/api は proxy.conf.json で 8080 に転送
npx ng build                 # 本番ビルド。警告・エラーなしを保つ
npx ng test --watch=false    # 単体テスト（Vitest）を1回実行
```

変更したら、完了と言う前に **変更した側のビルドとテスト** を通すこと。API の形を変えたら **両方** のテストを通す。
画面に関わる変更はブラウザで PC 幅とスマホ幅（375px）の両方を確認する。

## 構成

```
../api/  （Spring Boot 4 / Java 17）
  model/                     Printer, PrintJob, ErrorLog などの record と enum
  service/PrinterSimulator     状態の保持と変更（シミュレーション・操作）。公開メソッドは synchronized
  service/PrinterQueryService  画面ごとのレスポンスを組み立てる（読み取り専用）
  service/SimulationScheduler  1.5秒ごとに tick を呼ぶ（@Scheduled）
  service/MockData             架空の初期データ
  view/Views                   API が返す JSON の形（画面ごとの record）
  web/PrinterController        REST API（/api/...）
  security/SecurityConfig      ログインとセキュリティの設定（Spring Security）。/api/** はログイン必須
  security/AuthController      POST /api/auth/login、GET /api/auth/me、GET /api/auth/demo-hint（ログアウトは SecurityConfig の logout）
  security/LoginAttemptService 総当たり対策（接続元ごとに5回失敗で5分ロック）

src/app/  （Angular 22）
  models.ts               型定義、API の JSON の形、表示用ラベル
  api/printer-api.ts      API 呼び出しだけ（状態は持たない）。日付の変換もここ
  api/poll.ts             pollResource()：API を定期的に呼んで signal で持つ共通部品
  api/summary-store.ts    集計（/api/summary）を全画面で共有。API 接続の判定にも使う。Shell の providers で作る
  auth/auth.ts            ログインの状態（Auth）と、401 でログイン画面に戻すインターセプター
  auth/login.ts           ログイン画面
  i18n.ts                 画面の文言（日本語・英語）。I18n.m() で今の言語の文言を取る。タブのタイトルもここ
  settings/               システム設定のポップアップ（プリンターの登録・編集・削除、言語、画面の更新間隔）と、設定の保存（localStorage）
  shared/ui.ts            小さな共通部品（バッジ、メーター、トナー表示）
  pages/                  画面（dashboard / printer-detail / jobs / errors）。各画面が自分のデータを取得する
  app.ts, app.html        起動時にログイン状態を確認し、ログイン画面か Shell を出す
  shell.ts, shell.html    ログイン後の画面本体：サイドバー（スマホでは下部タブ）、API 未接続の表示、ログアウト
src/styles.css            見た目はすべてここ
proxy.conf.json           開発サーバーの /api をバックエンドへ転送
```

### API（画面ごとに必要な分だけ返す）

| メソッド・URL | 使う画面 | 返すもの |
|---|---|---|
| `GET /api/summary` | 全画面（サイドバー、集計カード） | 台数・件数の集計と `running` |
| `GET /api/printers?status=&q=` | ダッシュボード | 一覧カード用の項目だけ（IP などの詳細は含めない）。絞り込み・検索はサーバー側 |
| `GET /api/printers/{id}` | プリンター詳細 | プリンター本体、キュー、最近の完了、そのプリンターのエラー |
| `GET /api/jobs?status=` | 印刷ジョブ | ジョブ＋プリンター名 |
| `GET /api/errors?level=&unresolved=` | エラー履歴 | エラー＋プリンター名（新しい順） |
| `POST /api/printers` / `PUT /api/printers/{id}` / `DELETE /api/printers/{id}` | システム設定 | 登録は 201、更新は 200 で、そのプリンターを返す。削除は 204。同じ IP・印刷中の削除は 409（`ConflictException`） |
| `POST /api/auth/login` / `POST /api/auth/logout` / `GET /api/auth/me` | ログイン | ログインは `{ password }` を受け取り、成功 204・失敗 401・ロック中 429（`Retry-After` 秒）。me はログイン中だけ 200 |
| `GET /api/auth/demo-hint` | デモ用の案内 | ログイン不要。設定 `printer.auth.demo-hint` があれば 200 `{ hint }`、空なら 204 |
| `POST /api/...` | 各画面のボタン | 204 No Content（テスト印刷の追加だけ 201 で作成したジョブ） |

- 全データを一括で返す API は作らない。新しい画面には、その画面専用の GET を追加する。
- 正しくないパラメーターは 400（`BadRequestException`）、存在しない ID は 404（`NotFoundException`）。
- JSON の状態値は小文字の文字列（`printing`, `paper_out` など）。Java の enum には `@JsonProperty` を付けて合わせる。
- 日付は ISO 形式の文字列で返り、フロントの `printer-api.ts`（`toJob` / `toError`）で `Date` に変換する。

### ルール

- 状態を変える処理（ビジネスロジック）はバックエンドの `PrinterSimulator` に書く。フロントは表示と API 呼び出しだけにする。
- レスポンスの組み立ては `PrinterQueryService` で行い、1回の `snapshot()` の中で計算する（1つのレスポンス内で食い違わないように）。
- フロントの画面は `pollResource()` でデータを取得する。絞り込み条件やルートの ID は `trigger` に渡し、変わったらすぐ取り直す。
- 取り直す間隔は設定画面の「画面の更新間隔」（既定 5 秒、`SettingsStore.pollMs`）。ボタン操作の直後は間隔に関係なく `reload()` ですぐ取り直す。
- ボタン操作は API を呼んだ後、その画面の `reload()` と `SummaryStore.reload()` を呼んで取り直す。
- 消耗品切れ：用紙0枚 → `paper_out`（E-201）、トナーが1色でも0% → `toner_out`（色ごとに E-301）。どちらも印刷を止め、補充・交換で自動的に再開する。「エラーを解除」では直らない。
- 公開デモ用に、`DemoResetScheduler` が30分ごとに `PrinterSimulator.reset()` で初期データへ戻す（`printer.demo.reset-cron`、`-` で無効）。
- `tick()` が時間を1単位進める処理。タイマーとは分けてあり、テストからは `tick()` を直接呼ぶ。

## ログイン・セキュリティ

- パスワードの確認は必ずサーバーで行う。フロントにパスワードやハッシュを書かない。設定にはハッシュだけを置く（`printer.auth.password-hash`、BCrypt）。
- 例外：公開デモ用のパスワードの案内だけは、設定 `printer.auth.demo-hint` に置き、`GET /api/auth/demo-hint`（ログイン不要）で画面に渡す。空なら 204 で案内を出さない。フロントに直接書かない。
- `/api/auth/login` 以外の `/api/**` はログイン必須。新しい API を足しても自動で守られる。
- POST / PUT / DELETE には CSRF トークンが必要。Angular の HttpClient が `XSRF-TOKEN` Cookie から自動で付ける（相対 URL `/api/...` で呼ぶこと。絶対 URL だと付かない）。
- ログイン前に `/api/...` のデータを呼ばない。データを取る部品は Shell の中（ログイン後）でだけ作る。
- `index.html` にインラインのスクリプトを入れない（CSP の `script-src 'self'` で止まる）。そのため本番ビルドの `inlineCritical` は切ってある。
- バックエンドのセキュリティのテストは `@SpringBootTest` + `MockMvc` で行う（`AuthSecurityTest`）。CSRF はブラウザと同じく Cookie の値をヘッダーで送る（`csrf()` は使わない。共有のフィルターを書き換えて、ほかのテストに影響するため）。

## 公開（1つのアプリにまとめる）

- 公開時は、ルートの `Dockerfile` で Angular をビルドし、`api/src/main/resources/static/` に入れて Spring Boot から画面も返す（このフォルダは Git に入れない）。
- 画面の URL を直接開いても表示されるよう、`SpaForwardController` が index.html に転送する。**`app.routes.ts` に画面を足したら、ここにも URL を足す。**
- ポートは環境変数 `PORT`（なければ 8080）。手順はルートの `README.md`。

## コーディング規約

- Angular 22 のスタンドアロンコンポーネント、`input()` / `computed()` / `signal()` を使う。`@Input` デコレーターや NgModule は使わない。
- テンプレートは組み込み制御構文（`@if` / `@for` / `@empty`）を使う。`*ngIf` / `*ngFor` は使わない。
- アプリは zoneless で動いている。画面に反映したい値は必ず signal にする。
- ルートパラメーター（`:id`）は `withComponentInputBinding()` で `input()` として受け取る。
- **スタイルは `src/styles.css` に書く**。コンポーネントごとの styles は使わない。
- **SCSS は使わない**。このフォルダはパスが長く、Windows で Sass が動かないため CSS にしている。
- **画面の文言はテンプレートに直接書かず、`i18n.ts` の日本語・英語の両方に足す**（英語を書き忘れるとビルドエラーになる）。サーバーから届くデータは翻訳しない。
- API のエラーは `LoadError`（notFound / badRequest / conflict / connection）で持ち、表示する文言は `m().loadError` から選ぶ。
- コメント・テスト名は日本語。

## テスト

- フロント：テストファイルは対象と同じ場所に `*.spec.ts` で置く。HTTP は `HttpTestingController` で偽の応答を返す（本物の API には接続しない）。
- バックエンド：乱数は `PrinterSimulator` のコンストラクターで受け取る `DoubleSupplier` を使う。テストでは固定値を渡して結果を決める（`PrinterSimulatorTest` を参照）。API の入口は `MockMvc` の standalone で確認する（`PrinterControllerTest`）。
- 不具合を直すときは、先にその不具合を再現するテストを書き、失敗することを確認してから直す。

## 色・デザイン

- 基調は明るい青（`--blue: #2563eb`）と水色のグラデーション。自己紹介ページと統一している。
- 状態の色：印刷中=青、待機中=緑、エラー=赤、用紙切れ・トナー切れ=オレンジ、オフライン=グレー。新しい状態を足すときもこのルールに合わせる。
