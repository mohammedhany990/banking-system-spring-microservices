import { Component, EventEmitter, Input, Output } from '@angular/core';

/**
 * A date box that shows dd/mm/yyyy whatever the browser's own locale says, and hands the page the
 * ISO day it stands for.
 *
 * A native date input follows the browser, not the page: on an Egyptian desk whose browser is set
 * to English it reads month first, so a customer typing 03/12/2026 means December and the bank
 * reads March. The text box below takes the day first, in the order the page writes its dates, and
 * refuses anything that is not a real day.
 */
@Component({
  selector: 'app-date-field',
  standalone: true,
  template: `
    <input type="text" inputmode="numeric" autocomplete="off"
           [placeholder]="placeholder" [value]="text" (change)="commit($event)"
           [attr.aria-label]="placeholder">
  `
})
export class DateFieldComponent {
  /** The day as the API takes it: yyyy-mm-dd, or empty. */
  @Input() value = '';
  @Input() placeholder = 'dd/mm/yyyy';
  @Output() valueChange = new EventEmitter<string>();

  get text(): string {
    const iso = DateFieldComponent.parts(this.value);
    return iso ? `${iso.d}/${iso.m}/${iso.y}` : '';
  }

  commit(event: Event): void {
    const input = event.target as HTMLInputElement;
    const iso = DateFieldComponent.parse(input.value);
    if (!input.value.trim()) {
      input.value = '';
      this.valueChange.emit('');
      return;
    }
    if (!iso) {
      input.value = this.text;
      return;
    }
    input.value = iso.d + '/' + iso.m + '/' + iso.y;
    this.valueChange.emit(`${iso.y}-${iso.m}-${iso.d}`);
  }

  /** dd/mm/yyyy, d/m/yyyy, dd-mm-yyyy, dd.mm.yyyy or the ISO form; null when it is not a real day. */
  static parse(raw: string): { y: string; m: string; d: string } | null {
    const text = raw.trim();
    let y: string, m: string, d: string;
    const iso = /^(\d{4})-(\d{1,2})-(\d{1,2})$/.exec(text);
    if (iso) {
      [, y, m, d] = iso;
    } else {
      const dayFirst = /^(\d{1,2})[/\-.](\d{1,2})[/\-.](\d{4})$/.exec(text);
      if (!dayFirst) {
        return null;
      }
      [, d, m, y] = dayFirst;
    }
    const year = Number(y), month = Number(m), day = Number(d);
    if (month < 1 || month > 12 || day < 1 || day > 31) {
      return null;
    }
    const probe = new Date(Date.UTC(year, month - 1, day));
    if (probe.getUTCFullYear() !== year || probe.getUTCMonth() !== month - 1 || probe.getUTCDate() !== day) {
      return null;
    }
    return { y: String(year).padStart(4, '0'), m: String(month).padStart(2, '0'), d: String(day).padStart(2, '0') };
  }

  private static parts(value: string): { y: string; m: string; d: string } | null {
    const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(value || '');
    return m ? { y: m[1], m: m[2], d: m[3] } : null;
  }
}
