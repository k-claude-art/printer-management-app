import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { App } from '../app';
import { SettingsStore } from './settings-store';

const SUMMARY = {
  totalPrinters: 8, printing: 3, idle: 2, attention: 2, offline: 1,
  printingJobs: 4, waitingJobs: 8, lowToner: 2, unresolvedErrors: 5, running: true,
};

/** 起動時のログイン確認（GET /api/auth/me）に「ログイン済み」と答えて、画面本体を出す */
async function signedIn() {
  const fixture = TestBed.createComponent(App);
  TestBed.inject(HttpTestingController).expectOne('/api/auth/me').flush({ authenticated: true });
  await fixture.whenStable();
  return fixture;
}

describe('システム設定', () => {
  beforeEach(async () => {
    localStorage.clear();
    await TestBed.configureTestingModule({
      imports: [App],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
  });

  afterEach(() => localStorage.clear());

  it('初期値は日本語・5秒ごとの更新', () => {
    const s = TestBed.inject(SettingsStore);
    expect(s.lang()).toBe('ja');
    expect(s.pollMs()).toBe(5000);
  });

  it('言語を English にすると、画面の文言が英語になり、設定が保存される', async () => {
    const fixture = await signedIn();
    TestBed.inject(HttpTestingController).expectOne('/api/summary').flush(SUMMARY);
    await fixture.whenStable();
    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('ダッシュボード');

    TestBed.inject(SettingsStore).lang.set('en');
    await fixture.whenStable();
    expect(el.textContent).toContain('Dashboard');
    expect(el.textContent).toContain('Settings');
    expect(el.textContent).not.toContain('ダッシュボード');
    expect(JSON.parse(localStorage.getItem('printer-dashboard.settings')!).lang).toBe('en');
    expect(document.documentElement.lang).toBe('en');
  });

  it('設定ボタンでポップアップが開き、プリンターの登録では一覧を取得する。登録は POST /api/printers', async () => {
    const fixture = await signedIn();
    const http = TestBed.inject(HttpTestingController);
    http.expectOne('/api/summary').flush(SUMMARY);
    await fixture.whenStable();
    const el = fixture.nativeElement as HTMLElement;

    // jsdom には showModal がないので、開いた状態にするだけの代わりを入れる
    const dialog = el.querySelector('dialog')!;
    dialog.showModal = function () { this.setAttribute('open', ''); };
    el.querySelector<HTMLButtonElement>('.nav-settings')!.click();
    await fixture.whenStable();
    expect(dialog.hasAttribute('open')).toBe(true);

    http.expectOne((r) => r.url === '/api/printers').flush([
      { id: 'p1', name: '総務部 複合機', location: '本社 3F', color: true, status: 'idle',
        toner: { black: 50, cyan: 50, magenta: 50, yellow: 50 }, paper: 100, paperCapacity: 500, currentJob: null, waitingJobs: 0 },
    ]);
    await fixture.whenStable();
    expect(dialog.textContent).toContain('登録済みのプリンター（1台）');

    const inputs = dialog.querySelectorAll<HTMLInputElement>('.st-form input:not([type=radio])');
    const type = (i: number, v: string) => { inputs[i].value = v; inputs[i].dispatchEvent(new Event('input')); };
    type(0, '人事部 複合機');
    type(3, '192.168.10.30');
    await fixture.whenStable();
    dialog.querySelector<HTMLButtonElement>('.st-form button[type=submit]')!.click();

    const req = http.expectOne((r) => r.method === 'POST' && r.url === '/api/printers');
    expect(req.request.body).toEqual({
      name: '人事部 複合機', model: '', location: '', ip: '192.168.10.30', color: true, paperCapacity: 500,
    });
  });

  it('IP アドレスの形が正しくないと登録ボタンを押せない', async () => {
    const fixture = await signedIn();
    TestBed.inject(HttpTestingController).expectOne('/api/summary').flush(SUMMARY);
    await fixture.whenStable();
    const el = fixture.nativeElement as HTMLElement;
    const dialog = el.querySelector('dialog')!;
    dialog.showModal = function () { this.setAttribute('open', ''); };
    el.querySelector<HTMLButtonElement>('.nav-settings')!.click();
    await fixture.whenStable();

    const inputs = dialog.querySelectorAll<HTMLInputElement>('.st-form input:not([type=radio])');
    inputs[0].value = '人事部 複合機'; inputs[0].dispatchEvent(new Event('input'));
    inputs[3].value = '192.168.10'; inputs[3].dispatchEvent(new Event('input'));
    await fixture.whenStable();
    expect(dialog.querySelector<HTMLButtonElement>('.st-form button[type=submit]')!.disabled).toBe(true);
    expect(dialog.textContent).toContain('192.168.10.30 のような形');
  });

  it('編集ボタンで詳細 API から今の値をフォームに入れ、PUT /api/printers/{id} で更新する', async () => {
    const fixture = await signedIn();
    const http = TestBed.inject(HttpTestingController);
    http.expectOne('/api/summary').flush(SUMMARY);
    await fixture.whenStable();
    const el = fixture.nativeElement as HTMLElement;
    const dialog = el.querySelector('dialog')!;
    dialog.showModal = function () { this.setAttribute('open', ''); };
    el.querySelector<HTMLButtonElement>('.nav-settings')!.click();
    await fixture.whenStable();
    http.expectOne((r) => r.url === '/api/printers').flush([
      { id: 'p3', name: '経理部 モノクロ', location: '本社 3F', color: false, status: 'idle',
        toner: { black: 46, cyan: 0, magenta: 0, yellow: 0 }, paper: 380, paperCapacity: 500, currentJob: null, waitingJobs: 0 },
    ]);
    await fixture.whenStable();

    const editBtn = [...dialog.querySelectorAll<HTMLButtonElement>('.st-list button')].find((b) => b.textContent?.includes('編集'))!;
    editBtn.click();
    http.expectOne('/api/printers/p3').flush({
      printer: { id: 'p3', name: '経理部 モノクロ', model: 'LX-3100M', location: '本社 3F 経理部', ip: '192.168.10.23',
        color: false, status: 'idle', toner: { black: 46, cyan: 0, magenta: 0, yellow: 0 }, paper: 380, paperCapacity: 500 },
      queue: [], recent: [], errors: [],
    });
    await fixture.whenStable();

    const inputs = dialog.querySelectorAll<HTMLInputElement>('.st-form input:not([type=radio])');
    expect(inputs[0].value).toBe('経理部 モノクロ');
    expect(inputs[3].value).toBe('192.168.10.23');
    expect(dialog.textContent).toContain('「経理部 モノクロ」を編集');

    inputs[0].value = '経理部 プリンター';
    inputs[0].dispatchEvent(new Event('input'));
    await fixture.whenStable();
    dialog.querySelector<HTMLButtonElement>('.st-form button[type=submit]')!.click();

    const req = http.expectOne((r) => r.method === 'PUT' && r.url === '/api/printers/p3');
    expect(req.request.body).toEqual({
      name: '経理部 プリンター', model: 'LX-3100M', location: '本社 3F 経理部', ip: '192.168.10.23', color: false, paperCapacity: 500,
    });
    req.flush({ id: 'p3', name: '経理部 プリンター' });
    await fixture.whenStable();
    expect(dialog.textContent).toContain('「経理部 プリンター」を更新しました');
    expect(dialog.textContent).toContain('プリンターを追加'); // 更新後は新規登録のフォームに戻る
  });
});
