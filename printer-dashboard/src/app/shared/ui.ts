import { Component, computed, inject, input } from '@angular/core';
import { I18n } from '../i18n';
import { ErrorLevel, JobStatus, PrinterStatus, Toner, TONER_LOW, TonerColor } from '../models';

/** プリンターの状態バッジ */
@Component({
  selector: 'app-status-badge',
  template: `<span class="badge" [class]="'badge st-' + status()">{{ label() }}</span>`,
})
export class StatusBadge {
  readonly status = input.required<PrinterStatus>();
  private readonly m = inject(I18n).m;
  protected readonly label = computed(() => this.m().status[this.status()]);
}

/** ジョブの状態バッジ */
@Component({
  selector: 'app-job-badge',
  template: `<span class="badge" [class]="'badge job-' + status()">{{ label() }}</span>`,
})
export class JobBadge {
  readonly status = input.required<JobStatus>();
  private readonly m = inject(I18n).m;
  protected readonly label = computed(() => this.m().jobStatus[this.status()]);
}

/** エラー履歴の重要度バッジ */
@Component({
  selector: 'app-level-badge',
  template: `<span class="badge" [class]="'badge lv-' + level()">{{ label() }}</span>`,
})
export class LevelBadge {
  readonly level = input.required<ErrorLevel>();
  private readonly m = inject(I18n).m;
  protected readonly label = computed(() => this.m().level[this.level()]);
}

/** 進み具合などを表す横棒 */
@Component({
  selector: 'app-meter',
  template: `
    <div class="meter" [class.low]="low()" [attr.aria-label]="label()" role="meter"
         [attr.aria-valuenow]="value()" aria-valuemin="0" aria-valuemax="100">
      <div class="meter-fill" [style.width.%]="value()" [style.background]="color()"></div>
    </div>`,
})
export class Meter {
  readonly value = input.required<number>();
  readonly color = input<string>('');
  readonly label = input<string>('');
  readonly low = input(false);
}

const TONER_CSS: Record<TonerColor, string> = {
  black: '#334155', cyan: '#06b6d4', magenta: '#db2777', yellow: '#eab308',
};

/** トナー残量（カラーは4色、モノクロは黒のみ） */
@Component({
  selector: 'app-toner',
  imports: [Meter],
  template: `
    <div class="toner" [class.compact]="compact()">
      @for (c of colors(); track c) {
        <div class="toner-row">
          <span class="toner-dot" [style.background]="css[c]"></span>
          @if (!compact()) { <span class="toner-name">{{ m().toner[c] }}</span> }
          <app-meter [value]="printer().toner[c]" [color]="css[c]" [low]="printer().toner[c] < lowLine"
                     [label]="m().toner[c] + ' ' + printer().toner[c].toFixed(0) + '%'" />
          <span class="toner-val" [class.warn]="printer().toner[c] < lowLine">{{ printer().toner[c].toFixed(0) }}%</span>
        </div>
      }
    </div>`,
})
export class TonerLevels {
  readonly printer = input.required<{ color: boolean; toner: Toner }>();
  readonly compact = input(false);
  protected readonly css = TONER_CSS;
  protected readonly m = inject(I18n).m;
  protected readonly lowLine = TONER_LOW;
  protected readonly colors = computed<TonerColor[]>(() =>
    this.printer().color ? ['black', 'cyan', 'magenta', 'yellow'] : ['black']);
}
