import { HttpErrorResponse } from '@angular/common/http';
import { inject, signal } from '@angular/core';
import { takeUntilDestroyed, toObservable } from '@angular/core/rxjs-interop';
import { EMPTY, Observable, Subject, catchError, merge, of, switchMap, timer } from 'rxjs';
import { SettingsStore } from '../settings/settings-store';

/** API エラーの種類。表示する文言は画面側で言語に合わせて選ぶ（i18n.ts の errors） */
export type LoadError = 'notFound' | 'badRequest' | 'conflict' | 'connection';

export interface PollOptions {
  /**
   * これが値を出したら、すぐに取り直す（絞り込み条件やルートの ID の変化など）。
   * 指定したときは、最初の取得もこの最初の値を待ってから行う。
   */
  trigger?: Observable<unknown>;
  /** 指定しなければ、設定画面の「画面の更新間隔」に従う（変えたらすぐ反映される） */
  intervalMs?: number;
}

/**
 * API を定期的に呼んで、結果を signal で持つ。
 * - 前のリクエストが終わる前に次が始まったら、前のものは取り消す（switchMap）。
 * - 画面（コンポーネント）が破棄されたら自動で止まる（takeUntilDestroyed）。
 * コンポーネントのフィールド初期化かコンストラクターで呼ぶこと。
 */
export function pollResource<T>(load: () => Observable<T>, options: PollOptions = {}) {
  const value = signal<T | undefined>(undefined);
  const error = signal<LoadError | null>(null);
  const notFound = signal(false);
  const reload$ = new Subject<void>();

  const interval$ = options.intervalMs !== undefined
    ? of(options.intervalMs)
    : toObservable(inject(SettingsStore).pollMs);
  const ticks$ = interval$.pipe(switchMap((ms) => timer(ms, ms)));

  const first$ = options.trigger ?? of(null);
  merge(first$, ticks$, reload$)
    .pipe(
      switchMap(() =>
        load().pipe(
          catchError((err: unknown) => {
            notFound.set(err instanceof HttpErrorResponse && err.status === 404);
            error.set(errorKind(err));
            return EMPTY;
          }),
        ),
      ),
      takeUntilDestroyed(),
    )
    .subscribe((v) => {
      value.set(v);
      error.set(null);
      notFound.set(false);
    });

  return {
    value: value.asReadonly(),
    error: error.asReadonly(),
    notFound: notFound.asReadonly(),
    /** 操作の後などに、すぐ取り直す */
    reload: () => reload$.next(),
  };
}

export function errorKind(err: unknown): LoadError {
  if (err instanceof HttpErrorResponse) {
    if (err.status === 404) return 'notFound';
    if (err.status === 400) return 'badRequest';
    if (err.status === 409) return 'conflict';
  }
  return 'connection';
}
