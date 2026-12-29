import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { TranslatePipe } from '../../core/translate.pipe';
import { TranslateService } from '../../core/translate.service';
import { errorKey } from '../../core/api-error';
import { ProblemReferenceComponent } from '../../core/problem-reference.component';
import { NoticeComponent } from '../../core/notice.component';

@Component({
  selector: 'app-verify-email',
  standalone: true,
  imports: [NoticeComponent, CommonModule, FormsModule, RouterLink, TranslatePipe, ProblemReferenceComponent],
  template: `
  <div class="auth-page">
    <div class="auth-showcase">
      <div class="auth-logo-row">
        <span class="logo-mark" aria-hidden="true">
          <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="#fff" stroke-width="3" stroke-linecap="round"><path d="M5 4v16M19 4v16M5 12h14"/></svg>
        </span>
        <span class="auth-wordmark">Hany Bank</span>
      </div>
      <h1 class="auth-headline">{{ 'auth.verify.heroTitle' | t }}</h1>
      <p class="auth-tagline">{{ 'auth.verify.heroTagline' | t }}</p>
      <ul class="auth-features">
        <li><span class="tick" aria-hidden="true"><svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="#fff" stroke-width="3.2" stroke-linecap="round" stroke-linejoin="round"><path d="m4.5 12.5 5 5 10-11"/></svg></span>{{ 'auth.verify.featureIdentity' | t }}</li>
        <li><span class="tick" aria-hidden="true"><svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="#fff" stroke-width="3.2" stroke-linecap="round" stroke-linejoin="round"><path d="m4.5 12.5 5 5 10-11"/></svg></span>{{ 'auth.verify.featureNoSession' | t }}</li>
        <li><span class="tick" aria-hidden="true"><svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="#fff" stroke-width="3.2" stroke-linecap="round" stroke-linejoin="round"><path d="m4.5 12.5 5 5 10-11"/></svg></span>{{ 'auth.verify.featureExpiry' | t }}</li>
      </ul>
      <div class="auth-language">
        <button type="button" class="lang-btn" (click)="translate.toggle()">{{ translate.lang === 'en' ? 'العربية' : 'English' }}</button>
      </div>
    </div>
    <div class="auth-side">
      <div class="auth-card">
        <h1>{{ 'auth.verify.title' | t }}</h1>
        <p class="muted">{{ 'auth.verify.subtitle' | t }}</p>
        <p class="verify-address num" dir="ltr">{{ email }}</p>
        <app-notice kind="success" *ngIf="noticeKey">{{ noticeKey | t }}</app-notice>
        <app-notice kind="info" *ngIf="!noticeKey">{{ 'auth.verify.expires' | t }}</app-notice>
        <form (ngSubmit)="submit()">
          <label>{{ 'auth.verify.code' | t }}
            <input [(ngModel)]="code" name="code" type="text" required pattern="[0-9]{6}" maxlength="6"
                   inputmode="numeric" autocomplete="one-time-code" placeholder="000000" class="num" dir="ltr">
          </label>
          <app-notice kind="error" *ngIf="errorKey">{{ errorKey | t }}</app-notice>
          <app-problem-reference></app-problem-reference>
          <button type="submit" [disabled]="loading">{{ loading ? ('auth.verify.submitting' | t) : ('auth.verify.submit' | t) }}</button>
        </form>
        <p class="muted center">
          <button type="button" class="link-button" id="resend-code" (click)="resend()" [disabled]="resending || secondsLeft > 0">
            {{ resendLabel() }}
          </button>
        </p>
        <p class="muted center">{{ 'auth.verify.wrongEmail' | t }} <a routerLink="/register">{{ 'auth.verify.startOver' | t }}</a></p>
        <p class="muted center"><a routerLink="/login">{{ 'auth.verify.signIn' | t }}</a></p>
      </div>
    </div>
  </div>`,
  styles: [`
    .verify-address {
      margin: 0 0 18px;
      padding: 10px 14px;
      border-radius: 12px;
      background: var(--surface-2, rgba(120, 130, 190, 0.12));
      border: 1px solid var(--border, rgba(120, 130, 190, 0.28));
      font-weight: 700;
      text-align: center;
      overflow-wrap: anywhere;
    }
    .auth-card form input.num { letter-spacing: 0.5em; text-align: center; font-variant-numeric: tabular-nums; }
  `]
})
export class VerifyEmailComponent implements OnInit, OnDestroy {
  private auth = inject(AuthService);
  private router = inject(Router);
  private route = inject(ActivatedRoute);
  translate = inject(TranslateService);

  email = '';
  code = '';
  loading = false;
  resending = false;
  errorKey = '';
  noticeKey = '';
  secondsLeft = 0;
  private timer?: ReturnType<typeof setInterval>;

  ngOnInit() {
    this.email = this.route.snapshot.queryParamMap.get('email') || '';
    if (!this.email) {
      this.router.navigate(['/register']);
      return;
    }
    if (this.route.snapshot.queryParamMap.get('sent') === '0') {
      this.noticeKey = 'auth.verify.notSent';
      return;
    }
    this.startCountdown(Number(this.route.snapshot.queryParamMap.get('wait') || 0));
  }

  ngOnDestroy() {
    this.stopCountdown();
  }

  resendLabel(): string {
    if (this.resending) {
      return this.translate.t('auth.verify.resending');
    }
    if (this.secondsLeft > 0) {
      return this.translate.t('auth.verify.resendIn') + ' ' + this.countdown();
    }
    return this.translate.t('auth.verify.resend');
  }

  countdown(): string {
    const minutes = Math.floor(this.secondsLeft / 60);
    const seconds = this.secondsLeft % 60;
    return minutes + ':' + String(seconds).padStart(2, '0');
  }

  submit() {
    this.loading = true;
    this.errorKey = '';
    this.noticeKey = '';
    this.auth.verifyEmail(this.email, this.code.trim()).subscribe({
      next: () => {
        this.loading = false;
        this.router.navigate(['/']);
      },
      error: err => {
        this.loading = false;
        this.errorKey = errorKey(err, 'auth.verify.error');
      }
    });
  }

  resend() {
    this.resending = true;
    this.errorKey = '';
    this.auth.resendVerificationCode(this.email, this.translate.lang).subscribe({
      next: result => {
        this.resending = false;
        this.code = '';
        this.noticeKey = result?.codeSent ? 'auth.verify.sent' : 'auth.verify.notSent';
        this.startCountdown(result?.resendAfterSeconds || 0);
      },
      error: err => {
        this.resending = false;
        this.errorKey = errorKey(err, 'auth.verify.error');
      }
    });
  }

  private startCountdown(seconds: number) {
    this.stopCountdown();
    this.secondsLeft = Math.max(0, Math.floor(seconds));
    if (this.secondsLeft === 0) {
      return;
    }
    this.timer = setInterval(() => {
      this.secondsLeft = Math.max(0, this.secondsLeft - 1);
      if (this.secondsLeft === 0) {
        this.stopCountdown();
      }
    }, 1000);
  }

  private stopCountdown() {
    if (this.timer) {
      clearInterval(this.timer);
      this.timer = undefined;
    }
  }
}
