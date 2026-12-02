import { provideHttpClient, withFetch, withInterceptors } from '@angular/common/http';
import { ApplicationConfig, provideBrowserGlobalErrorListeners } from '@angular/core';
import { TitleStrategy, provideRouter, withComponentInputBinding } from '@angular/router';
import { authInterceptor } from './auth/auth';
import { I18nTitleStrategy } from './i18n';
import { routes } from './app.routes';

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideRouter(routes, withComponentInputBinding()),
    // CSRF 対策：Angular は XSRF-TOKEN Cookie の値を X-XSRF-TOKEN ヘッダーに入れて送る（POST などで自動）
    provideHttpClient(withFetch(), withInterceptors([authInterceptor])),
    // タブのタイトルを今の言語で出す（ルートの title は i18n.ts の titles のキー）
    { provide: TitleStrategy, useClass: I18nTitleStrategy },
  ],
};
