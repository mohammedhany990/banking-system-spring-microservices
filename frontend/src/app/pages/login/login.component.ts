import { Component, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  template: `
  <div class="auth-page">
    <div class="auth-showcase">
      <div class="auth-logo-row">
        <span class="logo-mark" aria-hidden="true">
          <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="#fff" stroke-width="3" stroke-linecap="round"><path d="M5 4v16M19 4v16M5 12h14"/></svg>
        </span>
        <span class="auth-wordmark">Hany Bank</span>
      </div>
      <h1 class="auth-headline">Banking that feels effortless.</h1>
      <p class="auth-tagline">Accounts, transfers, cards and loans in one clean dashboard. A demo platform built on Spring microservices.</p>
      <ul class="auth-features">
        <li><span class="tick" aria-hidden="true"><svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="#fff" stroke-width="3.2" stroke-linecap="round" stroke-linejoin="round"><path d="m4.5 12.5 5 5 10-11"/></svg></span>Instant transfers and bill pay</li>
        <li><span class="tick" aria-hidden="true"><svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="#fff" stroke-width="3.2" stroke-linecap="round" stroke-linejoin="round"><path d="m4.5 12.5 5 5 10-11"/></svg></span>Cards you can freeze in one tap</li>
        <li><span class="tick" aria-hidden="true"><svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="#fff" stroke-width="3.2" stroke-linecap="round" stroke-linejoin="round"><path d="m4.5 12.5 5 5 10-11"/></svg></span>Two-factor authentication built in</li>
      </ul>
    </div>
    <div class="auth-side">
      <div class="auth-card">
        <h1>Welcome back</h1>
        <p class="muted">Sign in to your account</p>
        <form (ngSubmit)="submit()">
          <label>Username
            <input [(ngModel)]="username" name="username" required autocomplete="username">
          </label>
          <label>Password
            <input [(ngModel)]="password" name="password" type="password" required autocomplete="current-password">
          </label>
          <label *ngIf="needsTotp">Authenticator code
            <input [(ngModel)]="totpCode" name="totpCode" inputmode="numeric" maxlength="6" placeholder="6-digit code">
          </label>
          <div class="info" *ngIf="needsTotp && !error">Enter the 6-digit code from your authenticator app.</div>
          <div class="error" *ngIf="error">{{ error }}</div>
          <button type="submit" [disabled]="loading">{{ loading ? 'Signing in…' : 'Sign in' }}</button>
        </form>
        <p class="muted center">No account? <a routerLink="/register">Create one</a></p>
      </div>
    </div>
  </div>`
})
export class LoginComponent {
  private auth = inject(AuthService);
  private router = inject(Router);

  username = '';
  password = '';
  totpCode = '';
  needsTotp = false;
  loading = false;
  error = '';

  submit() {
    this.loading = true;
    this.error = '';
    this.auth.login(this.username, this.password, this.totpCode || undefined).subscribe({
      next: () => this.router.navigate(['/']),
      error: err => {
        this.loading = false;
        const msg = err?.error?.message || '';
        if (msg === 'TOTP_REQUIRED') {
          this.needsTotp = true;
          this.error = '';
        } else {
          this.error = msg || 'Login failed. Check your credentials.';
        }
      }
    });
  }
}
