import { HttpErrorResponse } from '@angular/common/http';
import { Component, ElementRef, computed, inject, signal, viewChild } from '@angular/core';
import { Observable } from 'rxjs';
import { PrinterApi } from '../api/printer-api';
import { errorKind, pollResource } from '../api/poll';
import { SummaryStore } from '../api/summary-store';
import { I18n } from '../i18n';
import { NewPrinter, Printer } from '../models';
import { StatusBadge } from '../shared/ui';

const IPV4 = /^((25[0-5]|2[0-4]\d|1\d\d|[1-9]?\d)\.){3}(25[0-5]|2[0-4]\d|1\d\d|[1-9]?\d)$/;

/**
 * 設定画面の「プリンターの登録」。
 * 一覧は GET /api/printers、登録は POST /api/printers、
 * 編集は GET /api/printers/{id} で今の値を取ってから PUT /api/printers/{id}、削除は DELETE /api/printers/{id}。
 * この部品が表示されている間だけ一覧を取得する。
 */
@Component({
  selector: 'app-settings-printers',
  imports: [StatusBadge],
  template: `
    @let t = m().settings.printers;
    @if (message(); as msg) {
      <p class="st-msg" [class.err]="msg.error" role="status">{{ msg.text }}</p>
    }

    <h3 class="st-h">{{ t.registered(list.value()?.length ?? 0) }}</h3>
    <ul class="st-list">
      @for (p of list.value(); track p.id) {
        <li [class.editing]="editingId() === p.id">
          <div class="st-list-main">
            <b class="ellipsis">{{ p.name }}</b>
            <span class="sub ellipsis">{{ p.location }}</span>
          </div>
          <app-status-badge [status]="p.status" />
          @if (confirming() === p.id) {
            <span class="st-confirm">
              <span>{{ t.confirm }}</span>
              <button class="btn small danger" [disabled]="busy()" (click)="remove(p.id, p.name)">{{ t.yes }}</button>
              <button class="btn small" (click)="confirming.set(null)">{{ t.no }}</button>
            </span>
          } @else {
            <span class="st-row-actions">
              <button class="btn small" [disabled]="busy()" (click)="edit(p.id)">{{ t.edit }}</button>
              <button class="btn small" [disabled]="busy()" (click)="confirming.set(p.id)">{{ t.remove }}</button>
            </span>
          }
        </li>
      } @empty {
        <li class="empty">{{ m().loading }}</li>
      }
    </ul>

    <h3 class="st-h" #formHead>{{ editingId() ? t.editTitle(editingName()) : t.add }}</h3>
    <form class="st-form" [class.is-edit]="editingId()" (submit)="$event.preventDefault(); save()">
      <label><span>{{ t.name }} <span class="req">*</span></span>
        <input [value]="name()" (input)="name.set(val($event))" [placeholder]="t.namePh" maxlength="30" required>
      </label>
      <label>{{ t.model }}
        <input [value]="model()" (input)="model.set(val($event))" [placeholder]="t.modelPh" maxlength="30">
      </label>
      <label>{{ t.location }}
        <input [value]="location()" (input)="location.set(val($event))" [placeholder]="t.locationPh" maxlength="40">
      </label>
      <label><span>{{ t.ip }} <span class="req">*</span></span>
        <input [value]="ip()" (input)="ip.set(val($event))" placeholder="192.168.10.30" inputmode="decimal"
               [class.invalid]="ip() && !ipValid()" [attr.aria-invalid]="!!ip() && !ipValid()" required>
        @if (ip() && !ipValid()) { <small class="field-err">{{ t.ipInvalid }}</small> }
      </label>
      <fieldset class="st-seg">
        <legend>{{ t.type }}</legend>
        <label><input type="radio" name="kind" [checked]="color()" (change)="color.set(true)"> {{ t.color }}</label>
        <label><input type="radio" name="kind" [checked]="!color()" (change)="color.set(false)"> {{ t.mono }}</label>
      </fieldset>
      <label>{{ t.capacity }}
        <input type="number" min="50" max="5000" step="50" [value]="capacity()" (input)="capacity.set(+val($event))">
      </label>
      @if (editingId() && colorChangeNote(); as note) {
        <p class="sub st-form-note">{{ note }}</p>
      }
      <div class="st-form-foot">
        @if (editingId()) {
          <button class="btn" type="button" (click)="cancelEdit()">{{ t.cancelEdit }}</button>
        }
        <button class="btn primary" type="submit" [disabled]="!canSubmit()">{{ editingId() ? t.update : t.submit }}</button>
      </div>
    </form>
    <p class="sub">{{ t.note }}</p>
  `,
})
export class SettingsPrinters {
  private readonly api = inject(PrinterApi);
  private readonly summary = inject(SummaryStore);
  protected readonly m = inject(I18n).m;
  private readonly formHead = viewChild.required<ElementRef<HTMLElement>>('formHead');

