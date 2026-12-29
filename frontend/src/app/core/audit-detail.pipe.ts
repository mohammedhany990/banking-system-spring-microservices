import { Pipe, PipeTransform, inject } from '@angular/core';
import { TranslateService } from './translate.service';

/**
 * The audit trail keeps its detail as the sentence the service wrote, which is English. A screen
 * in Arabic has to say the same thing in Arabic, so the sentences the bank composes are matched
 * here and read back through translation keys at render time. Anything unrecognised is shown as
 * it was stored rather than blanked.
 */
@Pipe({ name: 'auditDetail', standalone: true, pure: false })
export class AuditDetailPipe implements PipeTransform {
  private translate = inject(TranslateService);

  transform(details: string | null | undefined): string {
    const text = (details || '').trim();
    if (!text) {
      return '';
    }
    const signedIn = /^Signed in from (.+)$/i.exec(text);
    if (signedIn) {
      return `${this.translate.t('audit.detail.signedInFrom')} ${this.device(signedIn[1])}`;
    }
    const changed = /^Password changed(, (\d+) other session\(s\) signed out)?$/i.exec(text);
    if (changed) {
      const other = changed[2] ? ` · ${this.translate.t('audit.detail.otherSessions')}` : '';
      return `${this.translate.t('audit.detail.passwordChanged')}${other}`;
    }
    const fixed = FIXED.find(entry => entry.says.test(text));
    return fixed ? this.translate.t(fixed.key) : text;
  }

  private device(description: string): string {
    if (/^unknown device$/i.test(description)) {
      return this.translate.t('audit.detail.unknownDevice');
    }
    const parts = description.split(/ on /i);
    if (parts.length === 2) {
      const system = this.translate.t(`audit.device.${parts[1].toLowerCase().replace(/[^a-z0-9]/g, '')}`);
      return `${parts[0]} ${this.translate.t('audit.device.on')} ${system}`;
    }
    return description;
  }
}

const FIXED: { says: RegExp; key: string }[] = [
  { says: /^Account registered$/i, key: 'audit.detail.accountRegistered' },
  { says: /^Two-factor authentication enabled$/i, key: 'audit.detail.totpEnabled' },
  { says: /^Two-factor authentication disabled$/i, key: 'audit.detail.totpDisabled' },
  { says: /^Signed in$/i, key: 'audit.detail.signedIn' },
];
