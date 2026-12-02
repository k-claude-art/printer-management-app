import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { PrinterApi } from './printer-api';

const printer = {
  id: 'p2', name: '営業部 複合機', model: 'LX-5200C', location: '本社 4F', ip: '192.168.10.22',
  color: true, status: 'printing', toner: { black: 18, cyan: 41, magenta: 12, yellow: 55 },
  paper: 160, paperCapacity: 500,
};

describe('PrinterApi', () => {
  let api: PrinterApi;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    api = TestBed.inject(PrinterApi);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('一覧は絞り込み条件をクエリパラメーターで送る（空の検索語は送らない）', () => {
    api.printers({ status: 'attention', q: '' }).subscribe();
    const r1 = http.expectOne((r) => r.url === '/api/printers');
    expect(r1.request.params.get('status')).toBe('attention');
    expect(r1.request.params.has('q')).toBe(false);
    r1.flush([]);

    api.printers({ status: 'all', q: '物流' }).subscribe();
    const r2 = http.expectOne((r) => r.url === '/api/printers');
    expect(r2.request.params.get('q')).toBe('物流');
    r2.flush([]);
  });

  it('詳細は GET /api/printers/{id}。日付を Date に変換する', () => {
    let result: any;
    api.printer('p2').subscribe((d) => (result = d));
    http.expectOne({ method: 'GET', url: '/api/printers/p2' }).flush({
      printer,
      queue: [{ id: 'j201', printerId: 'p2', document: '提案書.pdf', owner: '田中', pages: 40, printed: 31, status: 'printing', submittedAt: '2026-12-01T10:00:00Z', finishedAt: null }],
      recent: [{ id: 'j9', printerId: 'p2', document: '旧.pdf', owner: '田中', pages: 1, printed: 1, status: 'done', submittedAt: '2026-12-01T09:00:00Z', finishedAt: '2026-12-01T09:01:00Z' }],
      errors: [{ id: 'e4', printerId: 'p2', at: '2026-12-01T08:00:00Z', level: 'warning', code: 'W-301', message: 'トナー残量少', resolved: false }],
    });

    expect(result.printer.name).toBe('営業部 複合機');
    expect(result.queue[0].submittedAt).toBeInstanceOf(Date);
    expect(result.queue[0].finishedAt).toBeUndefined();
    expect(result.recent[0].finishedAt).toBeInstanceOf(Date);
    expect(result.errors[0].at.toISOString()).toBe('2026-12-01T08:00:00.000Z');
  });

  it('ジョブ・エラー一覧のパラメーター', () => {
    api.jobs('done').subscribe();
    const j = http.expectOne((r) => r.url === '/api/jobs');
    expect(j.request.params.get('status')).toBe('done');
    j.flush([]);

    api.errors('error', true).subscribe();
    const e = http.expectOne((r) => r.url === '/api/errors');
    expect(e.request.params.get('level')).toBe('error');
    expect(e.request.params.get('unresolved')).toBe('true');
    e.flush([]);
  });

  it('操作は正しい URL に POST する', () => {
    const calls = [
      [api.addTestJob('p1'), '/api/printers/p1/jobs'],
      [api.refillPaper('p5'), '/api/printers/p5/paper/refill'],
      [api.replaceToner('p2', 'magenta'), '/api/printers/p2/toner/magenta/replace'],
      [api.clearErrors('p4'), '/api/printers/p4/errors/clear'],
      [api.cancelJob('j2'), '/api/jobs/j2/cancel'],
      [api.resolveError('e1'), '/api/errors/e1/resolve'],
      [api.stopSimulation(), '/api/simulation/stop'],
      [api.startSimulation(), '/api/simulation/start'],
    ] as const;
    for (const [obs, url] of calls) {
      obs.subscribe();
      const req = http.expectOne(url);
      expect(req.request.method).toBe('POST');
      req.flush(null, { status: 204, statusText: 'No Content' });
    }
  });

  it('並べ替えは direction=up / down で送る', () => {
    api.moveJob('j2', -1).subscribe();
    api.moveJob('j3', 1).subscribe();
    const up = http.expectOne((r) => r.url === '/api/jobs/j2/move');
    const down = http.expectOne((r) => r.url === '/api/jobs/j3/move');
    expect(up.request.params.get('direction')).toBe('up');
    expect(down.request.params.get('direction')).toBe('down');
    up.flush(null);
    down.flush(null);
  });
});
