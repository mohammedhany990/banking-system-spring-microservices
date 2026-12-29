import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { BankingService, AppNotification } from '../../core/banking.service';
import { TranslatePipe } from '../../core/translate.pipe';
import { TranslateService } from '../../core/translate.service';
import { LocalDatePipe } from '../../core/local-format.pipe';
import { NoticeComponent } from '../../core/notice.component';

@Component({
  selector: 'app-notifications',
  standalone: true,
  imports: [NoticeComponent, CommonModule, TranslatePipe, LocalDatePipe],
  template: `
  <h1>{{ 'notifications.title' | t }}</h1>
  <app-notice kind="error" *ngIf="loadFailed">
    {{ 'notifications.loadFailed' | t }}
    <button class="link" (click)="load()">{{ 'common.retry' | t }}</button>
  </app-notice>
  <div class="panel" *ngIf="notifications.length > 0">
    <div class="row-between">
      <span class="muted">{{ unreadLabel() }}</span>
      <button class="link" *ngIf="unread > 0" (click)="markAllRead()">{{ 'notifications.markAllRead' | t }}</button>
    </div>
  </div>
  <div class="panel notif" *ngFor="let n of notifications" [class.unread]="!n.read">
    <div class="row-between">
      <div>
        <strong>{{ title(n) }}</strong>
        <div class="muted small-text">{{ n.createdAt | localDate:'datetime' }}</div>
        <p>{{ body(n) }}</p>
        <p class="neg small-text" *ngIf="reasonLine(n)">{{ noteLabel(n) | t }}: {{ reasonLine(n) }}</p>
      </div>
      <button class="link" *ngIf="!n.read" (click)="markRead(n.id)">{{ 'notifications.markRead' | t }}</button>
    </div>
  </div>
  <app-notice kind="error" *ngIf="markAllFailed">
    {{ 'notifications.markAllFailed' | t }}
    <button class="link" (click)="markAllRead()">{{ 'common.retry' | t }}</button>
  </app-notice>
  <app-notice kind="error" *ngIf="markReadFailed">{{ 'notifications.markReadFailed' | t }}</app-notice>
  <p class="muted" *ngIf="notifications.length === 0 && !loadFailed">{{ 'notifications.empty' | t }}</p>`
})
export class NotificationsComponent implements OnInit {
  private banking = inject(BankingService);
  private translate = inject(TranslateService);

  notifications: AppNotification[] = [];
  unread = 0;
  markReadFailed = false;
  markAllFailed = false;
  loadFailed = false;

  ngOnInit() {
    this.load();
  }

  /**
   * A failed read is not an empty inbox: the page says the request failed and offers to try
   * again, rather than telling the customer they are all caught up when nothing was read.
   */
  load() {
    this.loadFailed = false;
    this.banking.notifications().subscribe({
      next: n => {
        this.notifications = n;
        this.unread = n.filter(item => !item.read).length;
      },
      error: () => {
        this.notifications = [];
        this.unread = 0;
        this.loadFailed = true;
      }
    });
  }

  markAllRead() {
    this.markAllFailed = false;
    this.banking.markAllNotificationsRead().subscribe({
      next: () => this.load(),
      error: () => this.markAllFailed = true
    });
  }

  markRead(id: string) {
    this.banking.markNotificationRead(id).subscribe({
      next: () => {
        this.markReadFailed = false;
        this.load();
      },
      error: () => this.markReadFailed = true
    });
  }

  /**
   * The notification service stores an English title and body. The page shows the
   * text that belongs to the notification's type in the reader's language, and only
   * falls back to the stored text for a type nobody has translated yet.
   */
  title(n: AppNotification): string {
    return this.localized(n, 'title');
  }

  body(n: AppNotification): string {
    return this.localized(n, 'body');
  }

  /**
   * Why the payment behind the notice failed, in the reader's language. The server sends the
   * same stable code every other answer uses, and the screen owns the sentence.
   */
  /**
   * Whether the line under the sentence is the bank's reason code or a note the operator typed. A
   * note is his words, so the label says whose they are; a code is the bank's, and is translated.
   */
  noteLabel(n: AppNotification): string {
    const words = n.params && n.params['reason'] ? String(n.params['reason']).trim() : '';
    return words ? 'notifications.operatorNote' : 'notifications.reason';
  }

  /** The unread count. Arabic counts change the noun with the number, so the sentence is picked by it. */
  unreadLabel(): string {
    const n = this.unread;
    if (this.translate.lang === 'en') {
      return `${n} ${this.translate.t('notifications.unread')}`;
    }
    const key = n === 0 ? 'notifications.unread.none'
      : n === 1 ? 'notifications.unread.one'
      : n === 2 ? 'notifications.unread.two'
      : n <= 10 ? 'notifications.unread.few'
      : 'notifications.unread.many';
    return this.translate.t(key).replace('{0}', String(n));
  }

  /**
   * The reason on a notice, on its own line. It is a different voice from the bank's sentence - the
   * operator wrote it - so it never runs on from the sentence in the same paragraph.
   */
  reasonLine(n: AppNotification): string {
    const words = n.params && n.params['reason'] ? String(n.params['reason']).trim() : '';
    return words || this.reason(n);
  }

  reason(n: AppNotification): string {
    const code = n.reasonCode;
    if (!code) {
      return '';
    }
    const key = `error.${code.toLowerCase()}`;
    const text = this.translate.t(key);
    return text === key ? '' : text;
  }

  private localized(n: AppNotification, field: 'title' | 'body'): string {
    const key = `notif.${(n.type || 'GENERAL').toLowerCase()}.${field}`;
    const text = this.translate.t(key);
    if (text !== key) {
      return this.fill(text, n.params);
    }
    return field === 'title' ? n.title : n.message;
  }

  /**
   * The facts the sentence is written around: {amount}, {account}, {destination}. A notice written
   * before the server kept its facts has none, and its stored sentence is shown instead.
   */
  private fill(sentence: string, params?: Record<string, string> | null): string {
    if (!params) {
      return sentence;
    }
    // A value that is one of the bank's own names is shown in the reader's language: an account
    // type arrives as CURRENT and the sentence says "current account" or "حساب جاري". The
    // operator's own words, such as a freeze reason, are never translated and pass through.
    const named = { ...params };
    const accountType = named['accountType'];
    if (accountType) {
      const key = `accountType.${accountType.toLowerCase()}`;
      const text = this.translate.t(key);
      if (text !== key) {
        named['accountType'] = text;
      }
    }
    return sentence.replace(/\{(\w+)\}/g, (whole, name: string) => named[name] ?? whole);
  }
}
