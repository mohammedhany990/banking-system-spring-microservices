import { Component, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../core/auth.service';
import { TranslatePipe } from '../core/translate.pipe';
import { TranslateService } from '../core/translate.service';
import { ThemeService } from '../core/theme.service';
import { NoticeComponent } from '../core/notice.component';

@Component({
  selector: 'app-operator-login',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink, TranslatePipe, NoticeComponent],
  template: `
  <div class="op-page">
    <header class="op-bar">
      <span class="mark" aria-hidden="true">
        <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="#fff" stroke-width="3" stroke-linecap="round"><path d="M5 4v16M19 4v16M5 12h14"/></svg>
      </span>
      <span class="name">Hany Bank</span>
      <span class="tag">{{ 'op.console' | t }}</span>
      <span class="spacer"></span>
      <button type="button" class="bar-btn" (click)="translate.toggle()">{{ translate.lang === 'en' ? 'العربية' : 'English' }}</button>
      <button type="button" class="bar-btn icon" (click)="theme.toggle()" [attr.aria-label]="'nav.theme' | t">
        <svg *ngIf="theme.theme === 'light'" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"><path d="M21 13A9 9 0 1 1 11 3a7 7 0 0 0 10 10z"/></svg>
        <svg *ngIf="theme.theme === 'dark'" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"><circle cx="12" cy="12" r="4"/><path d="M12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4"/></svg>
      </button>
    </header>
    <main class="op-main">
      <section class="op-card">
        <h1>{{ 'op.login.title' | t }}</h1>
        <p class="muted">{{ 'op.login.subtitle' | t }}</p>
        <form (ngSubmit)="submit()">
          <label>{{ 'auth.email' | t }}
            <input [(ngModel)]="email" name="email" type="email" required autocomplete="username">
          </label>
          <label>{{ 'auth.password' | t }}
            <input [(ngModel)]="password" name="password" type="password" required autocomplete="current-password">
          </label>
          <label *ngIf="needsTotp">{{ 'auth.login.totp' | t }}
            <input [(ngModel)]="totpCode" name="totpCode" inputmode="numeric" maxlength="6" placeholder="000000" autocomplete="one-time-code">
          </label>
          <app-notice kind="info" *ngIf="needsTotp && !errorKey">{{ 'auth.login.totpHint' | t }}</app-notice>
          <app-notice kind="error" *ngIf="errorKey">{{ errorKey | t }}</app-notice>
          <app-notice kind="error" *ngIf="notStaff">{{ 'op.login.notStaff' | t }}</app-notice>
          <button type="submit" [disabled]="loading">{{ loading ? ('op.login.loading' | t) : ('op.login.submit' | t) }}</button>
        </form>
        <p class="muted center"><a routerLink="/login">{{ 'op.login.customerSite' | t }}</a></p>
      </section>
    </main>
  </div>`,
  styles: [`
    .op-page { min-height: 100vh; display: flex; flex-direction: column; background: var(--bg); color: var(--text); }
    .op-bar { display: flex; align-items: center; gap: 10px; padding: 12px 22px; background: var(--ink); color: #fff; }
    .mark { display: inline-flex; align-items: center; justify-content: center; width: 26px; height: 26px; border-radius: 8px; background: var(--brand); }
    .name { font-weight: 700; letter-spacing: .2px; white-space: nowrap; }
    .tag { font-size: 11px; text-transform: uppercase; letter-spacing: .12em; padding: 3px 9px; border: 1px solid rgba(255, 255, 255, .35); border-radius: 999px; white-space: nowrap; }
    :host-context([dir='rtl']) .tag { letter-spacing: normal; }
    .spacer { flex: 1 1 auto; }
    .bar-btn { width: auto; flex: 0 0 auto; background: none; border: 0; box-shadow: none; color: #dce3f5; font: inherit; font-size: 14px; font-weight: 600; padding: 7px 10px; border-radius: 9px; white-space: nowrap; }
    .bar-btn:hover:not(:disabled) { background: rgba(255, 255, 255, .12); filter: none; transform: none; }
    .bar-btn.icon { display: inline-flex; align-items: center; padding: 8px; }
    .op-main { flex: 1 1 auto; display: flex; align-items: center; justify-content: center; padding: 40px 18px; }
    .op-card { width: 100%; max-width: 420px; background: var(--surface); border: 1px solid var(--border); border-radius: var(--r-lg); box-shadow: var(--shadow-lg); padding: 28px; }
    .op-card h1 { margin: 0 0 6px; font-size: 1.35rem; }
    .op-card .muted { color: var(--muted); font-size: .92rem; margin: 0 0 14px; }
    .op-card .center { text-align: center; margin: 14px 0 0; }
    @media (max-width: 520px) {
      .tag { display: none; }
      .op-bar { padding: 10px 14px; }
    }
  `]
})
export class OperatorLoginComponent {
  private auth = inject(AuthService);
  private router = inject(Router);
  translate = inject(TranslateService);
  theme = inject(ThemeService);

  email = '';
  password = '';
  totpCode = '';
  needsTotp = false;
  loading = false;
  errorKey = '';
  notStaff = false;

  submit() {
    this.loading = true;
    this.errorKey = '';
    this.notStaff = false;
    this.auth.login(this.email, this.password, this.totpCode || undefined).subscribe({
      next: session => {
        if (session.world === 'OPERATOR') {
          this.router.navigate(['/admin']);
          return;
        }
        this.loading = false;
        this.notStaff = true;
      },
      error: err => {
        this.loading = false;
        const code = err?.error?.code || '';
        if (code === 'TOTP_REQUIRED') {
          this.needsTotp = true;
          this.errorKey = '';
          return;
        }
        if (code === 'ACCOUNT_LOCKED') {
          this.errorKey = 'auth.login.locked';
          return;
        }
        this.errorKey = code === 'INVALID_TOTP_CODE' || code === 'TOTP_CODE_REUSED'
          ? 'auth.login.totpError'
          : 'auth.login.credentialsError';
      }
    });
  }
}
