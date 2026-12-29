import { Component, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { TranslatePipe } from '../../core/translate.pipe';
import { TranslateService } from '../../core/translate.service';
import { NoticeComponent } from '../../core/notice.component';

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [NoticeComponent, CommonModule, FormsModule, RouterLink, TranslatePipe],
  template: `
  <div class="auth-page">
    <div class="auth-showcase">
      <div class="auth-logo-row">
        <span class="logo-mark" aria-hidden="true">
          <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="#fff" stroke-width="3" stroke-linecap="round"><path d="M5 4v16M19 4v16M5 12h14"/></svg>
        </span>
        <span class="auth-wordmark">Hany Bank</span>
      </div>
      <h1 class="auth-headline">{{ 'auth.login.heroTitle' | t }}</h1>
      <p class="auth-tagline">{{ 'auth.login.heroTagline' | t }}</p>
      <ul class="auth-features">
        <li><span class="tick" aria-hidden="true"><svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="#fff" stroke-width="3.2" stroke-linecap="round" stroke-linejoin="round"><path d="m4.5 12.5 5 5 10-11"/></svg></span>{{ 'auth.login.featureTransfers' | t }}</li>
        <li><span class="tick" aria-hidden="true"><svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="#fff" stroke-width="3.2" stroke-linecap="round" stroke-linejoin="round"><path d="m4.5 12.5 5 5 10-11"/></svg></span>{{ 'auth.login.featureCards' | t }}</li>
        <li><span class="tick" aria-hidden="true"><svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="#fff" stroke-width="3.2" stroke-linecap="round" stroke-linejoin="round"><path d="m4.5 12.5 5 5 10-11"/></svg></span>{{ 'auth.login.featureSecurity' | t }}</li>
      </ul>
      <div class="auth-language">
        <button type="button" class="lang-btn" (click)="translate.toggle()">{{ translate.lang === 'en' ? 'العربية' : 'English' }}</button>
      </div>
    </div>
    <div class="auth-side">
      <div class="auth-card">
        <h1>{{ 'auth.login.title' | t }}</h1>
        <p class="muted">{{ 'auth.login.subtitle' | t }}</p>
        <form (ngSubmit)="submit()">
          <label>{{ 'auth.email' | t }}
            <input [(ngModel)]="email" name="email" type="email" required autocomplete="email">
          </label>
          <label>{{ 'auth.password' | t }}
            <input [(ngModel)]="password" name="password" type="password" required autocomplete="current-password">
          </label>
          <label *ngIf="needsTotp">{{ 'auth.login.totp' | t }}
            <input [(ngModel)]="totpCode" name="totpCode" inputmode="numeric" maxlength="6" placeholder="000000" autocomplete="one-time-code">
          </label>
          <app-notice kind="info" *ngIf="needsTotp && !errorKey">{{ 'auth.login.totpHint' | t }}</app-notice>
          <app-notice kind="error" *ngIf="errorKey">{{ errorKey | t }}</app-notice>
          <p class="muted center" *ngIf="confirmEmailWith">
            <a [routerLink]="['/verify-email']" [queryParams]="{ email: confirmEmailWith }">{{ 'auth.login.confirmEmail' | t }}</a>
          </p>
          <button type="submit" [disabled]="loading">{{ loading ? ('auth.login.loading' | t) : ('auth.login.submit' | t) }}</button>
        </form>
        <p class="muted center"><a routerLink="/forgot-password">{{ 'auth.forgotPassword' | t }}</a></p>
        <p class="muted center">{{ 'auth.login.noAccount' | t }} <a routerLink="/register">{{ 'auth.login.createAccount' | t }}</a></p>
      </div>
    </div>
  </div>`
})
export class LoginComponent {
  private auth = inject(AuthService);
  private router = inject(Router);
  translate = inject(TranslateService);

  email = '';
  password = '';
  totpCode = '';
  needsTotp = false;
  loading = false;
  errorKey = '';
  confirmEmailWith = '';

  submit() {
    this.loading = true;
    this.errorKey = '';
    this.auth.login(this.email, this.password, this.totpCode || undefined).subscribe({
      next: session => this.router.navigate([session.world === 'OPERATOR' ? '/admin' : '/']),
      error: err => {
        this.loading = false;
        // The API answers with a stable code; the message is an English fallback for logs.
        const code = err?.error?.code || '';
        if (code === 'TOTP_REQUIRED') {
          this.needsTotp = true;
          this.errorKey = '';
        } else if (code === 'TOTP_INVALID') {
          this.errorKey = 'auth.login.totpError';
        } else if (code === 'TOTP_REUSED') {
          this.errorKey = 'auth.login.totpReused';
        } else if (code === 'TOTP_LOCKED') {
          this.errorKey = 'auth.login.totpLocked';
        } else if (code === 'ACCOUNT_LOCKED') {
          this.errorKey = 'auth.login.locked';
        } else if (code === 'NETWORK_THROTTLED' || code === 'TOO_MANY_REQUESTS') {
          this.errorKey = 'auth.login.networkThrottled';
        } else if (code === 'EMAIL_NOT_VERIFIED') {
          this.errorKey = 'auth.login.notVerified';
          this.confirmEmailWith = this.email;
        } else if (code === 'INVALID_CREDENTIALS') {
          this.errorKey = 'auth.login.credentialsError';
        } else {
          this.errorKey = 'auth.login.error';
        }
      }
    });
  }
}
