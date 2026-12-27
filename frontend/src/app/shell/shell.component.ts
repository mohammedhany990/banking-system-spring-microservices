import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { NavigationEnd, RouterModule, Router } from '@angular/router';
import { filter } from 'rxjs/operators';
import { AuthService, UserProfile } from '../core/auth.service';
import { BankingService } from '../core/banking.service';
import { TranslateService } from '../core/translate.service';
import { TranslatePipe } from '../core/translate.pipe';
import { ThemeService } from '../core/theme.service';

@Component({
  selector: 'app-shell',
  standalone: true,
  imports: [CommonModule, RouterModule, TranslatePipe],
  template: `
  <div class="layout" [class.menu-open]="menuOpen">
    <aside class="sidebar">
      <div class="sidebar-inner">
      <div class="sidebar-brand">
        <span class="logo-mark" aria-hidden="true">
          <svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="#fff" stroke-width="3" stroke-linecap="round">
            <path d="M5 4v16M19 4v16M5 12h14"/>
          </svg>
        </span>
        Hany Bank
        <button class="icon-btn sidebar-close" (click)="menuOpen = false" [attr.aria-label]="'nav.closeMenu' | t">
          <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="M6 6l12 12M18 6L6 18"/></svg>
        </button>
      </div>
      <nav>
        <a routerLink="/" routerLinkActive="active" (click)="menuOpen = false" [routerLinkActiveOptions]="{exact: true}">
          <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><rect x="3" y="3" width="7" height="9" rx="1.5"/><rect x="14" y="3" width="7" height="5" rx="1.5"/><rect x="14" y="12" width="7" height="9" rx="1.5"/><rect x="3" y="16" width="7" height="5" rx="1.5"/></svg>
          <span>{{ 'nav.dashboard' | t }}</span>
        </a>
        <a routerLink="/accounts" routerLinkActive="active" (click)="menuOpen = false">
          <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M3 8.5 12 4l9 4.5"/><path d="M5 10v8M9.5 10v8M14.5 10v8M19 10v8"/><path d="M3 20h18"/></svg>
          <span>{{ 'nav.accounts' | t }}</span>
        </a>
        <a routerLink="/transfer" routerLinkActive="active" (click)="menuOpen = false">
          <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M7 10h11l-3.5-3.5"/><path d="M17 14H6l3.5 3.5"/></svg>
          <span>{{ 'nav.transfer' | t }}</span>
        </a>
        <a routerLink="/standing-orders" routerLinkActive="active" (click)="menuOpen = false">
          <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M20 11A8 8 0 0 0 5.6 7.2L4 9"/><path d="M4 4v5h5"/><path d="M4 13a8 8 0 0 0 14.4 3.8L20 15"/><path d="M20 20v-5h-5"/></svg>
          <span>{{ 'nav.standingOrders' | t }}</span>
        </a>
        <!-- --- Stage 3: transfer limits (agent one) --- -->
        <a routerLink="/transfer-limits" routerLinkActive="active" (click)="menuOpen = false">
          <span class="nav-ico" aria-hidden="true"><svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><path d="M4 6h16"/><path d="M4 12h10"/><path d="M4 18h6"/></svg></span>
          <span>{{ 'nav.transferLimits' | t }}</span>
        </a>
        <!-- --- end Stage 3: transfer limits --- -->
        <a routerLink="/cards" routerLinkActive="active" (click)="menuOpen = false">
          <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><rect x="2.5" y="5" width="19" height="14" rx="2.5"/><path d="M2.5 10h19"/><path d="M6 15h4"/></svg>
          <span>{{ 'nav.cards' | t }}</span>
        </a>
        <a routerLink="/requests" routerLinkActive="active" (click)="menuOpen = false">
          <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M6 2.5h9L19.5 7v14.5h-13.5z"/><path d="M15 2.5V7h4.5"/><path d="M9 11.5h6"/><path d="M9 15.5h4"/></svg>
          <span>{{ 'nav.requests' | t }}</span>
        </a>
        <a routerLink="/loans" routerLinkActive="active" (click)="menuOpen = false">
          <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M19 5 5 19"/><circle cx="7.5" cy="7.5" r="2.5"/><circle cx="16.5" cy="16.5" r="2.5"/></svg>
          <span>{{ 'nav.loans' | t }}</span>
        </a>
        <a routerLink="/bills" routerLinkActive="active" (click)="menuOpen = false">
          <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M13 2 4.5 13.5H11L9.5 22 19 10h-6.5z"/></svg>
          <span>{{ 'nav.bills' | t }}</span>
        </a>
        <a routerLink="/statements" routerLinkActive="active" (click)="menuOpen = false">
          <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M6 2.5h9L19.5 7v14.5h-13.5z"/><path d="M15 2.5V7h4.5"/><path d="M9 12h6M9 16h6"/></svg>
          <span>{{ 'nav.statements' | t }}</span>
        </a>
        <a routerLink="/notifications" routerLinkActive="active" (click)="menuOpen = false">
          <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M18 9a6 6 0 1 0-12 0c0 5-2 6-2 6h16s-2-1-2-6"/><path d="M10 19a2.2 2.2 0 0 0 4 0"/></svg>
          <span>{{ 'nav.notifications' | t }}</span>
          <span class="nav-count" *ngIf="unread > 0" [attr.aria-label]="unreadLabel">{{ unread > 9 ? '9+' : unread }}</span>
        </a>
        <a routerLink="/settings" routerLinkActive="active" (click)="menuOpen = false">
          <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="3"/><path d="M19 12a7 7 0 0 0-.1-1.2l2-1.5-2-3.4-2.3.9a7 7 0 0 0-2-1.2L14.2 3h-4l-.4 2.6a7 7 0 0 0-2 1.2l-2.3-.9-2 3.4 2 1.5A7 7 0 0 0 5 12c0 .4 0 .8.1 1.2l-2 1.5 2 3.4 2.3-.9a7 7 0 0 0 2 1.2l.4 2.6h4l.4-2.6a7 7 0 0 0 2-1.2l2.3.9 2-3.4-2-1.5c.1-.4.1-.8.1-1.2z"/></svg>
          <span>{{ 'nav.settings' | t }}</span>
        </a>
        <a *ngIf="isAdmin" routerLink="/admin" routerLinkActive="active" (click)="menuOpen = false">
          <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M12 2.5 4 5.5v6c0 5 3.4 8.4 8 10 4.6-1.6 8-5 8-10v-6z"/><path d="m9 12 2 2 4-4.5"/></svg>
          <span>{{ 'nav.admin' | t }}</span>
        </a>
      </nav>
      <div class="sidebar-footer">
        <button class="lang-btn" (click)="translate.toggle()">{{ translate.lang === 'en' ? 'العربية' : 'English' }}</button>
        <button class="icon-btn" (click)="theme.toggle()" [attr.aria-label]="'nav.theme' | t">
          <svg *ngIf="theme.theme === 'light'" width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"><path d="M21 13A9 9 0 1 1 11 3a7 7 0 0 0 10 10z"/></svg>
          <svg *ngIf="theme.theme === 'dark'" width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"><circle cx="12" cy="12" r="4"/><path d="M12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4"/></svg>
        </button>
      </div>
      </div>
    </aside>
    <div class="nav-backdrop" (click)="menuOpen = false"></div>
    <div class="main">
      <header class="topbar">
        <button class="menu-btn" (click)="menuOpen = !menuOpen" [attr.aria-label]="'nav.menu' | t" [attr.aria-expanded]="menuOpen">
          <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="M4 7h16M4 12h16M4 17h16"/></svg>
        </button>
        <span class="topbar-brand">
          <span class="logo-mark" aria-hidden="true">
            <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="#fff" stroke-width="3" stroke-linecap="round"><path d="M5 4v16M19 4v16M5 12h14"/></svg>
          </span>
          Hany Bank
        </span>
        <span class="spacer"></span>
        <span class="user-chip">
          <span class="avatar" aria-hidden="true">{{ initials }}</span>
          <span class="user-name">{{ profile?.fullName }}</span>
        </span>
        <button class="link" (click)="auth.logout()">{{ 'nav.signOut' | t }}</button>
      </header>
      <main class="content">
        <router-outlet></router-outlet>
      </main>
    </div>
  </div>`,
  styles: [`
    /* The count that sits on the Notifications link, so a customer sees it without opening the page. */
    .sidebar nav a .nav-count {
      margin-inline-start: auto;
      min-width: 20px;
      padding: 2px 6px;
      border-radius: 999px;
      background: var(--danger);
      color: #fff;
      font-size: .68rem;
      font-weight: 700;
      line-height: 1.4;
      text-align: center;
    }
  `]
})
export class ShellComponent implements OnInit, OnDestroy {
  auth = inject(AuthService);
  translate = inject(TranslateService);
  theme = inject(ThemeService);
  private router = inject(Router);
  private banking = inject(BankingService);
  private unreadTimer?: ReturnType<typeof setInterval>;

