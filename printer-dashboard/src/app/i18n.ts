import { Injectable, computed, effect, inject, signal } from '@angular/core';
import { Title } from '@angular/platform-browser';
import { RouterStateSnapshot, TitleStrategy } from '@angular/router';
import { LoadError } from './api/poll';
import { ErrorLevel, JobStatus, PrinterStatus, TonerColor } from './models';
import { Lang, SettingsStore } from './settings/settings-store';

/**
 * 画面の文言（日本語・英語）。
 * 型は日本語版から作るので、英語版で訳し忘れるとビルドエラーになる。
 * ※ サーバーから届くデータ（プリンター名・ドキュメント名・エラーの内容）は翻訳しない。
 */
const ja = {
  appName: 'プリンター管理',
  company: 'ミナト商事株式会社（架空）',
  nav: { menu: 'メインメニュー', dashboard: 'ダッシュボード', jobs: '印刷ジョブ', errors: 'エラー履歴', settings: '設定', logout: 'ログアウト' },
  titles: { dashboard: 'ダッシュボード', printer: 'プリンター詳細', jobs: '印刷ジョブ', errors: 'エラー履歴' } as Record<string, string>,
  sim: { disconnected: 'API未接続', running: 'シミュレーション中', paused: '一時停止中', stop: '停止', resume: '再開' },
  reconnect: '再接続',
  note: '※ 表示しているデータはすべて架空のものです。データは Spring Boot の API から画面ごとに取得しています。',
  loading: '読み込み中…',
  all: 'すべて',
  progress: '印刷の進み具合',
  resolve: '対応済みにする',
  resolved: '対応済み',
  cancel: 'キャンセル',
  loadError: {
    notFound: 'データが見つかりません。',
    badRequest: '入力内容が正しくありません。',
    conflict: '今の状態ではその操作はできません。',
    connection: 'APIサーバーに接続できません。バックエンドが起動しているか確認してください。',
  } satisfies Record<LoadError, string>,
  status: {
    printing: '印刷中', idle: '待機中', error: 'エラー', paper_out: '用紙切れ', toner_out: 'トナー切れ', offline: 'オフライン',
  } satisfies Record<PrinterStatus, string>,
  jobStatus: { printing: '印刷中', waiting: '順番待ち', done: '完了', canceled: 'キャンセル' } satisfies Record<JobStatus, string>,
  level: { error: 'エラー', warning: '警告', info: '情報' } satisfies Record<ErrorLevel, string>,
  toner: { black: 'ブラック', cyan: 'シアン', magenta: 'マゼンタ', yellow: 'イエロー' } satisfies Record<TonerColor, string>,

  auth: {
    title: 'ログイン',
    lead: 'パスワードを入力してください。確認はサーバーで行います。',
    password: 'パスワード',
    submit: 'ログイン',
    submitting: '確認中…',
    wrong: 'パスワードが違います。',
    locked: (min: number) => `続けて間違えたため、一時的にログインできません。約${min}分後にもう一度お試しください。`,
    connection: 'サーバーに接続できません。しばらくしてからもう一度お試しください。',
    expired: 'ログインの有効期限が切れました。もう一度ログインしてください。',
    demoHint: 'デモ用のパスワード：123',
  },

  dashboard: {
    sub: (n: number | string) => `全${n}台のプリンターの状態`,
    attention: '要対応',
    waitingJobs: '順番待ちジョブ',
    lowToner: 'トナー残量少',
    search: '名前・場所で検索',
    searchLabel: 'プリンターを検索',
    filterLabel: '状態で絞り込み',
    noJob: '印刷中のジョブはありません',
    paper: (a: number, b: number) => `用紙 ${a}/${b}枚`,
    waiting: (n: number) => `待ち ${n}件`,
    empty: '条件に合うプリンターはありません',
  },
  detail: {
    back: '← ダッシュボードへ戻る',
    notFound: 'プリンターが見つかりません',
    alert: {
      error: '⚠ エラーが発生しています。プリンターを確認してください。',
      paper_out: '📄 用紙がありません。補充してください。',
      offline: '🔌 プリンターと通信できません。',
    } as Record<string, string>,
    fix: { error: 'エラーを解除', paper_out: '用紙を補充', offline: '再接続' } as Record<string, string>,
    tonerOut: (colors: string) => `🖨 ${colors}のトナーがなくなりました。交換すると印刷を再開します。`,
    colorSep: '・',
    replace: (color: string) => `${color}を交換`,
    supplies: '消耗品',
    tray: '給紙トレイ',
    sheets: (a: number, b: number) => `${a} / ${b}枚`,
    paperLevel: '用紙残量',
    refill: '用紙を補充',
    queue: '印刷キュー',
    addTest: '＋ テスト印刷を追加',
    pages: (n: number) => `${n}ページ`,
    received: '受付',
    up: '順番を上げる',
    down: '順番を下げる',
    queueEmpty: 'キューは空です',
    recent: '最近の完了・キャンセル',
    errorLog: 'このプリンターのエラー履歴',
    noHistory: '履歴はありません',
  },
  jobs: {
    sub: (p: number | string, w: number | string) => `全プリンターのジョブ（印刷中 ${p}件 ／ 順番待ち ${w}件）`,
    filterLabel: 'ジョブの状態で絞り込み',
    active: '進行中',
    cols: { document: 'ドキュメント', printer: 'プリンター', owner: '依頼者', progress: '進み具合', status: '状態', received: '受付' },
    empty: 'ジョブはありません',
  },
  errorsPage: {
    sub: (n: number | string) => `未対応 ${n}件`,
    filterLabel: '重要度で絞り込み',
    onlyOpen: '未対応のみ',
    empty: '該当する履歴はありません',
  },
  settings: {
    title: 'システム設定',
    close: '閉じる',
    sections: {
      printers: { icon: '🖨', label: 'プリンターの登録', desc: 'プリンターの追加・編集・削除' },
      language: { icon: '🌐', label: '言語', desc: '画面の表示言語' },
      refresh: { icon: '⏱', label: '画面の更新間隔', desc: '最新の状態を取り直す間隔' },
    },
    printers: {
      registered: (n: number) => `登録済みのプリンター（${n}台）`,
      remove: '削除',
      edit: '編集',
      editTitle: (name: string) => `「${name}」を編集`,
      update: '更新する',
      cancelEdit: 'キャンセル',
      updated: (name: string) => `「${name}」を更新しました`,
      toColorNote: 'カラーにすると、シアン・マゼンタ・イエローのトナーは新品（100%）として扱います。',
      toMonoNote: 'モノクロにすると、シアン・マゼンタ・イエローのトナーは使わなくなります（0%）。',
      confirm: '削除しますか？',
      yes: '削除する',
      no: 'やめる',
      add: 'プリンターを追加',
      name: '名前',
      namePh: '例：人事部 複合機',
      model: '機種',
      modelPh: '例：LX-5200C',
      location: '設置場所',
      locationPh: '例：本社 2F 人事部',
      ip: 'IP アドレス',
      type: '種類',
      color: 'カラー',
      mono: 'モノクロ',
      capacity: '給紙トレイ（枚）',
      submit: '登録する',
      added: (name: string) => `「${name}」を登録しました`,
      removed: (name: string) => `「${name}」を削除しました`,
      ipInvalid: 'IP アドレスは 192.168.10.30 のような形で入力してください',
      duplicate: '同じ IP アドレスのプリンターがすでに登録されています',
      printing: '印刷中のプリンターは削除できません。印刷が終わってから削除してください',
      note: '※ 登録内容はサーバーのメモリ上にだけ保存されます。API の再起動時と、30分ごと（0分・30分）に初期データに戻ります。',
    },
    language: { note: 'サーバーから届くデータ（プリンター名・ドキュメント名・エラー内容）は翻訳されません。' },
    refresh: {
      seconds: (s: number) => `${s}秒ごと`,
      note: '短いほど最新の状態がすぐ見えますが、サーバーへのリクエストが増えます。ボタン操作の直後は、この設定に関係なくすぐ取り直します。',
      recommended: 'おすすめ',
    },
  },
};

