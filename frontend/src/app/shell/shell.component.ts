import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule, Router } from '@angular/router';
import { AuthService, UserProfile } from '../core/auth.service';
import { TranslateService } from '../core/translate.service';
import { TranslatePipe } from '../core/translate.pipe';

@Component({
  selector: 'app-shell',
  standalone: true,
  imports: [CommonModule, RouterModule, TranslatePipe],
  template: `
  <div class="layout">
    <aside class="sidebar">
      <div class="sidebar-brand">🏦 Nile Bank</div>
      <nav>
        <a routerLink="/" routerLinkActive="active" [routerLinkActiveOptions]="{exact: true}">⌂ {{ 'nav.dashboard' | t }}</a>
        <a routerLink="/accounts" routerLinkActive="active">▤ {{ 'nav.accounts' | t }}</a>
        <a routerLink="/transfer" routerLinkActive="active">⇄ {{ 'nav.transfer' | t }}</a>
        <a routerLink="/standing-orders" routerLinkActive="active">↻ {{ 'nav.standingOrders' | t }}</a>
        <a routerLink="/cards" routerLinkActive="active">▭ {{ 'nav.cards' | t }}</a>
        <a routerLink="/loans" routerLinkActive="active">٪ {{ 'nav.loans' | t }}</a>
        <a routerLink="/bills" routerLinkActive="active">⚡ {{ 'nav.bills' | t }}</a>
        <a routerLink="/statements" routerLinkActive="active">🧾 {{ 'nav.statements' | t }}</a>
        <a routerLink="/notifications" routerLinkActive="active">🔔 {{ 'nav.notifications' | t }}</a>
        <a routerLink="/settings" routerLinkActive="active">⚙ {{ 'nav.settings' | t }}</a>
        <a *ngIf="isAdmin" routerLink="/admin" routerLinkActive="active">★ {{ 'nav.admin' | t }}</a>
      </nav>
      <div class="sidebar-footer">
        <button class="link light" (click)="translate.toggle()">{{ translate.lang === 'en' ? 'العربية' : 'English' }}</button>
      </div>
    </aside>
    <div class="main">
      <header class="topbar">
        <span class="spacer"></span>
        <span class="muted">{{ profile?.fullName }}</span>
        <button class="link" (click)="auth.logout()">{{ 'nav.signOut' | t }}</button>
      </header>
      <main class="content">
        <router-outlet></router-outlet>
      </main>
    </div>
  </div>`
})
export class ShellComponent implements OnInit {
  auth = inject(AuthService);
  translate = inject(TranslateService);
  private router = inject(Router);

  profile: UserProfile | null = null;

  get isAdmin(): boolean {
    return this.auth.role === 'ADMIN';
  }

  ngOnInit() {
    this.auth.loadProfile().subscribe({
      next: p => this.profile = p,
      error: () => this.router.navigate(['/login'])
    });
  }
}
