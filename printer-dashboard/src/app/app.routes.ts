// ルートの title は i18n.ts の titles のキー。実際のタイトルは I18nTitleStrategy が言語に合わせて付ける
import { Routes } from '@angular/router';
import { Dashboard } from './pages/dashboard';
import { Errors } from './pages/errors';
import { Jobs } from './pages/jobs';
import { PrinterDetail } from './pages/printer-detail';

export const routes: Routes = [
  { path: '', component: Dashboard, title: 'dashboard' },
  { path: 'printers/:id', component: PrinterDetail, title: 'printer' },
  { path: 'jobs', component: Jobs, title: 'jobs' },
  { path: 'errors', component: Errors, title: 'errors' },
  { path: '**', redirectTo: '' },
];
