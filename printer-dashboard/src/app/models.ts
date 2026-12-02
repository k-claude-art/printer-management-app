/** プリンターの状態 */
export type PrinterStatus = 'printing' | 'idle' | 'error' | 'paper_out' | 'toner_out' | 'offline';

/** 印刷ジョブの状態 */
export type JobStatus = 'printing' | 'waiting' | 'done' | 'canceled';

/** エラー履歴の重要度 */
export type ErrorLevel = 'error' | 'warning' | 'info';

export type TonerColor = 'black' | 'cyan' | 'magenta' | 'yellow';

export interface Toner {
  black: number;
  cyan: number;
  magenta: number;
  yellow: number;
}

export interface Printer {
  id: string;
  name: string;
  model: string;
  location: string;
  ip: string;
  color: boolean;
  status: PrinterStatus;
  /** 残量（%） */
  toner: Toner;
  /** 給紙トレイの残り枚数 */
  paper: number;
  paperCapacity: number;
}

export interface PrintJob {
  id: string;
  printerId: string;
  document: string;
  owner: string;
  pages: number;
  printed: number;
  status: JobStatus;
  submittedAt: Date;
  finishedAt?: Date;
}

export interface ErrorLog {
  id: string;
  printerId: string;
  at: Date;
  level: ErrorLevel;
  code: string;
  message: string;
  resolved: boolean;
}

// ---- API のレスポンス（画面ごとに必要な分だけ） ----

/** GET /api/summary：サイドバー・ダッシュボード上部の集計 */
export interface Summary {
  totalPrinters: number;
  printing: number;
  idle: number;
  attention: number;
  offline: number;
  printingJobs: number;
  waitingJobs: number;
  lowToner: number;
  unresolvedErrors: number;
  running: boolean;
}

/** POST /api/printers：設定画面でプリンターを登録するときの入力 */
export interface NewPrinter {
  name: string;
  model: string;
  location: string;
  ip: string;
  color: boolean;
  paperCapacity: number;
}

/** GET /api/printers：ダッシュボードの1枚のカード */
export interface PrinterListItem {
  id: string;
  name: string;
  location: string;
  color: boolean;
  status: PrinterStatus;
  toner: Toner;
  paper: number;
  paperCapacity: number;
  currentJob: { id: string; document: string; pages: number; printed: number } | null;
  waitingJobs: number;
}

/** GET /api/printers/{id}：プリンター詳細 */
export interface PrinterDetail {
  printer: Printer;
  /** 印刷中 → 順番待ちの順 */
  queue: PrintJob[];
  /** 最近の完了・キャンセル（新しい順） */
  recent: PrintJob[];
  errors: ErrorLog[];
}

/** GET /api/jobs の1行 */
export type JobView = PrintJob & { printerName: string };

/** GET /api/errors の1行 */
export type ErrorView = ErrorLog & { printerName: string };

/** API の JSON では日付が ISO 形式の文字列で届く。これを Date に変換する前の形 */
export type JobDto<T extends PrintJob = PrintJob> =
  Omit<T, 'submittedAt' | 'finishedAt'> & { submittedAt: string; finishedAt: string | null };
export type ErrorDto<T extends ErrorLog = ErrorLog> = Omit<T, 'at'> & { at: string };

/** 空（0%）のトナー色。1色でもあれば印刷できない */
export function emptyToners(p: { color: boolean; toner: Toner }): TonerColor[] {
  const colors: TonerColor[] = p.color ? ['black', 'cyan', 'magenta', 'yellow'] : ['black'];
  return colors.filter((c) => p.toner[c] <= 0);
}

/** 残量少のトナー色 */
export function lowToners(p: { color: boolean; toner: Toner }): TonerColor[] {
  const colors: TonerColor[] = p.color ? ['black', 'cyan', 'magenta', 'yellow'] : ['black'];
  return colors.filter((c) => p.toner[c] < TONER_LOW);
}

/** トナー残量がこの値（%）未満なら「残量少」 */
export const TONER_LOW = 15;
