import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { App } from '../app';
import { authInterceptor } from './auth';

const SUMMARY = {
  totalPrinters: 8, printing: 3, idle: 2, attention: 2, offline: 1,
  printingJobs: 4, waitingJobs: 8, lowToner: 2, unresolvedErrors: 5, running: true,
};

describe('ログイン', () => {
  let fixture: ComponentFixture<App>;
  let http: HttpTestingController;
  let el: HTMLElement;

  beforeEach(async () => {
    localStorage.clear();
    await TestBed.configureTestingModule({
      imports: [App],
      providers: [provideRouter([]), provideHttpClient(withInterceptors([authInterceptor])), provideHttpClientTesting()],
    }).compileComponents();
    fixture = TestBed.createComponent(App);
    http = TestBed.inject(HttpTestingController);
    el = fixture.nativeElement as HTMLElement;
  });

  afterEach(() => localStorage.clear());

  const unauthorized = { status: 401, statusText: 'Unauthorized' };

  const noContent = { status: 204, statusText: 'No Content' };

  /** ログイン画面を出す。デモ用の案内は、指定がなければサーバーが「なし」（204）と返したことにする */
  async function showLogin(hint?: string) {
    http.expectOne('/api/auth/me').flush(null, unauthorized);
    await fixture.whenStable();
    const req = http.expectOne('/api/auth/demo-hint');
    if (hint === undefined) req.flush(null, noContent);
    else req.flush({ hint });
    await fixture.whenStable();
  }

  async function typeAndSubmit(password: string) {
    const input = el.querySelector<HTMLInputElement>('input[type=password]')!;
    input.value = password;
    input.dispatchEvent(new Event('input'));
    await fixture.whenStable();
    el.querySelector<HTMLButtonElement>('.login-submit')!.click();
    await fixture.whenStable();
  }

  it('起動時にサーバーへログイン状態を確認し、未ログインならログイン画面だけを出す（データは取得しない）', async () => {
    await showLogin();
    expect(el.querySelector('input[type=password]')).not.toBeNull();
    expect(el.querySelector('.nav')).toBeNull();
    http.expectNone('/api/summary');
    http.verify();
  });

  it('サーバーがデモ用のパスワードの案内を返したら、ログイン画面に表示する', async () => {
    await showLogin('demo-hint-for-test');
    expect(el.querySelector('.login-hint')?.textContent).toContain('デモ用のパスワード');
    expect(el.querySelector('.login-hint')?.textContent).toContain('demo-hint-for-test');
  });

  it('サーバーが案内を返さない（204）ときは、案内を出さない', async () => {
    await showLogin();
    expect(el.querySelector('.login-hint')).toBeNull();
  });

  it('案内を取得できなくても、ログイン画面はそのまま使える', async () => {
    http.expectOne('/api/auth/me').flush(null, unauthorized);
    await fixture.whenStable();
    http.expectOne('/api/auth/demo-hint').flush(null, { status: 500, statusText: 'Server Error' });
    await fixture.whenStable();
    expect(el.querySelector('.login-hint')).toBeNull();
    expect(el.querySelector('input[type=password]')).not.toBeNull();
    expect(el.querySelector('[role=alert]')).toBeNull();
  });

  it('パスワード欄が空のうちはログインボタンを押せない', async () => {
    await showLogin();
    expect(el.querySelector<HTMLButtonElement>('.login-submit')!.disabled).toBe(true);
  });

  it('パスワードをサーバーに送って確認し、成功したら画面を表示する', async () => {
    await showLogin();
    await typeAndSubmit('test-password');

    const req = http.expectOne((r) => r.method === 'POST' && r.url === '/api/auth/login');
    expect(req.request.body).toEqual({ password: 'test-password' });
    expect(el.querySelector('.nav')).toBeNull(); // サーバーの返事が来るまでは入れない
    req.flush(null, { status: 204, statusText: 'No Content' });
    await fixture.whenStable();

    http.expectOne('/api/summary').flush(SUMMARY);
    await fixture.whenStable();
    expect(el.querySelector('.nav')).not.toBeNull();
    expect(el.querySelector('input[type=password]')).toBeNull();
  });

  it('パスワードが違うとメッセージを出し、入力欄を空にする', async () => {
    await showLogin();
    await typeAndSubmit('999');
    http.expectOne('/api/auth/login').flush(null, unauthorized);
    await fixture.whenStable();

    expect(el.querySelector('[role=alert]')?.textContent).toContain('パスワードが違います');
    expect(el.querySelector<HTMLInputElement>('input[type=password]')!.value).toBe('');
    expect(el.querySelector('.nav')).toBeNull();
  });

  it('続けて間違えてロックされたら、待つ時間を出す', async () => {
    await showLogin();
    await typeAndSubmit('999');
    http.expectOne('/api/auth/login').flush(null, {
      status: 429, statusText: 'Too Many Requests', headers: { 'Retry-After': '300' },
    });
    await fixture.whenStable();
    expect(el.querySelector('[role=alert]')?.textContent).toContain('5分');
  });

  it('ログイン中にセッションが切れて API が 401 を返したら、ログイン画面に戻す', async () => {
    http.expectOne('/api/auth/me').flush({ authenticated: true });
    await fixture.whenStable();
    http.expectOne('/api/summary').flush(null, unauthorized);
    await fixture.whenStable();

    expect(el.querySelector('input[type=password]')).not.toBeNull();
    expect(el.textContent).toContain('もう一度ログインしてください');
  });

  it('ログアウトボタンでサーバーのセッションを終わらせ、ログイン画面に戻る', async () => {
    http.expectOne('/api/auth/me').flush({ authenticated: true });
    await fixture.whenStable();
    http.expectOne('/api/summary').flush(SUMMARY);
    await fixture.whenStable();

    el.querySelector<HTMLButtonElement>('.nav-logout')!.click();
    http.expectOne((r) => r.method === 'POST' && r.url === '/api/auth/logout')
      .flush(null, noContent);
    await fixture.whenStable();
    expect(el.querySelector('input[type=password]')).not.toBeNull();
    expect(el.querySelector('.nav')).toBeNull();
  });
});
