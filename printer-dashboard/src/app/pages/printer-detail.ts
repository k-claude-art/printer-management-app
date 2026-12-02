import { DatePipe } from '@angular/common';
import { Component, computed, inject, input, signal } from '@angular/core';
import { toObservable } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { Observable } from 'rxjs';
import { PrinterApi } from '../api/printer-api';
import { LoadError, errorKind, pollResource } from '../api/poll';
import { SummaryStore } from '../api/summary-store';
import { I18n } from '../i18n';
import { emptyToners, lowToners, TonerColor } from '../models';
import { JobBadge, LevelBadge, Meter, StatusBadge, TonerLevels } from '../shared/ui';

@Component({
  selector: 'app-printer-detail',
  imports: [RouterLink, DatePipe, StatusBadge, JobBadge, LevelBadge, Meter, TonerLevels],
  template: `
    @let t = m().detail;
    <a class="back" routerLink="/">{{ t.back }}</a>

    @if (actionError(); as err) {
      <div class="alert al-error" role="alert"><span>{{ m().loadError[err] }}</span></div>
    }

    @if (detail.value(); as d) {
      @let p = d.printer;
      <header class="page-head">
        <div>
          <h1>{{ p.name }}</h1>
          <p class="sub">{{ p.location }} ／ {{ p.model }} ／ {{ p.ip }}</p>
        </div>
        <app-status-badge [status]="p.status" />
      </header>

      @if (p.status === 'error' || p.status === 'paper_out' || p.status === 'offline') {
        <div [class]="'alert al-' + p.status">
          <span>{{ t.alert[p.status] }}</span>
          <button class="btn primary" [disabled]="busy()" (click)="act(api.clearErrors(p.id))">{{ t.fix[p.status] }}</button>
        </div>
      } @else if (p.status === 'toner_out') {
        <div class="alert al-toner_out">
          <span>{{ t.tonerOut(emptyNames()) }}</span>
          <div class="alert-actions">
            @for (c of empty(); track c) {
              <button class="btn primary" [disabled]="busy()" (click)="act(api.replaceToner(p.id, c))">{{ t.replace(m().toner[c]) }}</button>
            }
          </div>
        </div>
      }

      <div class="cols">
        <section class="card">
          <h2>{{ t.supplies }}</h2>
          <app-toner [printer]="p" />
          @if (low().length) {
            <div class="actions">
              @for (c of low(); track c) {
                <button class="btn" [disabled]="busy()" (click)="act(api.replaceToner(p.id, c))">{{ t.replace(m().toner[c]) }}</button>
              }
            </div>
          }
          <div class="paper">
            <div class="pc-job-line"><span>{{ t.tray }}</span><span>{{ t.sheets(p.paper, p.paperCapacity) }}</span></div>
            <app-meter [value]="p.paper / p.paperCapacity * 100" [low]="p.paper / p.paperCapacity < 0.2" [label]="t.paperLevel" />
            <div class="actions"><button class="btn" [disabled]="busy()" (click)="act(api.refillPaper(p.id))">{{ t.refill }}</button></div>
          </div>
        </section>

        <section class="card">
          <div class="card-head">
            <h2>{{ t.queue }}</h2>
            <button class="btn" [disabled]="busy()" (click)="act(api.addTestJob(p.id))">{{ t.addTest }}</button>
          </div>
          @if (d.queue.length) {
            <ol class="queue">
              @for (j of d.queue; track j.id; let i = $index; let last = $last) {
                <li class="q-item" [class.is-printing]="j.status === 'printing'">
                  <div class="q-main">
                    <div class="pc-job-line">
                      <span class="ellipsis"><b>{{ j.document }}</b></span>
                      <app-job-badge [status]="j.status" />
                    </div>
                    <div class="sub">{{ j.owner }} ／ {{ t.pages(j.pages) }} ／ {{ j.submittedAt | date: 'HH:mm' }} {{ t.received }}</div>
                    @if (j.status === 'printing') {
                      <app-meter [value]="j.printed / j.pages * 100" [label]="m().progress" />
                    }
                  </div>
                  <div class="q-actions">
                    @if (j.status === 'waiting') {
                      <button class="icon-btn" [disabled]="busy() || i === firstWaitingIndex()" (click)="act(api.moveJob(j.id, -1))" [attr.aria-label]="t.up">▲</button>
                      <button class="icon-btn" [disabled]="busy() || last" (click)="act(api.moveJob(j.id, 1))" [attr.aria-label]="t.down">▼</button>
                    }
                    <button class="icon-btn danger" [disabled]="busy()" (click)="act(api.cancelJob(j.id))" [attr.aria-label]="m().cancel">✕</button>
                  </div>
                </li>
              }
            </ol>
          } @else {
            <p class="empty">{{ t.queueEmpty }}</p>
          }

          @if (d.recent.length) {
            <h3>{{ t.recent }}</h3>
            <ul class="history">
              @for (j of d.recent; track j.id) {
                <li><span class="ellipsis">{{ j.document }}</span><app-job-badge [status]="j.status" /><span class="sub">{{ j.finishedAt | date: 'HH:mm' }}</span></li>
              }
            </ul>
          }
        </section>
      </div>

      <section class="card">
        <h2>{{ t.errorLog }}</h2>
        <ul class="log">
          @for (e of d.errors; track e.id) {
            <li [class.done]="e.resolved">
              <app-level-badge [level]="e.level" />
              <span class="code">{{ e.code }}</span>
              <span class="msg">{{ e.message }}</span>
              <span class="sub">{{ e.at | date: 'M/d HH:mm' }}</span>
              @if (!e.resolved && e.level !== 'info') {
                <button class="btn small" [disabled]="busy()" (click)="act(api.resolveError(e.id))">{{ m().resolve }}</button>
              } @else if (e.level !== 'info') {
                <span class="sub">{{ m().resolved }}</span>
              }
            </li>
          } @empty {
            <li class="empty">{{ t.noHistory }}</li>
          }
        </ul>
      </section>
    } @else if (detail.notFound()) {
      <p class="empty">{{ t.notFound }}</p>
    } @else if (!detail.error()) {
      <p class="empty">{{ m().loading }}</p>
    }
  `,
})
export class PrinterDetail {
  protected readonly api = inject(PrinterApi);
  private readonly summary = inject(SummaryStore);
  protected readonly m = inject(I18n).m;
  /** ルートの :id が入る */
  readonly id = input.required<string>();

