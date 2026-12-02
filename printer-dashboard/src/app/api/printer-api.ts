import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';
import {
  ErrorDto, ErrorLevel, ErrorLog, ErrorView, JobDto, JobStatus, JobView, NewPrinter, Printer, PrinterDetail, PrinterListItem,
  PrinterStatus, PrintJob, Summary, TonerColor,
} from '../models';

/** バックエンド（Spring Boot）の API。開発中は proxy.conf.json で localhost:8080 に転送される */
export const API = '/api';

export type PrinterFilter = 'all' | 'attention' | PrinterStatus;
export type JobFilter = 'active' | 'all' | JobStatus;

/** API 呼び出しだけを担当する。状態は持たない（状態は各画面が持つ） */
@Injectable({ providedIn: 'root' })
export class PrinterApi {
  private readonly http = inject(HttpClient);

  // ---- 取得 ----

  summary(): Observable<Summary> {
    return this.http.get<Summary>(`${API}/summary`);
  }

  printers(params: { status: PrinterFilter; q: string }): Observable<PrinterListItem[]> {
    let p = new HttpParams().set('status', params.status);
    if (params.q) p = p.set('q', params.q);
    return this.http.get<PrinterListItem[]>(`${API}/printers`, { params: p });
  }

  printer(id: string): Observable<PrinterDetail> {
    type Dto = Omit<PrinterDetail, 'queue' | 'recent' | 'errors'> & {
      queue: JobDto[]; recent: JobDto[]; errors: ErrorDto[];
    };
    return this.http.get<Dto>(`${API}/printers/${encodeURIComponent(id)}`).pipe(
      map((d) => ({
        printer: d.printer,
        queue: d.queue.map(toJob),
        recent: d.recent.map(toJob),
        errors: d.errors.map(toError),
      })),
    );
  }

  jobs(status: JobFilter): Observable<JobView[]> {
    return this.http
      .get<JobDto<JobView>[]>(`${API}/jobs`, { params: { status } })
      .pipe(map((js) => js.map((j) => toJob(j))));
  }

  errors(level: ErrorLevel | 'all', unresolved: boolean): Observable<ErrorView[]> {
    return this.http
      .get<ErrorDto<ErrorView>[]>(`${API}/errors`, { params: { level, unresolved } })
      .pipe(map((es) => es.map((e) => toError(e))));
  }

  // ---- プリンターの登録・更新・削除（設定画面） ----

  /** 入力が正しくなければ 400、同じ IP があれば 409 */
  addPrinter(req: NewPrinter): Observable<Printer> {
    return this.http.post<Printer>(`${API}/printers`, req);
  }

  /** 入力が正しくなければ 400、ほかのプリンターと同じ IP なら 409 */
  updatePrinter(printerId: string, req: NewPrinter): Observable<Printer> {
    return this.http.put<Printer>(`${API}/printers/${encodeURIComponent(printerId)}`, req);
  }

  /** 印刷中なら 409 */
  removePrinter(printerId: string): Observable<unknown> {
    return this.http.delete(`${API}/printers/${encodeURIComponent(printerId)}`);
  }

  // ---- 操作（成功すると 204 / 201。画面側でデータを取り直す） ----

  addTestJob(printerId: string) {
    return this.post(`/printers/${printerId}/jobs`);
  }

  refillPaper(printerId: string) {
    return this.post(`/printers/${printerId}/paper/refill`);
  }

  replaceToner(printerId: string, color: TonerColor) {
    return this.post(`/printers/${printerId}/toner/${color}/replace`);
  }

  clearErrors(printerId: string) {
    return this.post(`/printers/${printerId}/errors/clear`);
  }

  cancelJob(jobId: string) {
    return this.post(`/jobs/${jobId}/cancel`);
  }

  moveJob(jobId: string, dir: -1 | 1) {
    return this.post(`/jobs/${jobId}/move`, { direction: dir < 0 ? 'up' : 'down' });
  }

  resolveError(errorId: string) {
    return this.post(`/errors/${errorId}/resolve`);
  }

  startSimulation() {
    return this.post('/simulation/start');
  }

  stopSimulation() {
    return this.post('/simulation/stop');
  }

  private post(path: string, params?: Record<string, string>): Observable<unknown> {
    return this.http.post(`${API}${path}`, null, { params });
  }
}

/** 日付の文字列を Date に変換 */
export function toJob<T extends PrintJob>(j: JobDto<T>): T {
  return {
    ...j,
    submittedAt: new Date(j.submittedAt),
    finishedAt: j.finishedAt ? new Date(j.finishedAt) : undefined,
  } as unknown as T;
}

export function toError<T extends ErrorLog>(e: ErrorDto<T>): T {
  return { ...e, at: new Date(e.at) } as unknown as T;
}
