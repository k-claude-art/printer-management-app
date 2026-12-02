import { Component, computed, inject, signal } from '@angular/core';
import { toObservable } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { debounceTime } from 'rxjs';
import { PrinterFilter, PrinterApi } from '../api/printer-api';
import { pollResource } from '../api/poll';
import { SummaryStore } from '../api/summary-store';
import { I18n } from '../i18n';
import { PrinterStatus } from '../models';
import { Meter, StatusBadge, TonerLevels } from '../shared/ui';

const STATUSES: PrinterStatus[] = ['printing', 'idle', 'error', 'paper_out', 'toner_out', 'offline'];

@Component({
  selector: 'app-dashboard',
  imports: [RouterLink, StatusBadge, TonerLevels, Meter],
  template: `
    <header class="page-head">
      <div>
        <h1>{{ m().nav.dashboard }}</h1>
        <p class="sub">{{ m().dashboard.sub(s()?.totalPrinters ?? '-') }}</p>
      </div>
    </header>

    @if (s(); as s) {
      <div class="summary">
        <button class="sum-card" (click)="filter.set('printing')"><b class="c-blue">{{ s.printing }}</b><span>{{ m().status.printing }}</span></button>
        <button class="sum-card" (click)="filter.set('idle')"><b class="c-green">{{ s.idle }}</b><span>{{ m().status.idle }}</span></button>
        <button class="sum-card" (click)="filter.set('attention')"><b class="c-red">{{ s.attention }}</b><span>{{ m().dashboard.attention }}</span></button>
        <button class="sum-card" (click)="filter.set('offline')"><b class="c-gray">{{ s.offline }}</b><span>{{ m().status.offline }}</span></button>
        <a class="sum-card" routerLink="/jobs"><b class="c-cyan">{{ s.waitingJobs }}</b><span>{{ m().dashboard.waitingJobs }}</span></a>
        <div class="sum-card"><b class="c-orange">{{ s.lowToner }}</b><span>{{ m().dashboard.lowToner }}</span></div>
      </div>
    }

    <div class="toolbar">
      <input class="search" type="search" [placeholder]="m().dashboard.search" [value]="query()"
             (input)="query.set($any($event.target).value)" [attr.aria-label]="m().dashboard.searchLabel">
      <div class="chips" role="group" [attr.aria-label]="m().dashboard.filterLabel">
        @for (f of filters(); track f.value) {
          <button class="chip" [class.on]="filter() === f.value" (click)="filter.set(f.value)">{{ f.label }}</button>
        }
      </div>
    </div>

    @if (list.value(); as printers) {
      <div class="grid">
        @for (p of printers; track p.id) {
          <a [class]="'card printer-card bd-' + p.status" [routerLink]="['/printers', p.id]">
            <div class="pc-head">
              <div>
                <h2>{{ p.name }}</h2>
                <p class="sub">{{ p.location }}</p>
              </div>
              <app-status-badge [status]="p.status" />
            </div>

            @if (p.currentJob; as job) {
              <div class="pc-job">
                <div class="pc-job-line"><span class="ellipsis">🖨 {{ job.document }}</span><span>{{ job.printed }}/{{ job.pages }}</span></div>
                <app-meter [value]="job.printed / job.pages * 100" [label]="m().progress" />
              </div>
            } @else {
              <div class="pc-job muted">{{ m().dashboard.noJob }}</div>
            }

            <app-toner [printer]="p" [compact]="true" />

            <div class="pc-foot">
              <span [class.warn]="p.paper / p.paperCapacity < 0.2">📄 {{ m().dashboard.paper(p.paper, p.paperCapacity) }}</span>
              <span>⏳ {{ m().dashboard.waiting(p.waitingJobs) }}</span>
            </div>
          </a>
        } @empty {
          <p class="empty">{{ m().dashboard.empty }}</p>
        }
      </div>
    } @else if (!list.error()) {
      <p class="empty">{{ m().loading }}</p>
    }
  `,
})
export class Dashboard {
  private readonly api = inject(PrinterApi);
  protected readonly m = inject(I18n).m;
  protected readonly s = inject(SummaryStore).summary;
  protected readonly query = signal('');
  protected readonly filter = signal<PrinterFilter>('all');

  protected readonly filters = computed<{ value: PrinterFilter; label: string }[]>(() => [
    { value: 'all', label: this.m().all },
    { value: 'attention', label: this.m().dashboard.attention },
    ...STATUSES.map((v) => ({ value: v as PrinterFilter, label: this.m().status[v] })),
  ]);

  /** 絞り込み条件。変わったらすぐ API を呼び直す（検索の入力中は少し待つ） */
  private readonly params = computed(() => ({ status: this.filter(), q: this.query().trim() }));

  /** GET /api/printers?status=…&q=… */
  protected readonly list = pollResource(() => this.api.printers(this.params()), {
    trigger: toObservable(this.params).pipe(debounceTime(250)),
  });
}
