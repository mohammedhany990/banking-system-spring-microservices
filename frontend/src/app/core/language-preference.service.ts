import { Injectable, inject } from '@angular/core';
import { skip } from 'rxjs';
import { AuthService } from './auth.service';
import { TranslateService } from './translate.service';

/**
 * Keeps the bank's record of the reader's language in step with the app's. Switch to Arabic and
 * the next email the bank sends is written in Arabic.
 *
 * Only a change is sent, never the language the app happened to open in, and a failed save is
 * ignored: the reader keeps the app in the language they picked either way.
 */
@Injectable({ providedIn: 'root' })
export class LanguagePreferenceService {
  private auth = inject(AuthService);
  private translate = inject(TranslateService);

  constructor() {
    this.translate.lang$.pipe(skip(1)).subscribe(lang => {
      if (!this.auth.isLoggedIn) {
        return;
      }
      this.auth.saveLanguagePreference(lang).subscribe({ error: () => {} });
    });
  }
}
