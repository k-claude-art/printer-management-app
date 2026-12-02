import { Component, inject } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { PrinterApi } from './api/printer-api';
import { SummaryStore } from './api/summary-store';
import { Auth } from './auth/auth';
import { I18n } from './i18n';
import { SettingsDialog } from './settings/settings-dialog';

/**
 * ログイン後の画面本体（サイドバー・各画面）。
 * SummaryStore はここで作るので、ログアウトするとこの画面と一緒に破棄され、定期的な取得も止まる。
 */
@Component({
  imports: [RouterOutlet, RouterLink, RouterLinkActive, SettingsDialog],
  selector: 'app-shell',
  templateUrl: './shell.html',
  providers: [SummaryStore],
})
export class Shell {
  private readonly api = inject(PrinterApi);
  protected readonly auth = inject(Auth);
  protected readonly store = inject(SummaryStore);
  protected readonly m = inject(I18n).m;

  protected toggle() {
    const req = this.store.summary()?.running ? this.api.stopSimulation() : this.api.startSimulation();
    req.subscribe(() => this.store.reload());
  }
}
