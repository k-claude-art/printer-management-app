import { Component, ElementRef, inject, signal, viewChild } from '@angular/core';
import { I18n } from '../i18n';
import { Lang, POLL_CHOICES, DEFAULT_POLL_MS, SettingsStore } from './settings-store';
import { SettingsPrinters } from './settings-printers';

export type SettingsSection = 'printers' | 'language' | 'refresh';

/**
 * システム設定のポップアップ。左の項目リストから選ぶと、右に内容が出る（スマホでは上に項目が並ぶ）。
 * ブラウザ標準の <dialog> を使うので、Esc キーで閉じる・背景を操作できない、が自動で効く。
 */
@Component({
  selector: 'app-settings-dialog',
  imports: [SettingsPrinters],
  template: `
    @let t = m().settings;
    <dialog #dialog class="st-dialog" aria-labelledby="st-title" (close)="isOpen.set(false)" (click)="onBackdrop($event)">
      <div class="st-inner">
        <header class="st-head">
          <h2 id="st-title">⚙ {{ t.title }}</h2>
          <button class="icon-btn" (click)="close()" [attr.aria-label]="t.close">✕</button>
        </header>

        <div class="st-body">
          <nav class="st-menu" [attr.aria-label]="t.title">
            @for (s of sections; track s) {
              @let sec = t.sections[s];
              <button class="st-item" [class.on]="section() === s" [attr.aria-current]="section() === s"
                      (click)="section.set(s)">
                <span class="st-icon">{{ sec.icon }}</span>
                <span class="st-text"><b>{{ sec.label }}</b><small>{{ sec.desc }}</small></span>
                <span class="st-chev">›</span>
              </button>
            }
          </nav>

          <section class="st-pane">
            <h2>{{ t.sections[section()].label }}</h2>
            @if (isOpen()) {
              @switch (section()) {
                @case ('printers') {
                  <app-settings-printers />
                }
                @case ('language') {
                  <div class="st-options" role="radiogroup" [attr.aria-label]="t.sections.language.label">
                    @for (l of langs; track l.value) {
                      <label class="st-option" [class.on]="settings.lang() === l.value">
                        <input type="radio" name="lang" [checked]="settings.lang() === l.value" (change)="settings.lang.set(l.value)">
                        <span><b>{{ l.label }}</b><small>{{ l.sub }}</small></span>
                      </label>
                    }
                  </div>
                  <p class="sub">{{ t.language.note }}</p>
                }
                @case ('refresh') {
                  <div class="st-options" role="radiogroup" [attr.aria-label]="t.sections.refresh.label">
                    @for (ms of pollChoices; track ms) {
                      <label class="st-option" [class.on]="settings.pollMs() === ms">
                        <input type="radio" name="poll" [checked]="settings.pollMs() === ms" (change)="settings.pollMs.set(ms)">
                        <span><b>{{ t.refresh.seconds(ms / 1000) }}</b>
                          @if (ms === defaultPoll) { <small class="tag">{{ t.refresh.recommended }}</small> }
                        </span>
                      </label>
                    }
                  </div>
                  <p class="sub">{{ t.refresh.note }}</p>
                }
              }
            }
          </section>
        </div>
      </div>
    </dialog>
  `,
})
export class SettingsDialog {
  protected readonly m = inject(I18n).m;
  protected readonly settings = inject(SettingsStore);
  private readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');

  protected readonly isOpen = signal(false);
  protected readonly section = signal<SettingsSection>('printers');
  protected readonly sections: SettingsSection[] = ['printers', 'language', 'refresh'];
  protected readonly pollChoices = POLL_CHOICES;
  protected readonly defaultPoll = DEFAULT_POLL_MS;
  /** 言語名は、どの言語を表示中でもその言語自身の表記で出す */
  protected readonly langs: { value: Lang; label: string; sub: string }[] = [
    { value: 'ja', label: '日本語', sub: 'Japanese' },
    { value: 'en', label: 'English', sub: '英語' },
  ];

  open(section?: SettingsSection) {
    if (section) this.section.set(section);
    this.isOpen.set(true);
    this.dialog().nativeElement.showModal();
  }

  close() {
    this.dialog().nativeElement.close();
  }

  /** 背景（ダイアログの外側）をクリックしたら閉じる */
  protected onBackdrop(e: MouseEvent) {
    if (e.target === this.dialog().nativeElement) this.close();
  }
}
