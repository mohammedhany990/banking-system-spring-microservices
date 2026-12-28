import { Component, ElementRef, HostBinding, Input, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { TranslatePipe } from './translate.pipe';

export type NoticeKind = 'success' | 'error' | 'info';

/** How far, in pixels, a notice has to be thrown before it counts as dismissed. */
const MIN_THROW = 40;
const MAX_THROW = 96;
/** A press that moves less than this is a tap, not a throw. */
const TAP_SLOP = 8;
/** A click arriving this soon after a throw belongs to the throw, not to what is underneath. */
const SWALLOW_CLICK_MS = 400;
/** Matches the slide-out transition in styles.css. */
const EXIT_MS = 200;

@Component({
  selector: 'app-notice',
  standalone: true,
  imports: [CommonModule, TranslatePipe],
  template: `
    <div class="notice" *ngIf="!dismissed"
         [class.success]="kind === 'success'"
         [class.error]="kind === 'error'"
         [class.info]="kind === 'info'"
         [class.dragging]="dragging"
         [class.settling]="settling"
         [style.transform]="shift"
         [style.opacity]="fade"
         [attr.role]="kind === 'error' ? 'alert' : 'status'"
         (pointerdown)="grab($event)"
         (pointermove)="track($event)"
         (pointerup)="release($event)"
         (pointercancel)="abort($event)"
         (click)="swallowClick($event)">
      <div class="notice-text"><ng-content></ng-content></div>
      <button type="button" class="notice-close" (click)="dismiss()" [attr.aria-label]="'common.dismiss' | t">
        <svg viewBox="0 0 20 20" aria-hidden="true" focusable="false"><path d="M5.5 5.5l9 9M14.5 5.5l-9 9"/></svg>
      </button>
    </div>
  `,
})
export class NoticeComponent {
  @Input() kind: NoticeKind = 'info';

  /** Hides the host itself once the notice is gone, so nothing of it is left in the layout. */
  @HostBinding('class.dismissed') dismissed = false;
  dragging = false;
  settling = false;

  private offset = 0;
  private startX = 0;
  private startY = 0;
  private pointer: number | null = null;
  private horizontal = false;
  private swipedAt = 0;
  private box: HTMLElement | null = null;
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);

  get shift(): string {
    return this.offset === 0 ? 'none' : `translateX(${this.offset}px)`;
  }

  get fade(): number {
    return this.settling ? 0 : 1;
  }

  grab(event: PointerEvent): void {
    if (event.pointerType === 'mouse' && event.button !== 0) { return; }
    this.box = event.currentTarget as HTMLElement;
    this.pointer = event.pointerId;
    this.startX = event.clientX;
    this.startY = event.clientY;
    this.offset = 0;
    this.horizontal = false;
    this.dragging = true;
    this.settling = false;
  }

  track(event: PointerEvent): void {
    if (!this.dragging || event.pointerId !== this.pointer) { return; }
    const dx = event.clientX - this.startX;
    const dy = event.clientY - this.startY;
    if (!this.horizontal) {
      if (Math.abs(dx) < TAP_SLOP) { return; }
      if (Math.abs(dx) <= Math.abs(dy)) {
        // The finger is going up or down the page: leave the notice where it is.
        this.reset();
        return;
      }
      this.horizontal = true;
      // Capture only once the gesture is a throw. Capturing on press would make the browser
      // retarget the click to this element, and the X would stop being a button.
      try {
        this.box?.setPointerCapture(event.pointerId);
      } catch {
        // A synthetic pointer event has nothing to capture; the handlers still see the moves.
      }
    }
    this.offset = dx;
    if (event.cancelable) { event.preventDefault(); }
  }

  release(event: PointerEvent): void {
    if (!this.dragging || event.pointerId !== this.pointer) { return; }
    const thrown = this.horizontal && Math.abs(this.offset) >= this.throwLimit();
    this.dragging = false;
    this.pointer = null;
    if (!thrown) {
      this.reset();
      return;
    }
    this.swipedAt = Date.now();
    this.settling = true;
    const away = this.offset < 0 ? -1 : 1;
    this.offset = away * (this.width() + 80);
    setTimeout(() => { this.dismissed = true; }, EXIT_MS);
  }

  abort(event: PointerEvent): void {
    if (event.pointerId !== this.pointer) { return; }
    this.reset();
  }

  dismiss(): void {
    this.dismissed = true;
  }

  swallowClick(event: MouseEvent): void {
    if (Date.now() - this.swipedAt < SWALLOW_CLICK_MS) {
      event.stopPropagation();
      event.preventDefault();
    }
  }

  private throwLimit(): number {
    return Math.max(MIN_THROW, Math.min(MAX_THROW, this.width() * 0.35));
  }

  private width(): number {
    return this.box?.offsetWidth || (this.host.nativeElement as HTMLElement).offsetWidth || 320;
  }

  private reset(): void {
    this.dragging = false;
    this.pointer = null;
    this.horizontal = false;
    this.offset = 0;
  }
}
