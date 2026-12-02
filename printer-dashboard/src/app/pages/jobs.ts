import { DatePipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { toObservable } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { JobFilter, PrinterApi } from '../api/printer-api';
import { pollResource } from '../api/poll';
import { SummaryStore } from '../api/summary-store';
import { I18n } from '../i18n';
import { JobBadge, Meter } from '../shared/ui';

@Component({
  selector: 'app-jobs',
  imports: [DatePipe, RouterLink, JobBadge, Meter],
  template: `
    @let t = m().jobs;
    <header class="page-head">
      <div>
        <h1>{{ m().nav.jobs }}</h1>
        <p class="sub">{{ t.sub(s()?.printingJobs ?? '-', s()?.waitingJobs ?? '-') }}</p>
      </div>
    </header>

    <div class="toolbar">
      <div class="chips" role="group" [attr.aria-label]="t.filterLabel">
        @for (f of filters(); track f.value) {
          <button class="chip" [class.on]="filter() === f.value" (click)="filter.set(f.value)">{{ f.label }}</button>
        }
      </div>
    </div>

    <div class="card table-card">
      <table class="table">
        <thead>
          <tr><th>{{ t.cols.document }}</th><th>{{ t.cols.printer }}</th><th>{{ t.cols.owner }}</th><th>{{ t.cols.progress }}</th><th>{{ t.cols.status }}</th><th>{{ t.cols.received }}</th><th></th></tr>
        </thead>
        <tbody>
          @if (jobs.value(); as rows) {
            @for (j of rows; track j.id) {
              <tr>
                <td [attr.data-label]="t.cols.document"><b>{{ j.document }}</b></td>
                <td [attr.data-label]="t.cols.printer"><a [routerLink]="['/printers', j.printerId]">{{ j.printerName }}</a></td>
                <td [attr.data-label]="t.cols.owner">{{ j.owner }}</td>
                <td [attr.data-label]="t.cols.progress" class="progress-cell">
                  <app-meter [value]="j.printed / j.pages * 100" [label]="m().progress" />
                  <span class="sub">{{ j.printed }}/{{ j.pages }}</span>
                </td>
                <td [attr.data-label]="t.cols.status"><app-job-badge [status]="j.status" /></td>
                <td [attr.data-label]="t.cols.received">{{ j.submittedAt | date: 'HH:mm' }}</td>
                <td class="td-actions">
                  @if (j.status === 'printing' || j.status === 'waiting') {
                    <button class="btn small" (click)="cancel(j.id)">{{ m().cancel }}</button>
                  }
                </td>
              </tr>
            } @empty {
              <tr><td colspan="7" class="empty">{{ t.empty }}</td></tr>
            }
          } @else {
            <tr><td colspan="7" class="empty">{{ m().loading }}</td></tr>
          }
        </tbody>
      </table>
    </div>
  `,
})
export class Jobs {
  private readonly api = inject(PrinterApi);
  private readonly summary = inject(SummaryStore);
  protected readonly s = this.summary.summary;
  protected readonly filter = signal<JobFilter>('active');
  protected readonly m = inject(I18n).m;
  protected readonly filters = computed<{ value: JobFilter; label: string }[]>(() => {
    const m = this.m();
    return [
      { value: 'active', label: m.jobs.active },
      ...(['printing', 'waiting', 'done', 'canceled'] as const).map((v) => ({ value: v, label: m.jobStatus[v] })),
      { value: 'all', label: m.all },
    ];
  });

  /** GET /api/jobs?status=… */
  protected readonly jobs = pollResource(() => this.api.jobs(this.filter()), {
    trigger: toObservable(this.filter),
  });

  protected cancel(jobId: string) {
    this.api.cancelJob(jobId).subscribe(() => {
      this.jobs.reload();
      this.summary.reload();
    });
  }
}