  /** GET /api/printers/{id}。ID が変わったらすぐ取り直す */
  protected readonly detail = pollResource(() => this.api.printer(this.id()), {
    trigger: toObservable(this.id),
  });

  /** 操作の送信中はボタンを押せないようにする */
  protected readonly busy = signal(false);
  protected readonly actionError = signal<LoadError | null>(null);

  protected readonly firstWaitingIndex = computed(() =>
    this.detail.value()?.queue.findIndex((j) => j.status === 'waiting') ?? -1);
  protected readonly low = computed<TonerColor[]>(() => {
    const p = this.detail.value()?.printer;
    return p ? lowToners(p) : [];
  });
  /** 0% のトナー色（1色でもあると「トナー切れ」で印刷が止まる） */
  protected readonly empty = computed<TonerColor[]>(() => {
    const p = this.detail.value()?.printer;
    return p ? emptyToners(p) : [];
  });
  protected readonly emptyNames = computed(() =>
    this.empty().map((c) => this.m().toner[c]).join(this.m().detail.colorSep));

  /** 操作の API を呼び、成功したらこの画面と集計を取り直す */
  protected act(request: Observable<unknown>) {
    this.busy.set(true);
    request.subscribe({
      next: () => {
        this.detail.reload();
        this.summary.reload();
      },
      error: (err: unknown) => {
        this.actionError.set(errorKind(err));
        this.busy.set(false);
      },
      complete: () => {
        this.actionError.set(null);
        this.busy.set(false);
      },
    });
  }
}
