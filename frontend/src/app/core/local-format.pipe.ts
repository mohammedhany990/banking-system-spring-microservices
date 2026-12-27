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
 * An amount always carries its currency and its thousands separators, and it is
 * isolated from the surrounding direction so that a negative sign or a currency
 * word in Arabic cannot jump to the wrong side of the number.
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
    return `\u2066${sign}${body}\u00a0${this.translate.t('common.egp')}\u2069`;
  }
}

/**
 * Account numbers and IBANs are Latin digits. Without isolation the right-to-left
 * layout reverses their groups, so the same account reads differently on each screen.
 * An IBAN is grouped in fours, which is how it is written everywhere.
 */
@Pipe({ name: 'acctNo', standalone: true })
export class AccountNumberPipe implements PipeTransform {
  transform(value: string | null | undefined, grouped = false): string {
    if (!value) {
      return '';
    }
    const digits = value.replace(/\s+/g, '');
    const text = grouped ? (digits.match(/.{1,4}/g) ?? []).join(' ') : digits;
    return `\u2066${text}\u2069`;
  }
}
