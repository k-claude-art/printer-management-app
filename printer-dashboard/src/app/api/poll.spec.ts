import { HttpErrorResponse } from '@angular/common/http';
import { Injector, runInInjectionContext } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Subject, of, throwError } from 'rxjs';
import { pollResource } from './poll';

describe('pollResource', () => {
  const create = <T>(load: () => any, options = {}) =>
    runInInjectionContext(TestBed.inject(Injector), () => pollResource<T>(load, options));

  afterEach(() => vi.useRealTimers());

  it('すぐに1回取得し、その後は一定間隔で取り直す', () => {
    vi.useFakeTimers();
    let n = 0;
    const res = create<number>(() => of(++n), { intervalMs: 1000 });
    expect(res.value()).toBe(1);
    vi.advanceTimersByTime(1000);
    expect(res.value()).toBe(2);
    vi.advanceTimersByTime(1000);
    expect(res.value()).toBe(3);
  });

  it('reload() ですぐ取り直す', () => {
    let n = 0;
    const res = create<number>(() => of(++n), { intervalMs: 60_000 });
    res.reload();
    expect(res.value()).toBe(2);
  });

  it('trigger を指定したら、その値が来るまで取得しない', () => {
    const trigger = new Subject<string>();
    let n = 0;
    const res = create<number>(() => of(++n), { trigger, intervalMs: 60_000 });
    expect(res.value()).toBeUndefined();
    trigger.next('p1');
    expect(res.value()).toBe(1);
  });

  it('404 は notFound、それ以外は接続エラー。成功したら消える', () => {
    let fail: HttpErrorResponse | null = new HttpErrorResponse({ status: 404 });
    const res = create<string>(() => (fail ? throwError(() => fail) : of('ok')), { intervalMs: 60_000 });
    expect(res.notFound()).toBe(true);

    fail = new HttpErrorResponse({ status: 0 });
    res.reload();
    expect(res.notFound()).toBe(false);
    expect(res.error()).toBe('connection');

    fail = null;
    res.reload();
    expect(res.value()).toBe('ok');
    expect(res.error()).toBeNull();
  });

  it('エラーが起きても、前に取得した値は残す', () => {
    let fail = false;
    const res = create<string>(() => (fail ? throwError(() => new HttpErrorResponse({ status: 500 })) : of('前の値')), { intervalMs: 60_000 });
    fail = true;
    res.reload();
    expect(res.value()).toBe('前の値');
    expect(res.error()).not.toBeNull();
  });
});
