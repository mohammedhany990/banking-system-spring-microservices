import { Component, inject } from '@angular/core';
import { AsyncPipe, NgIf } from '@angular/common';
import { ProblemReference, problemReference } from './trace.interceptor';
import { TranslatePipe } from './translate.pipe';

/**
 * The one line a person can quote when something goes wrong: a reference built from the trace id
 * of the call that failed. Support turns it back into the trace id and greps it across the service
 * logs, and sees the whole request.
 */
@Component({
  selector: 'app-problem-reference',
  standalone: true,
  imports: [NgIf, AsyncPipe, TranslatePipe],
  template: `
    <p class="muted small-text" *ngIf="problem.problem$ | async as current">
      {{ 'error.reference' | t }}: <span class="num">{{ reference(current) }}</span>
    </p>`
})
export class ProblemReferenceComponent {
  problem = inject(ProblemReference);

  reference = problemReference;
}
