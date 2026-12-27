import { Component, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { TranslatePipe } from '../../core/translate.pipe';
import { TranslateService } from '../../core/translate.service';
import { errorKey } from '../../core/api-error';
import { ProblemReferenceComponent } from '../../core/problem-reference.component';

@Component({
  selector: 'app-register',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink, TranslatePipe, ProblemReferenceComponent],
  template: `
  <div class="auth-page">
    <div class="auth-showcase">
      <div class="auth-logo-row">
        <span class="logo-mark" aria-hidden="true">
          <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="#fff" stroke-width="3" stroke-linecap="round"><path d="M5 4v16M19 4v16M5 12h14"/></svg>
        </span>
        <span class="auth-wordmark">Hany Bank</span>
      </div>
      <h1 class="auth-headline">{{ 'auth.register.heroTitle' | t }}</h1>
      <p class="auth-tagline">{{ 'auth.register.heroTagline' | t }}</p>
      <ul class="auth-features">
        <li><span class="tick" aria-hidden="true"><svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="#fff" stroke-width="3.2" stroke-linecap="round" stroke-linejoin="round"><path d="m4.5 12.5 5 5 10-11"/></svg></span>{{ 'auth.register.featurePaperwork' | t }}</li>
        <li><span class="tick" aria-hidden="true"><svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="#fff" stroke-width="3.2" stroke-linecap="round" stroke-linejoin="round"><path d="m4.5 12.5 5 5 10-11"/></svg></span>{{ 'auth.register.featureLanguages' | t }}</li>
        <li><span class="tick" aria-hidden="true"><svg width="12" height="12" viewBox="0 0 24 24" fill="none" stroke="#fff" stroke-width="3.2" stroke-linecap="round" stroke-linejoin="round"><path d="m4.5 12.5 5 5 10-11"/></svg></span>{{ 'auth.register.featureThemes' | t }}</li>
      </ul>
      <div class="auth-language">
        <button type="button" class="lang-btn" (click)="translate.toggle()">{{ translate.lang === 'en' ? 'العربية' : 'English' }}</button>
      </div>
    </div>
    <div class="auth-side">
      <div class="auth-card">
        <h1>{{ 'auth.register.title' | t }}</h1>
        <p class="muted">{{ 'auth.register.subtitle' | t }}</p>
        <form (ngSubmit)="submit()">
          <label>{{ 'auth.fullName' | t }}
            <input [(ngModel)]="fullName" name="fullName" required autocomplete="name">
          </label>
          <label>{{ 'auth.username' | t }}
            <input [(ngModel)]="username" name="username" required autocomplete="username">
          </label>
          <label>{{ 'auth.email' | t }}
            <input [(ngModel)]="email" name="email" type="email" required autocomplete="email">
          </label>
          <label>{{ 'auth.password' | t }}
            <input [(ngModel)]="password" name="password" type="password" required minlength="8" autocomplete="new-password">
          </label>
          <div class="error" *ngIf="errorKey">{{ errorKey | t }}</div>
    <app-problem-reference></app-problem-reference>
          <div class="success" *ngIf="done">{{ 'auth.register.created' | t }} <a routerLink="/login">{{ 'auth.register.signIn' | t }}</a>.</div>
          <button type="submit" [disabled]="loading">{{ loading ? ('auth.register.loading' | t) : ('auth.register.submit' | t) }}</button>
        </form>
        <p class="muted center"><a routerLink="/forgot-password">{{ 'auth.forgotPassword' | t }}</a></p>
        <p class="muted center">{{ 'auth.register.alreadyRegistered' | t }} <a routerLink="/login">{{ 'auth.register.signIn' | t }}</a></p>
      </div>
    </div>
  </div>`
})
export class RegisterComponent {
  private auth = inject(AuthService);
  private router = inject(Router);
  translate = inject(TranslateService);

  fullName = '';
  username = '';
  email = '';
  password = '';
  loading = false;
  errorKey = '';
  done = false;

  submit() {
    this.loading = true;
    this.errorKey = '';
    this.auth.register(this.fullName, this.username, this.email, this.password).subscribe({
      next: () => {
        this.done = true;
        this.loading = false;
        this.auth.login(this.username, this.password).subscribe({
          next: () => this.router.navigate(['/']),
          error: () => {}
        });
      },
      error: err => {
        this.loading = false;
        const code = err?.error?.code || '';
        if (code === 'USERNAME_TAKEN') {
          this.errorKey = 'auth.register.usernameExists';
        } else if (code === 'EMAIL_TAKEN') {
          this.errorKey = 'auth.register.emailExists';
        } else {
          this.errorKey = errorKey(err, 'auth.register.error');
        }
      }
    });
  }
}