  profile: UserProfile | null = null;
  menuOpen = false;
  unread = 0;

  get isAdmin(): boolean {
    return this.auth.role === 'ADMIN';
  }

  get initials(): string {
    const name = this.profile?.fullName?.trim() || '';
    if (!name) { return ''; }
    const parts = name.split(/\s+/);
    return (parts[0][0] + (parts.length > 1 ? parts[parts.length - 1][0] : '')).toUpperCase();
  }

  get unreadLabel(): string {
    return this.unread + ' ' + this.translate.t('nav.unread');
  }

  ngOnInit() {
    this.auth.loadProfile().subscribe({
      next: p => this.profile = p,
      error: () => this.router.navigate(['/login'])
    });
    this.refreshUnread();
    // Reading a notification happens on its own page, so the count is refreshed on every move
    // and once a minute in between rather than only when the shell is built.
    this.router.events
      .pipe(filter(event => event instanceof NavigationEnd))
      .subscribe(() => this.refreshUnread());
    this.unreadTimer = setInterval(() => this.refreshUnread(), 60000);
  }

  ngOnDestroy() {
    if (this.unreadTimer) { clearInterval(this.unreadTimer); }
  }

  private refreshUnread() {
    this.banking.unreadNotificationCount().subscribe({
      next: count => this.unread = count ?? 0,
      error: () => this.unread = 0
    });
  }
}
