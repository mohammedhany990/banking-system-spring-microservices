import { Pipe, PipeTransform, inject } from '@angular/core';
import { TranslateService } from './translate.service';

/**
 * Dates in the order an Egyptian reader expects: day first, then month, then year.
 * The API sends ISO timestamps, which read as machine output on a statement page.
 */
@Pipe({ name: 'localDate', standalone: true })
export class LocalDatePipe implements PipeTransform {
  transform(value: string | Date | null | undefined, style: 'date' | 'datetime' | 'monthYear' = 'date'): string {
    if (!value) {
      return '';
    }
    const date = value instanceof Date ? value : new Date(value);
    if (isNaN(date.getTime())) {
      return '';
    }
    const pad = (n: number) => String(n).padStart(2, '0');
    const day = `${pad(date.getDate())}/${pad(date.getMonth() + 1)}/${date.getFullYear()}`;
    if (style === 'monthYear') {
      return `${pad(date.getMonth() + 1)}/${date.getFullYear()}`;
    }
    if (style === 'datetime') {
      return `${day} ${pad(date.getHours())}:${pad(date.getMinutes())}`;
    }
    return day;
  }
}

/**
 * An amount always carries its currency and its thousands separators. Direction is
 * handled by CSS isolation on the element, never by characters in the text: an
 * invisible isolate copied out of a page poisons whatever field it is pasted into.
 */
@Pipe({ name: 'money', standalone: true, pure: false })
export class MoneyPipe implements PipeTransform {
  private translate = inject(TranslateService);

  transform(value: number | null | undefined, sign: '+' | '-' | '' = ''): string {
    if (value === null || value === undefined) {
      return '';
    }
    const body = Math.abs(value).toLocaleString('en-US', {
      minimumFractionDigits: 2,
      maximumFractionDigits: 2
    });
    return `${sign}${body}\u00a0${this.translate.t('common.egp')}`;
  }
}

/**
 * Account numbers and IBANs are Latin digits, and the right-to-left layout reverses
 * them unless the element that holds them is isolated (see .num in styles.css). An
 * IBAN is grouped in fours, which is how it is written everywhere.
 */
@Pipe({ name: 'acctNo', standalone: true })
export class AccountNumberPipe implements PipeTransform {
  transform(value: string | number | null | undefined, grouped = false): string {
    if (value === null || value === undefined || value === '') {
      return '';
    }
    const digits = String(value).replace(/\s+/g, '');
    return grouped ? AccountNumberPipe.inFours(digits) : digits;
  }

  /**
   * Fours from the left, which is how an IBAN is written everywhere, but never a last group of one
   * character: an orphan digit reads as a typo and, in a right-to-left line, is the character most
   * likely to be taken for the wrong end of the number. A single leftover joins the group before it.
   */
  private static inFours(digits: string): string {
    const groups = digits.match(/.{1,4}/g) ?? [];
    if (groups.length > 1 && groups[groups.length - 1].length === 1) {
      const tail = groups.pop() ?? '';
      groups[groups.length - 1] += tail;
    }
    return groups.join(' ');
  }
}
