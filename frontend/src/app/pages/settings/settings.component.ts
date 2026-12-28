import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import * as QRCode from 'qrcode';
import { AuthService, UserProfile } from '../../core/auth.service';
import { BankingService, AuditEvent } from '../../core/banking.service';
import { TranslateService } from '../../core/translate.service';
import { TranslatePipe } from '../../core/translate.pipe';
import { LocalDatePipe } from '../../core/local-format.pipe';
import { LabelPipe } from '../../core/label.pipe';
import { errorKey } from '../../core/api-error';
import { ProblemReferenceComponent } from '../../core/problem-reference.component';
import { SecurityService, OpenSession, SignInAttempt } from '../../core/security.service';
import { NoticeComponent } from '../../core/notice.component';

@Component({
  selector: 'app-settings',
  standalone: true,
  imports: [NoticeComponent, CommonModule, FormsModule, TranslatePipe, LocalDatePipe, LabelPipe, ProblemReferenceComponent],
  template: `
  <h1>{{ 'settings.title' | t }}</h1>

  <div class="panel" *ngIf="profile">
    <h2>{{ 'settings.profile' | t }}</h2>
    <p><strong>{{ profile.fullName }}</strong></p>
    <p class="muted">{{ profile.email }}</p>
    <label>{{ 'settings.language' | t }}
      <select [ngModel]="translate.lang" (ngModelChange)="translate.set($event)">
        <option value="en">English</option>
        <option value="ar">العربية</option>
      </select>
    </label>
    <p class="muted">{{ 'settings.languageHint' | t }}</p>
  </div>

  <div class="panel">
    <h2>{{ 'settings.changePassword' | t }}</h2>
    <label>{{ 'settings.currentPassword' | t }}<input type="password" [(ngModel)]="currentPassword"></label>
    <label>{{ 'settings.newPassword' | t }}<input type="password" [(ngModel)]="newPassword"></label>
    <label>{{ 'sec.confirmPassword' | t }}<input type="password" [(ngModel)]="confirmPassword"></label>
    <button (click)="changePassword()" [disabled]="!currentPassword || !newPassword || !confirmPassword">{{ 'common.submit' | t }}</button>
    <app-notice kind="success" *ngIf="pwChanged">{{ 'settings.passwordChanged' | t }}</app-notice>
    <app-notice kind="error" *ngIf="pwError">{{ pwError | t }}</app-notice>
    <app-problem-reference></app-problem-reference>
  </div>

  <div class="panel">
    <h2>{{ 'settings.twofa' | t }}</h2>
    <p>
      <span class="badge" [class.off]="!profile?.totpEnabled">
        {{ (profile?.totpEnabled ? 'settings.twofaOn' : 'settings.twofaOff') | t }}
      </span>
    </p>
    <label *ngIf="!profile?.totpEnabled">{{ 'settings.twofaPassword' | t }}
      <input type="password" [(ngModel)]="totpPassword" autocomplete="current-password"></label>
    <button *ngIf="!profile?.totpEnabled && !totpSetup" (click)="startSetup()"
      [disabled]="!totpPassword">{{ 'settings.twofaSetup' | t }}</button>
    <div *ngIf="totpSetup">
      <p class="muted">{{ 'settings.twofaScan' | t }}</p>
      <img *ngIf="qrDataUrl" [src]="qrDataUrl" alt="TOTP QR code" class="qr">
      <p class="muted small-text">{{ totpSetup.secret }}</p>
      <label>{{ 'settings.twofaCode' | t }}<input [(ngModel)]="totpCode" maxlength="6"></label>
      <button (click)="enableTotp()" [disabled]="totpCode.length !== 6 || !totpPassword">{{ 'settings.enable' | t }}</button>
    </div>
    <div *ngIf="profile?.totpEnabled">
      <label>{{ 'settings.twofaPassword' | t }}
        <input type="password" [(ngModel)]="totpPassword" autocomplete="current-password"></label>
      <label>{{ 'settings.twofaCode' | t }}<input [(ngModel)]="totpCode" maxlength="6"></label>
      <button (click)="disableTotp()" [disabled]="totpCode.length !== 6 || !totpPassword">{{ 'settings.disable' | t }}</button>
    </div>
    <app-notice kind="success" *ngIf="totpMsg">{{ totpMsg | t }}</app-notice>
    <app-notice kind="error" *ngIf="totpError">{{ totpError | t }}</app-notice>
    <app-problem-reference></app-problem-reference>
  </div>

  <!-- Added by the security/admin branch: where the customer is signed in, and what was attempted. -->
  <div class="panel">
    <h2>{{ 'sec.sessions' | t }}</h2>
    <p class="muted small-text">{{ 'sec.sessionsHint' | t }}</p>
    <table class="table sessions" *ngIf="sessions.length > 0">
      <thead><tr>
        <th>{{ 'sec.device' | t }}</th><th>{{ 'sec.location' | t }}</th>
        <th>{{ 'sec.lastSeen' | t }}</th><th></th>
      </tr></thead>
      <tbody>
        <tr *ngFor="let s of sessions">
          <td>
            {{ s.label }}
            <span class="badge" *ngIf="s.current">{{ 'sec.current' | t }}</span>
          </td>
          <td>{{ s.location || ('sec.unknownLocation' | t) }}</td>
          <td>{{ s.lastSeen | localDate:'datetime' }}</td>
          <td>
            <button *ngIf="!s.current" class="link danger" (click)="endSession(s.id)">{{ 'sec.end' | t }}</button>
          </td>
        </tr>
      </tbody>
    </table>
    <p class="muted" *ngIf="sessions.length === 0">{{ 'sec.noSessions' | t }}</p>
  </div>

  <div class="panel">
    <h2>{{ 'sec.history' | t }}</h2>
    <p class="muted small-text">{{ 'sec.historyHint' | t }}</p>
    <table class="table attempts" *ngIf="attempts.length > 0">
      <thead><tr>
        <th>{{ 'sec.when' | t }}</th><th>{{ 'sec.device' | t }}</th>
        <th>{{ 'sec.address' | t }}</th><th>{{ 'sec.result' | t }}</th>
      </tr></thead>
      <tbody>
        <tr *ngFor="let a of attempts">
          <td>{{ a.attemptedAt | localDate:'datetime' }}</td>
          <td>{{ a.deviceLabel || '—' }}</td>
          <td>{{ a.ipAddress || '—' }}</td>
          <td>
            <span class="badge" [class.off]="!a.succeeded">{{ (a.succeeded ? 'sec.succeeded' : 'sec.failed') | t }}</span>
          </td>
        </tr>
      </tbody>
    </table>
    <p class="muted" *ngIf="attempts.length === 0">{{ 'sec.noAttempts' | t }}</p>
    <button class="link danger" (click)="endOtherSessions()">{{ 'sec.notMe' | t }}</button>
    <app-notice kind="success" *ngIf="sessionsMsg">{{ sessionsMsg | t }}</app-notice>
  </div>

  <div class="panel">
    <h2>{{ 'settings.activity' | t }}</h2>
    <table class="table" *ngIf="events.length > 0">
      <thead><tr><th>{{ 'admin.when' | t }}</th><th>{{ 'admin.event' | t }}</th><th>{{ 'admin.ip' | t }}</th></tr></thead>
      <tbody>
        <tr *ngFor="let e of events">
          <td>{{ e.occurredAt | localDate:'datetime' }}</td>
          <td>{{ e.eventType | label:'audit' }}</td>
          <td>{{ e.ipAddress || '—' }}</td>
        </tr>
      </tbody>
    </table>
    <p class="muted" *ngIf="events.length === 0">{{ 'common.none' | t }}</p>
  </div>`
})
export class SettingsComponent implements OnInit {
  private auth = inject(AuthService);
  private banking = inject(BankingService);
  private security = inject(SecurityService);
  translate = inject(TranslateService);