  /** GET /api/printers（設定画面を開いている間だけ） */
  protected readonly list = pollResource(() => this.api.printers({ status: 'all', q: '' }));

  protected readonly name = signal('');
  protected readonly model = signal('');
  protected readonly location = signal('');
  protected readonly ip = signal('');
  protected readonly color = signal(true);
  protected readonly capacity = signal(500);

  /** 編集中のプリンター（null なら新規登録） */
  protected readonly editing = signal<Printer | null>(null);
  protected readonly editingId = computed(() => this.editing()?.id ?? null);
  protected readonly editingName = computed(() => this.editing()?.name ?? '');

  protected readonly busy = signal(false);
  protected readonly confirming = signal<string | null>(null);
  protected readonly message = signal<{ text: string; error: boolean } | null>(null);

  protected readonly ipValid = computed(() => IPV4.test(this.ip().trim()));
  protected readonly canSubmit = computed(() =>
    !this.busy() && this.name().trim() !== '' && this.ipValid()
    && this.capacity() >= 50 && this.capacity() <= 5000);

  /** 種類を変えたときに、トナーがどうなるかを知らせる */
  protected readonly colorChangeNote = computed(() => {
    const before = this.editing();
    if (!before || before.color === this.color()) return null;
    const t = this.m().settings.printers;
    return this.color() ? t.toColorNote : t.toMonoNote;
  });

  protected val(e: Event): string {
    return (e.target as HTMLInputElement).value;
  }

  /** 編集を始める。一覧には IP などがないので、詳細 API で今の値を取ってからフォームに入れる */
  protected edit(id: string) {
    this.confirming.set(null);
    this.busy.set(true);
    this.api.printer(id).subscribe({
      next: ({ printer: p }) => {
        this.editing.set(p);
        this.name.set(p.name);
        this.model.set(p.model);
        this.location.set(p.location);
        this.ip.set(p.ip);
        this.color.set(p.color);
        this.capacity.set(p.paperCapacity);
        this.message.set(null);
        this.busy.set(false);
        this.formHead().nativeElement.scrollIntoView?.({ behavior: 'smooth', block: 'start' });
      },
      error: (err: unknown) => this.fail(err),
    });
  }

  protected cancelEdit() {
    this.editing.set(null);
    this.resetForm();
  }

  /** 新規なら POST、編集中なら PUT */
  protected save() {
    if (!this.canSubmit()) return;
    const t = this.m().settings.printers;
    const req: NewPrinter = {
      name: this.name().trim(), model: this.model().trim(), location: this.location().trim(),
      ip: this.ip().trim(), color: this.color(), paperCapacity: this.capacity(),
    };
    const id = this.editingId();
    const request: Observable<Printer> = id ? this.api.updatePrinter(id, req) : this.api.addPrinter(req);
    this.busy.set(true);
    request.subscribe({
      next: (p) => {
        this.message.set({ text: id ? t.updated(p.name) : t.added(p.name), error: false });
        this.editing.set(null);
        this.resetForm();
        this.done();
      },
      error: (err: unknown) => this.fail(err, t.duplicate),
    });
  }

  protected remove(id: string, name: string) {
    const t = this.m().settings.printers;
    this.busy.set(true);
    this.api.removePrinter(id).subscribe({
      next: () => {
        this.message.set({ text: t.removed(name), error: false });
        if (this.editingId() === id) this.cancelEdit();
        this.done();
      },
      error: (err: unknown) => {
        this.confirming.set(null);
        this.fail(err, t.printing);
      },
    });
  }

  /** 409 のときは操作ごとの説明（conflictText）、それ以外はエラーの種類ごとの文言を出す */
  private fail(err: unknown, conflictText?: string) {
    const conflict = err instanceof HttpErrorResponse && err.status === 409;
    this.message.set({
      text: conflict && conflictText ? conflictText : this.m().loadError[errorKind(err)],
      error: true,
    });
    this.busy.set(false);
  }

  private resetForm() {
    this.name.set('');
    this.model.set('');
    this.location.set('');
    this.ip.set('');
    this.color.set(true);
    this.capacity.set(500);
  }

  private done() {
    this.confirming.set(null);
    this.busy.set(false);
    this.list.reload();
    this.summary.reload();
  }
}
