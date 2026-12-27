import { Component, inject } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { LanguagePreferenceService } from './core/language-preference.service';

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [RouterOutlet],
  template: '<router-outlet></router-outlet>'
})
export class AppComponent {
  // Started with the app: from the first screen on, switching language also tells the bank, so the
  // emails that follow are written in the language the reader chose.
  private languagePreference = inject(LanguagePreferenceService);
}
