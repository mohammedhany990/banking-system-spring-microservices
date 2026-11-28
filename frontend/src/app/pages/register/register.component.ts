import { Component, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth.service';

@Component({
  selector: 'app-register',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  template: `
  <div class="auth-page">
    <div class="auth-card">
      <div class="brand">🏦 Nile Bank</div>
      <h1>Open your account</h1>
      <p class="muted">A minute of paperwork, zero paper</p>
      <form (ngSubmit)="submit()">
        <label>Full name
          <input [(ngModel)]="fullName" name="fullName" required>
        </label>
        <label>Username
          <input [(ngModel)]="username" name="username" required autocomplete="username">
        </label>
        <label>Email
          <input [(ngModel)]="email" name="email" type="email" required>
        </label>
        <label>Password
          <input [(ngModel)]="password" name="password" type="password" required minlength="8" autocomplete="new-password">
        </label>
        <div class="error" *ngIf="error">{{ error }}</div>
        <div class="success" *ngIf="done">Account created. <a routerLink="/login">Sign in</a>.</div>
        <button type="submit" [disabled]="loading">{{ loading ? 'Creating…' : 'Create account' }}</button>
      </form>
      <p class="muted center">Already registered? <a routerLink="/login">Sign in</a></p>
    </div>
  </div>`
})
export class RegisterComponent {
  private auth = inject(AuthService);
  private router = inject(Router);

  fullName = '';
  username = '';
  email = '';
  password = '';
  loading = false;
  error = '';
  done = false;

  submit() {
    this.loading = true;
    this.error = '';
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
        this.error = err?.error?.message || 'Registration failed.';
      }
    });
  }
}
