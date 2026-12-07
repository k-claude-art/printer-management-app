import { HttpClient, HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { Observable, catchError, finalize, map, of, tap, throwError } from 'rxjs';

/** checking：サーバーに確認中 / in：ログイン済み / out：未ログイン */
export type AuthState = 'checking' | 'in' | 'out';

/** ログインに失敗した理由。表示する文言は i18n.ts の auth から選ぶ */
export type LoginError =
  | { kind: 'wrong' }
  | { kind: 'locked'; minutes: number }
  | { kind: 'connection' };

/**
 * ログインの状態。
 * パスワードの確認はサーバーだけが行う（画面にはパスワードもハッシュも持たない）。
 * ログインの状態はサーバーのセッション（HttpOnly の Cookie）にあり、画面は「ログイン済みかどうか」だけを持つ。
 */
@Injectable({ providedIn: 'root' })
export class Auth {
  private readonly http = inject(HttpClient);

  private readonly _state = signal<AuthState>('checking');
  /** ログイン画面に出す理由（セッションが切れて戻されたとき） */
  private readonly _expired = signal(false);

  /** 公開デモ用のパスワードの案内。サーバーの設定から受け取る（画面にはパスワードを書かない） */
  private readonly _demoHint = signal<string | null>(null);

  readonly state = this._state.asReadonly();
  readonly expired = this._expired.asReadonly();
  readonly demoHint = this._demoHint.asReadonly();

  /** デモ用の案内をサーバーに聞く。案内がない（204）・取得できないときは何も出さない */
  loadDemoHint(): void {
    this.http
      .get<{ hint?: string } | null>('/api/auth/demo-hint')
      .pipe(catchError(() => of(null)))
      .subscribe((res) => this._demoHint.set(res?.hint || null));
  }

  /** 起動時に、サーバーのセッションでログイン済みかを確認する */
  check(): void {
    this.http
      .get('/api/auth/me')
      .pipe(map(() => 'in' as const), catchError(() => of('out' as const)))
      .subscribe((s) => this._state.set(s));
  }

  /** パスワードをサーバーに送って確認する。成功したときだけログイン済みにする */
  login(password: string): Observable<void> {
    return this.http.post<void>('/api/auth/login', { password }).pipe(
      tap(() => {
        this._expired.set(false);
        this._state.set('in');
      }),
    );
  }

  /** サーバーのセッションを終わらせる。通信に失敗しても画面はログアウトした状態にする */
  logout(): void {
    this.http
      .post<void>('/api/auth/logout', null)
      .pipe(
        catchError(() => of(undefined)),
        finalize(() => {
          this._expired.set(false);
          this._state.set('out');
        }),
      )
      .subscribe();
  }

  /** API が 401 を返した（セッションが切れた）ときに呼ぶ */
  sessionExpired(): void {
    if (this._state() === 'in') {
      this._expired.set(true);
      this._state.set('out');
    }
  }
}

export function loginError(err: unknown): LoginError {
  if (err instanceof HttpErrorResponse) {
    if (err.status === 401) return { kind: 'wrong' };
    if (err.status === 429) {
      const seconds = Number(err.headers.get('Retry-After')) || 300;
      return { kind: 'locked', minutes: Math.max(1, Math.ceil(seconds / 60)) };
    }
  }
  return { kind: 'connection' };
}

/** ログイン以外の API が 401 を返したら、セッション切れとしてログイン画面に戻す */
export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const auth = inject(Auth);
  return next(req).pipe(
    catchError((err: unknown) => {
      if (err instanceof HttpErrorResponse && err.status === 401 && !req.url.startsWith('/api/auth/')) {
        auth.sessionExpired();
      }
      return throwError(() => err);
    }),
  );
};
