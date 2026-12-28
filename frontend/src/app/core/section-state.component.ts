import { Component, EventEmitter, Input, Output } from '@angular/core';
import { CommonModule } from '@angular/common';
import { TranslatePipe } from './translate.pipe';

export type SectionState = 'loading' | 'ready' | 'empty' | 'failed';

/**
 * What a data section shows when it has no rows to show: the same card the rows would have been
 * in, holding one quiet line and, when the call failed, a way to ask again. A section that could
 * not load says so in its own place; it never takes the page with it and never paints a banner
 * across a page whose other sections answered.
 */
@Component({
  selector: 'app-section-state',
  standalone: true,
  imports: [CommonModule, TranslatePipe],
  template: `
    <div class="panel section-state" *ngIf="state !== 'ready'">
      <span class="muted" role="status">
        <span *ngIf="state === 'loading'">{{ 'section.loading' | t }}</span>
        <span *ngIf="state === 'failed'">{{ message | t }}</span>
        <span *ngIf="state === 'empty'">{{ empty | t }}</span>
      </span>
      <button *ngIf="state === 'failed'" type="button" class="link" (click)="retry.emit()">
        {{ 'section.retry' | t }}
      </button>
    </div>`,
  styles: [`
    .section-state { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; }
    .section-state .link { width: auto; }
  `]
})
export class SectionStateComponent {
  @Input() state: SectionState = 'loading';
  @Input() message = 'section.failed';
  @Input() empty = 'common.none';
  @Output() retry = new EventEmitter<void>();
}
