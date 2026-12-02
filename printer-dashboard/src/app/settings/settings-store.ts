import { Injectable, effect, signal } from '@angular/core';

export type Lang = 'ja' | 'en';

/** 画面の更新間隔として選べる値（ミリ秒） */
export const POLL_CHOICES = [3000, 5000, 10000, 30000] as const;
export const DEFAULT_POLL_MS = 5000;

const KEY = 'printer-dashboard.settings';

interface Saved {
  lang: Lang;
  pollMs: number;
}

/**
 * 利用者ごとの表示設定（言語・画面の更新間隔）。
 * サーバーには送らず、ブラウザの localStorage に保存する。
 */
@Injectable({ providedIn: 'root' })
export class SettingsStore {
  private readonly saved = load();

  readonly lang = signal<Lang>(this.saved.lang);
  readonly pollMs = signal<number>(this.saved.pollMs);

  constructor() {
    effect(() => {
      const value: Saved = { lang: this.lang(), pollMs: this.pollMs() };
      try {
        localStorage.setItem(KEY, JSON.stringify(value));
      } catch {
        // 保存できない環境（プライベートモードなど）では、その場限りの設定にする
      }
      document.documentElement.lang = value.lang;
    });
  }
}

/** 保存された設定を読む。壊れた値や古い値は既定値に戻す */
function load(): Saved {
  const fallback: Saved = { lang: 'ja', pollMs: DEFAULT_POLL_MS };
  try {
    const raw = JSON.parse(localStorage.getItem(KEY) ?? 'null') as Partial<Saved> | null;
    return {
      lang: raw?.lang === 'en' ? 'en' : 'ja',
      pollMs: (POLL_CHOICES as readonly number[]).includes(raw?.pollMs ?? -1) ? raw!.pollMs! : fallback.pollMs,
    };
  } catch {
    return fallback;
  }
}
