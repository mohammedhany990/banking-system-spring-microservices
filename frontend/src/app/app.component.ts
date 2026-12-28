import { Component, inject } from '@angular/core';
import { NavigationStart, Router, RouterOutlet } from '@angular/router';
import { LanguagePreferenceService } from './core/language-preference.service';
import { ProblemReference } from './core/trace.interceptor';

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
  private problems = inject(ProblemReference);

  constructor(router: Router) {
    // A reference belongs to the screen the failure happened on. Carrying it onto the next page
    // showed a reference on pages where nothing had failed, which reads as a fault that is not there.
    router.events.subscribe(event => {
      if (event instanceof NavigationStart) {
        this.problems.clear();
      }
    });
  }
}
