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
    <div class="auth-card">
      <div class="brand">🏦 Nile Bank</div>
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
