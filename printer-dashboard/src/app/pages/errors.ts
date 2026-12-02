import { DatePipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { toObservable } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { PrinterApi } from '../api/printer-api';
import { pollResource } from '../api/poll';
import { SummaryStore } from '../api/summary-store';
import { I18n } from '../i18n';
import { ErrorLevel } from '../models';
import { LevelBadge } from '../shared/ui';

@Component({
  selector: 'app-errors',
  imports: [DatePipe, RouterLink, LevelBadge],
  template: `
    @let t = m().errorsPage;
    <header class="page-head">
      <div>
        <h1>{{ m().nav.errors }}</h1>
        <p class="sub">{{ t.sub(s()?.unresolvedErrors ?? '-') }}</p>
      </div>
    </header>

    <div class="toolbar">
      <div class="chips" role="group" [attr.aria-label]="t.filterLabel">
        @for (f of levels(); track f.value) {
          <button class="chip" [class.on]="level() === f.value" (click)="level.set(f.value)">{{ f.label }}</button>
        }
      </div>
      <label class="check">
        <input type="checkbox" [checked]="onlyOpen()" (change)="onlyOpen.set($any($event.target).checked)">
        {{ t.onlyOpen }}
      </label>
    </div>

    <div class="card">
      @if (errors.value(); as rows) {
        <ul class="log">
          @for (e of rows; track e.id) {
            <li [class.done]="e.resolved">
              <app-level-badge [level]="e.level" />
              <span class="code">{{ e.code }}</span>
              <span class="msg">
                <a [routerLink]="['/printers', e.printerId]">{{ e.printerName }}</a>：{{ e.message }}
              </span>
              <span class="sub">{{ e.at | date: 'M/d HH:mm' }}</span>
              @if (!e.resolved && e.level !== 'info') {
                <button class="btn small" (click)="resolve(e.id)">{{ m().resolve }}</button>
              } @else if (e.level !== 'info') {
                <span class="sub">{{ m().resolved }}</span>
              }
            </li>
          } @empty {
            <li class="empty">{{ t.empty }}</li>
          }
        </ul>
      } @else {
        <p class="empty">{{ m().loading }}</p>
      }
    </div>
  `,
})
export class Errors {
  private readonly api = inject(PrinterApi);
  private readonly summary = inject(SummaryStore);
  protected readonly s = this.summary.summary;
  protected readonly level = signal<ErrorLevel | 'all'>('all');
  protected readonly onlyOpen = signal(false);
  protected readonly m = inject(I18n).m;
  protected readonly levels = computed<{ value: ErrorLevel | 'all'; label: string }[]>(() => {
    const m = this.m();
    return [
      { value: 'all', label: m.all },
      ...(['error', 'warning', 'info'] as const).map((v) => ({ value: v, label: m.level[v] })),
    ];
  });

  private readonly params = computed(() => ({ level: this.level(), unresolved: this.onlyOpen() }));

  /** GET /api/errors?level=…&unresolved=… */
  protected readonly errors = pollResource(
    () => this.api.errors(this.params().level, this.params().unresolved),
    { trigger: toObservable(this.params) },
  );

  protected resolve(errorId: string) {
    this.api.resolveError(errorId).subscribe(() => {
      this.errors.reload();
      this.summary.reload();
    });
  }
}