  profile: UserProfile | null = null;
  currentPassword = '';
  newPassword = '';
  confirmPassword = '';
  pwChanged = false;
  pwError = '';
  totpSetup: { secret: string; otpAuthUrl: string } | null = null;
  qrDataUrl = '';
  totpCode = '';
  totpPassword = '';
  totpMsg = '';
  totpError = '';
  events: AuditEvent[] = [];
  sessions: OpenSession[] = [];
  attempts: SignInAttempt[] = [];
  sessionsMsg = '';

  ngOnInit() {
    this.refreshProfile();
    this.banking.myAuditEvents().subscribe(e => this.events = e.slice(0, 20));
    this.loadSessions();
    this.security.attempts(0, 20).subscribe(page => this.attempts = page.content);
  }

  loadSessions() {
    this.security.sessions().subscribe(list => this.sessions = list);
  }

  endSession(sessionId: number) {
    this.security.endSession(sessionId).subscribe(() => this.loadSessions());
  }

  /** The button behind "this was not me": every other device is signed out at once. */
  endOtherSessions() {
    this.sessionsMsg = '';
    this.security.endOtherSessions().subscribe({
      next: () => { this.sessionsMsg = 'sec.endedOthers'; this.loadSessions(); },
      error: () => { this.sessionsMsg = ''; }
    });
  }

  refreshProfile() {
    this.auth.loadProfile().subscribe(p => this.profile = p);
  }

  changePassword() {
    this.pwChanged = false;
    this.pwError = '';
    if (this.newPassword !== this.confirmPassword) {
      this.pwError = 'sec.mismatch';
      return;
    }
    this.security.changePassword(this.currentPassword, this.newPassword, this.confirmPassword).subscribe({
      next: () => {
        this.pwChanged = true;
        this.currentPassword = '';
        this.newPassword = '';
        this.confirmPassword = '';
        this.loadSessions();
      },
      error: e => this.pwError = errorKey(e)
    });
  }

  startSetup() {
    this.totpError = '';
    this.banking.totpSetup(this.totpPassword).subscribe(setup => {
      this.totpSetup = setup;
      QRCode.toDataURL(setup.otpAuthUrl, { width: 220 })
        .then(url => this.qrDataUrl = url)
        .catch(() => this.qrDataUrl = '');
    });
  }

  enableTotp() {
    this.totpError = '';
    this.totpMsg = '';
    this.banking.totpEnable(this.totpCode, this.totpPassword).subscribe({
      next: () => {
        this.totpMsg = 'settings.twofaEnabled';
        this.totpSetup = null;
        this.qrDataUrl = '';
        this.totpCode = '';
        this.totpPassword = '';
        this.refreshProfile();
      },
      error: e => this.totpError = errorKey(e)
    });
  }

  disableTotp() {
    this.totpError = '';
    this.totpMsg = '';
    this.banking.totpDisable(this.totpCode, this.totpPassword).subscribe({
      next: () => {
        this.totpMsg = 'settings.twofaDisabled';
        this.totpCode = '';
        this.totpPassword = '';
        this.refreshProfile();
      },
      error: e => this.totpError = errorKey(e)
    });
  }
}
