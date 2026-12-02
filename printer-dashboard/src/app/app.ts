import { Component, inject } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { PrinterApi } from './api/printer-api';
import { SummaryStore } from './api/summary-store';
import { I18n } from './i18n';
import { SettingsDialog } from './settings/settings-dialog';

@Component({
  imports: [RouterOutlet, RouterLink, RouterLinkActive, SettingsDialog],
  selector: 'app-root',
  templateUrl: './app.html',
})
export class App {
  private readonly api = inject(PrinterApi);
  protected readonly store = inject(SummaryStore);
  protected readonly m = inject(I18n).m;

  protected toggle() {
    const req = this.store.summary()?.running ? this.api.stopSimulation() : this.api.startSimulation();
    req.subscribe(() => this.store.reload());
  }
}
