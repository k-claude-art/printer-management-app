import { Component, inject } from '@angular/core';
import { Auth } from './auth/auth';
import { Login } from './auth/login';
import { I18n } from './i18n';
import { Shell } from './shell';

/**
 * 起動時にサーバーへログイン状態を確認し、ログイン済みなら画面本体（Shell）、未ログインならログイン画面を出す。
 * Shell はログイン中だけ作られるので、ログイン前にデータの API を呼ぶことはない。
 */
@Component({
  imports: [Shell, Login],
  selector: 'app-root',
  templateUrl: './app.html',
})
export class App {
  protected readonly auth = inject(Auth);
  protected readonly m = inject(I18n).m;

  constructor() {
    this.auth.check();
  }
}
