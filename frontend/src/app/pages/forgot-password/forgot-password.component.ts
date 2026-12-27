import { Component, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { TranslatePipe } from '../../core/translate.pipe';
import { TranslateService } from '../../core/translate.service';
import { errorKey } from '../../core/api-error';
import { ProblemReferenceComponent } from '../../core/problem-reference.component';
import { NoticeComponent } from '../../core/notice.component';

@Component({
  selector: 'app-forgot-password',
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
        <h1>{{ completed ? ('auth.reset.success' | t) : ('auth.reset.title' | t) }}</h1>
        <p class="muted" *ngIf="!completed">{{ requested ? ('auth.reset.codeSubtitle' | t) : ('auth.reset.subtitle' | t) }}</p>
        <app-notice kind="info" *ngIf="requested && !completed">{{ 'auth.reset.requestMessage' | t }}</app-notice>
        <form *ngIf="!completed" (ngSubmit)="requested ? reset() : requestCode()">
          <label>{{ 'auth.email' | t }}
            <input *ngIf="!requested" [(ngModel)]="email" name="email" type="email" required autocomplete="email">
            <input *ngIf="requested" [ngModel]="email" name="emailDisplay" type="email" readonly>
          </label>
          <ng-container *ngIf="requested">
            <label>{{ 'auth.reset.code' | t }}
              <input [(ngModel)]="code" name="code" type="text" required pattern="[0-9]{6}" maxlength="6" inputmode="numeric" autocomplete="one-time-code" placeholder="000000">
            </label>
            <label>{{ 'auth.reset.newPassword' | t }}
              <input [(ngModel)]="newPassword" name="newPassword" type="password" required minlength="8" autocomplete="new-password">
            </label>
            <label>{{ 'auth.reset.confirmPassword' | t }}
              <input [(ngModel)]="confirmPassword" name="confirmPassword" type="password" required minlength="8" autocomplete="new-password">
            </label>
          </ng-container>
          <app-notice kind="error" *ngIf="errorKey">{{ errorKey | t }}</app-notice>
    <app-problem-reference></app-problem-reference>
          <button type="submit" [disabled]="loading">{{ loading ? (requested ? ('auth.reset.updating' | t) : ('auth.reset.sending' | t)) : (requested ? ('auth.reset.submit' | t) : ('auth.reset.requestCode' | t)) }}</button>
        </form>
        <p class="muted center" *ngIf="requested && !completed"><button type="button" class="link-button" (click)="requestCode()" [disabled]="loading">{{ 'auth.reset.resend' | t }}</button></p>
        <p class="muted center" *ngIf="completed"><a routerLink="/login">{{ 'auth.reset.backToSignIn' | t }}</a></p>
        <p class="muted center" *ngIf="!completed"><a routerLink="/login">{{ 'auth.reset.backToSignIn' | t }}</a></p>
      </div>
    </div>
  </div>`
})
export class ForgotPasswordComponent {
  private auth = inject(AuthService);
  translate = inject(TranslateService);

  email = '';
  code = '';
  newPassword = '';
  confirmPassword = '';
  requested = false;
  completed = false;
  loading = false;
  errorKey = '';

  requestCode() {
    this.loading = true;
    this.errorKey = '';
    this.code = '';
    this.auth.requestPasswordReset(this.email).subscribe({
      next: () => {
        this.requested = true;
        this.loading = false;
      },
      error: () => {
        this.loading = false;
        this.errorKey = 'auth.reset.requestError';
      }
    });
  }

  reset() {
    this.errorKey = '';
    if (this.newPassword !== this.confirmPassword) {
      this.errorKey = 'auth.reset.passwordMismatch';
      return;
    }
    this.loading = true;
    this.auth.resetPassword(this.email, this.code, this.newPassword).subscribe({
      next: () => {
        this.completed = true;
        this.loading = false;
      },
      error: err => {
        this.loading = false;
        this.errorKey = (err?.error?.code || '') === 'PASSWORD_RESET_CODE_INVALID'
          ? 'auth.reset.invalidCode'
          : errorKey(err, 'auth.reset.updateError');
      }
    });
  }
}
