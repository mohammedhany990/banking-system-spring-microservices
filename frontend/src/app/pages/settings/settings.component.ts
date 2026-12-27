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

@Component({
  selector: 'app-settings',
  standalone: true,
  imports: [CommonModule, FormsModule, TranslatePipe, LocalDatePipe, LabelPipe, ProblemReferenceComponent],
  template: `
  <h1>{{ 'settings.title' | t }}</h1>

  <div class="panel" *ngIf="profile">
    <h2>{{ 'settings.profile' | t }}</h2>
    <p><strong>{{ profile.fullName }}</strong> <span class="muted">({{ '@' + profile.username }})</span></p>
    <p class="muted">{{ profile.email }}</p>
    <label>{{ 'settings.language' | t }}
      <select [ngModel]="translate.lang" (ngModelChange)="translate.set($event)">
        <option value="en">English</option>
        <option value="ar">العربية</option>
      </select>
    </label>
  </div>

  <div class="panel">
    <h2>{{ 'settings.changePassword' | t }}</h2>
    <label>{{ 'settings.currentPassword' | t }}<input type="password" [(ngModel)]="currentPassword"></label>
    <label>{{ 'settings.newPassword' | t }}<input type="password" [(ngModel)]="newPassword"></label>
    <button (click)="changePassword()" [disabled]="!currentPassword || !newPassword">{{ 'common.submit' | t }}</button>
    <div class="success" *ngIf="pwChanged">{{ 'settings.passwordChanged' | t }}</div>
    <div class="error" *ngIf="pwError">{{ pwError | t }}</div>
    <app-problem-reference></app-problem-reference>
  </div>

  <div class="panel">
    <h2>{{ 'settings.twofa' | t }}</h2>
    <p>
      <span class="badge" [class.off]="!profile?.totpEnabled">
        {{ (profile?.totpEnabled ? 'settings.twofaOn' : 'settings.twofaOff') | t }}
      </span>
    </p>
    <button *ngIf="!profile?.totpEnabled && !totpSetup" (click)="startSetup()">{{ 'settings.twofaSetup' | t }}</button>
    <div *ngIf="totpSetup">
      <p class="muted">{{ 'settings.twofaScan' | t }}</p>
      <img *ngIf="qrDataUrl" [src]="qrDataUrl" alt="TOTP QR code" class="qr">
      <p class="muted small-text">{{ totpSetup.secret }}</p>
      <label>{{ 'settings.twofaCode' | t }}<input [(ngModel)]="totpCode" maxlength="6"></label>
      <button (click)="enableTotp()" [disabled]="totpCode.length !== 6">{{ 'settings.enable' | t }}</button>
    </div>
    <div *ngIf="profile?.totpEnabled">
      <label>{{ 'settings.twofaCode' | t }}<input [(ngModel)]="totpCode" maxlength="6"></label>
      <button (click)="disableTotp()" [disabled]="totpCode.length !== 6">{{ 'settings.disable' | t }}</button>
    </div>
    <div class="success" *ngIf="totpMsg">{{ totpMsg | t }}</div>
    <div class="error" *ngIf="totpError">{{ totpError | t }}</div>
    <app-problem-reference></app-problem-reference>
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
  translate = inject(TranslateService);

  profile: UserProfile | null = null;
  currentPassword = '';
  newPassword = '';
  pwChanged = false;
  pwError = '';
  totpSetup: { secret: string; otpAuthUrl: string } | null = null;
  qrDataUrl = '';
  totpCode = '';
  totpMsg = '';
  totpError = '';
  events: AuditEvent[] = [];

  ngOnInit() {
    this.refreshProfile();
    this.banking.myAuditEvents().subscribe(e => this.events = e.slice(0, 20));
  }

  refreshProfile() {
    this.auth.loadProfile().subscribe(p => this.profile = p);
  }

  changePassword() {
    this.pwChanged = false;
    this.pwError = '';
    this.banking.changePassword(this.currentPassword, this.newPassword).subscribe({
      next: () => {
        this.pwChanged = true;
        this.currentPassword = '';
        this.newPassword = '';
      },
      error: e => this.pwError = errorKey(e)
    });
  }

  startSetup() {
    this.totpError = '';
    this.banking.totpSetup().subscribe(setup => {
      this.totpSetup = setup;
      QRCode.toDataURL(setup.otpAuthUrl, { width: 220 })
        .then(url => this.qrDataUrl = url)
        .catch(() => this.qrDataUrl = '');
    });
  }

  enableTotp() {
    this.totpError = '';
    this.totpMsg = '';
    this.banking.totpEnable(this.totpCode).subscribe({
      next: () => {
        this.totpMsg = 'settings.twofaEnabled';
        this.totpSetup = null;
        this.qrDataUrl = '';
        this.totpCode = '';
        this.refreshProfile();
      },
      error: e => this.totpError = errorKey(e)
    });
  }

  disableTotp() {
    this.totpError = '';
    this.totpMsg = '';
    this.banking.totpDisable(this.totpCode).subscribe({
      next: () => {
        this.totpMsg = 'settings.twofaDisabled';
        this.totpCode = '';
        this.refreshProfile();
      },
      error: e => this.totpError = errorKey(e)
    });
  }
}
