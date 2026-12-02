import { Injectable, inject } from '@angular/core';
import { PrinterApi } from './printer-api';
import { pollResource } from './poll';

/**
 * 集計（GET /api/summary）を定期的に取得して持つ。
 * サイドバーのバッジ・シミュレーションの状態・ダッシュボード上部のカードで共有する。
 * API に接続できているかどうかの判定にも使う。
 * ログイン中の画面本体（Shell）の providers で作る（ログアウトすると破棄される）。
 */
@Injectable()
export class SummaryStore {
  private readonly api = inject(PrinterApi);
  private readonly res = pollResource(() => this.api.summary());

  readonly summary = this.res.value;
  readonly connectionError = this.res.error;
  readonly reload = this.res.reload;
}
