import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { App } from './app';

/** 起動時のログイン確認（GET /api/auth/me）に「ログイン済み」と答えて、画面本体を出す */
async function signedIn() {
  const fixture = TestBed.createComponent(App);
  TestBed.inject(HttpTestingController).expectOne('/api/auth/me').flush({ authenticated: true });
  await fixture.whenStable();
  return fixture;
}

describe('App', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [App],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
  });

  it('起動時は集計（/api/summary）だけを取得し、バッジに件数を出す', async () => {
    const fixture = await signedIn();
    const http = TestBed.inject(HttpTestingController);
    http.expectOne('/api/summary').flush({
      totalPrinters: 8, printing: 3, idle: 2, attention: 2, offline: 1,
      printingJobs: 4, waitingJobs: 8, lowToner: 2, unresolvedErrors: 5, running: true,
    });
    await fixture.whenStable();

    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('ダッシュボード');
    expect(el.querySelector('.count')?.textContent).toBe('8');
    expect(el.querySelector('.count.red')?.textContent).toBe('5');
    expect(el.textContent).toContain('シミュレーション中');
    http.verify(); // 一括取得（/api/snapshot など）はしていない
  });

  it('API に接続できないとメッセージを表示する', async () => {
    const fixture = await signedIn();
    TestBed.inject(HttpTestingController).expectOne('/api/summary').error(new ProgressEvent('error'));
    await fixture.whenStable();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('APIサーバーに接続できません');
  });
});
