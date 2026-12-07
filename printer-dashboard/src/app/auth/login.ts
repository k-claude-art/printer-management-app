import { Component, ElementRef, inject, signal, viewChild } from '@angular/core';
import { I18n } from '../i18n';
import { Lang, SettingsStore } from '../settings/settings-store';
import { Auth, LoginError, loginError } from './auth';

/** ログイン画面。パスワードはサーバーに送って確認し、画面では保存しない */
@Component({
  selector: 'app-login',
  template: `
    @let t = m();
    <div class="login-page">
      <form class="login-card" (submit)="submit($event)" novalidate>
        <div class="login-brand">
          <span class="logo">🖨</span>
          <div>
            <b>{{ t.appName }}</b>
            <small>{{ t.company }}</small>
          </div>
        </div>
        <h1>{{ t.auth.title }}</h1>
        <p class="sub">{{ t.auth.lead }}</p>

        @if (auth.demoHint(); as hint) {
          <p class="login-hint" role="note">{{ t.auth.demoHint(hint) }}</p>
        }

        @if (auth.expired()) {
          <p class="login-info" role="status">{{ t.auth.expired }}</p>
        }

        <label class="login-field">
          <span>{{ t.auth.password }}</span>
          <input #pw type="password" name="password" autocomplete="current-password" maxlength="72"
                 [value]="password()" (input)="onInput($event)" [disabled]="busy()"
                 [attr.aria-invalid]="error() ? true : null" [attr.aria-describedby]="error() ? 'login-error' : null" />
        </label>

        @if (error(); as e) {
          <p id="login-error" class="login-error" role="alert">
            @switch (e.kind) {
              @case ('wrong') { {{ t.auth.wrong }} }
              @case ('locked') { {{ t.auth.locked(e.minutes) }} }
              @default { {{ t.auth.connection }} }
            }
          </p>
        }

        <button type="submit" class="btn primary login-submit" [disabled]="!password() || busy()">
          {{ busy() ? t.auth.submitting : t.auth.submit }}
        </button>

        <div class="login-lang" role="group" [attr.aria-label]="t.settings.sections.language.label">
          @for (l of langs; track l.value) {
            <button type="button" class="chip" [class.on]="settings.lang() === l.value"
                    [attr.aria-pressed]="settings.lang() === l.value" (click)="settings.lang.set(l.value)">{{ l.label }}</button>
          }
        </div>
      </form>
    </div>
  `,
})
export class Login {
  protected readonly auth = inject(Auth);
  protected readonly settings = inject(SettingsStore);
  protected readonly m = inject(I18n).m;

  protected readonly password = signal('');
  protected readonly busy = signal(false);
  protected readonly error = signal<LoginError | null>(null);
  protected readonly langs: { value: Lang; label: string }[] = [
    { value: 'ja', label: '日本語' },
    { value: 'en', label: 'English' },
  ];

  private readonly input = viewChild.required<ElementRef<HTMLInputElement>>('pw');

  constructor() {
    this.auth.loadDemoHint();
  }

  protected onInput(event: Event) {
    this.password.set((event.target as HTMLInputElement).value);
  }

  protected submit(event: Event) {
    event.preventDefault();
    const password = this.password();
    if (!password || this.busy()) return;
    this.busy.set(true);
    this.error.set(null);
    this.auth.login(password).subscribe({
      // 成功すると Auth の状態が 'in' になり、App がこの画面を画面本体に切り替える
      error: (err: unknown) => {
        this.busy.set(false);
        this.error.set(loginError(err));
        this.password.set(''); // 間違えたパスワードは画面に残さない
        setTimeout(() => this.input().nativeElement.focus());
      },
    });
  }
}
