import { Component, inject } from '@angular/core';
import { AsyncPipe, NgIf } from '@angular/common';
import { ProblemReference } from './trace.interceptor';
import { TranslatePipe } from './translate.pipe';

/**
 * The one line a person can quote when something goes wrong: the trace id of the call that
 * failed. Support reads it, greps it across the service logs, and sees the whole request.
 */
@Component({
  selector: 'app-problem-reference',
  standalone: true,
  imports: [NgIf, AsyncPipe, TranslatePipe],
  template: `
    <p class="muted small-text" *ngIf="problem.id$ | async as id">
      {{ 'error.reference' | t }}: <span class="num">{{ id }}</span>
    </p>`
})
export class ProblemReferenceComponent {
  problem = inject(ProblemReference);
}