export type Messages = typeof ja;

const en: Messages = {
  appName: 'Printer Manager',
  company: 'Minato Trading Co., Ltd. (fictional)',
  nav: { menu: 'Main menu', dashboard: 'Dashboard', jobs: 'Print jobs', errors: 'Error log', settings: 'Settings', logout: 'Log out' },
  titles: { dashboard: 'Dashboard', printer: 'Printer details', jobs: 'Print jobs', errors: 'Error log' },
  sim: { disconnected: 'API offline', running: 'Simulating', paused: 'Paused', stop: 'Stop', resume: 'Resume' },
  reconnect: 'Reconnect',
  note: '* All data shown here is fictional. Each screen fetches its own data from the Spring Boot API.',
  loading: 'Loading…',
  all: 'All',
  progress: 'Print progress',
  resolve: 'Mark resolved',
  resolved: 'Resolved',
  cancel: 'Cancel',
  loadError: {
    notFound: 'Data not found.',
    badRequest: 'The input is not valid.',
    conflict: 'This action is not possible right now.',
    connection: 'Cannot connect to the API server. Check that the backend is running.',
  },
  status: {
    printing: 'Printing', idle: 'Idle', error: 'Error', paper_out: 'Out of paper', toner_out: 'Out of toner', offline: 'Offline',
  },
  jobStatus: { printing: 'Printing', waiting: 'Waiting', done: 'Done', canceled: 'Canceled' },
  level: { error: 'Error', warning: 'Warning', info: 'Info' },
  toner: { black: 'Black', cyan: 'Cyan', magenta: 'Magenta', yellow: 'Yellow' },

  auth: {
    title: 'Log in',
    lead: 'Enter the password. It is checked on the server.',
    password: 'Password',
    submit: 'Log in',
    submitting: 'Checking…',
    wrong: 'Incorrect password.',
    locked: (min: number) => `Too many failed attempts. Please try again in about ${min} min.`,
    connection: 'Cannot reach the server. Please try again shortly.',
    expired: 'Your session has expired. Please log in again.',
    demoHint: 'Demo password: 123',
  },

  dashboard: {
    sub: (n) => `Status of all ${n} printers`,
    attention: 'Attention',
    waitingJobs: 'Waiting jobs',
    lowToner: 'Low toner',
    search: 'Search name or location',
    searchLabel: 'Search printers',
    filterLabel: 'Filter by status',
    noJob: 'No job printing',
    paper: (a, b) => `Paper ${a}/${b}`,
    waiting: (n) => `${n} waiting`,
    empty: 'No printers match',
  },
  detail: {
    back: '← Back to dashboard',
    notFound: 'Printer not found',
    alert: {
      error: '⚠ An error occurred. Please check the printer.',
      paper_out: '📄 Out of paper. Please refill.',
      offline: '🔌 Cannot communicate with the printer.',
    },
    fix: { error: 'Clear errors', paper_out: 'Refill paper', offline: 'Reconnect' },
    tonerOut: (colors) => `🖨 ${colors} toner is empty. Printing resumes after replacement.`,
    colorSep: ', ',
    replace: (color) => `Replace ${color}`,
    supplies: 'Supplies',
    tray: 'Paper tray',
    sheets: (a, b) => `${a} / ${b} sheets`,
    paperLevel: 'Paper level',
    refill: 'Refill paper',
    queue: 'Print queue',
    addTest: '+ Add test print',
    pages: (n) => `${n} pages`,
    received: 'received',
    up: 'Move up',
    down: 'Move down',
    queueEmpty: 'The queue is empty',
    recent: 'Recently finished / canceled',
    errorLog: 'Error log for this printer',
    noHistory: 'No history',
  },
  jobs: {
    sub: (p, w) => `Jobs on all printers (${p} printing / ${w} waiting)`,
    filterLabel: 'Filter by job status',
    active: 'Active',
    cols: { document: 'Document', printer: 'Printer', owner: 'Owner', progress: 'Progress', status: 'Status', received: 'Received' },
    empty: 'No jobs',
  },
  errorsPage: {
    sub: (n) => `${n} unresolved`,
    filterLabel: 'Filter by level',
    onlyOpen: 'Unresolved only',
    empty: 'No matching entries',
  },
  settings: {
    title: 'System settings',
    close: 'Close',
    sections: {
      printers: { icon: '🖨', label: 'Printers', desc: 'Add, edit or remove printers' },
      language: { icon: '🌐', label: 'Language', desc: 'Display language' },
      refresh: { icon: '⏱', label: 'Refresh interval', desc: 'How often to fetch the latest status' },
    },
    printers: {
      registered: (n) => `Registered printers (${n})`,
      remove: 'Remove',
      edit: 'Edit',
      editTitle: (name) => `Edit "${name}"`,
      update: 'Save',
      cancelEdit: 'Cancel',
      updated: (name) => `Updated "${name}"`,
      toColorNote: 'Switching to color treats the cyan, magenta and yellow toner as new (100%).',
      toMonoNote: 'Switching to mono stops using cyan, magenta and yellow toner (0%).',
      confirm: 'Remove this printer?',
      yes: 'Remove',
      no: 'Keep',
      add: 'Add a printer',
      name: 'Name',
      namePh: 'e.g. HR multifunction',
      model: 'Model',
      modelPh: 'e.g. LX-5200C',
      location: 'Location',
      locationPh: 'e.g. HQ 2F HR',
      ip: 'IP address',
      type: 'Type',
      color: 'Color',
      mono: 'Mono',
      capacity: 'Paper tray (sheets)',
      submit: 'Add',
      added: (name) => `Added "${name}"`,
      removed: (name) => `Removed "${name}"`,
      ipInvalid: 'Enter an IP address like 192.168.10.30',
      duplicate: 'A printer with the same IP address already exists',
      printing: 'A printer that is printing cannot be removed. Try again after it finishes',
      note: '* Changes are kept only in server memory and reset when the API restarts and every 30 minutes (at :00 and :30).',
    },
    language: { note: 'Data from the server (printer names, document names, error messages) is not translated.' },
    refresh: {
      seconds: (s) => `Every ${s} s`,
      note: 'Shorter intervals show changes sooner but send more requests. After you press a button, the screen refreshes right away regardless of this setting.',
      recommended: 'Recommended',
    },
  },
};

const MESSAGES: Record<Lang, Messages> = { ja, en };

/** 今の言語の文言。テンプレートでは m().nav.jobs のように使う（言語を変えるとすぐ切り替わる） */
@Injectable({ providedIn: 'root' })
export class I18n {
  private readonly settings = inject(SettingsStore);
  readonly lang = this.settings.lang.asReadonly();
  readonly m = computed(() => MESSAGES[this.settings.lang()]);
}

/** ブラウザのタブのタイトルも言語に合わせる。ルートの title には titles のキーを書く */
@Injectable({ providedIn: 'root' })
export class I18nTitleStrategy extends TitleStrategy {
  private readonly i18n = inject(I18n);
  private readonly title = inject(Title);
  private readonly key = signal<string | undefined>(undefined);

  constructor() {
    super();
    effect(() => {
      const m = this.i18n.m();
      const key = this.key();
      this.title.setTitle(key && m.titles[key] ? `${m.titles[key]} | ${m.appName}` : m.appName);
    });
  }

  override updateTitle(snapshot: RouterStateSnapshot): void {
    this.key.set(this.buildTitle(snapshot));
  }
}
