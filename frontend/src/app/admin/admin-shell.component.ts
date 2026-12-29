import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule, Router } from '@angular/router';
import { AuthService } from '../core/auth.service';
import { TranslatePipe } from '../core/translate.pipe';
import { TranslateService } from '../core/translate.service';
import { ThemeService } from '../core/theme.service';

/**
 * The admin area's own frame: its own navigation, its own header, and no customer sidebar. A
 * customer never reaches it (the guard sends them home) and the server refuses every call behind
 * it, which is the check that actually matters.
 */
@Component({
  selector: 'app-admin-shell',
  standalone: true,
  imports: [CommonModule, RouterModule, TranslatePipe],
  template: `
  <div class="admin">
    <header class="admin-bar">
      <span class="mark" aria-hidden="true">
        <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="#fff" stroke-width="3" stroke-linecap="round"><path d="M5 4v16M19 4v16M5 12h14"/></svg>
      </span>
      <span class="name">Hany Bank</span>
      <span class="tag">{{ 'adm.area' | t }}</span>
      <span class="spacer"></span>
      <button class="plain" (click)="theme.toggle()" [attr.aria-label]="'nav.theme' | t">{{ 'nav.theme' | t }}</button>
      <button class="plain" (click)="translate.toggle()">{{ translate.lang === 'en' ? 'العربية' : 'English' }}</button>
      <a class="plain" routerLink="/">{{ 'adm.backToBank' | t }}</a>
      <button class="plain" (click)="auth.logout()">{{ 'nav.signOut' | t }}</button>
    </header>
    <nav class="admin-nav">
      <a routerLink="/admin" routerLinkActive="on" [routerLinkActiveOptions]="{exact: true}">{{ 'adm.nav.overview' | t }}</a>
      <a routerLink="/admin/requests" routerLinkActive="on">{{ 'adm.nav.requests' | t }}</a>
      <a routerLink="/admin/teller" routerLinkActive="on">{{ 'adm.nav.teller' | t }}</a>
      <a routerLink="/admin/customers" routerLinkActive="on">{{ 'adm.nav.customers' | t }}</a>
      <a routerLink="/admin/loans" routerLinkActive="on">{{ 'adm.nav.loans' | t }}</a>
      <a routerLink="/admin/audit" routerLinkActive="on">{{ 'adm.nav.audit' | t }}</a>
      <a routerLink="/admin/users" routerLinkActive="on">{{ 'adm.nav.users' | t }}</a>
    </nav>
    <main class="admin-body">
      <router-outlet></router-outlet>
    </main>
  </div>`,
  styles: [`
    .admin { min-height: 100vh; background: var(--bg); color: var(--text); }
    .admin-bar { display: flex; flex-wrap: wrap; align-items: center; gap: 6px 10px; padding: 10px 16px; background: var(--ink); color: #fff; }
    .mark { display: inline-flex; align-items: center; justify-content: center; width: 26px; height: 26px; border-radius: 8px; background: var(--brand); flex: none; }
    .name { font-weight: 700; letter-spacing: .2px; white-space: nowrap; }
    .tag { font-size: 12px; text-transform: uppercase; letter-spacing: .12em; padding: 3px 8px; border: 1px solid rgba(255,255,255,.35); border-radius: 999px; opacity: .9; }
    .spacer { flex: 1; }
    .plain { background: none; border: 0; color: #dce3f5; font: inherit; font-size: 14px; cursor: pointer; text-decoration: none; padding: 6px 8px; border-radius: 8px; box-shadow: none; white-space: nowrap; }
    .plain:hover { background: rgba(255,255,255,.12); }
    .admin-nav { display: flex; flex-wrap: wrap; gap: 4px; padding: 0 18px; background: var(--surface); border-bottom: 1px solid var(--border); }
    .admin-nav a { padding: 13px 12px; color: var(--muted); text-decoration: none; font-size: 14px; font-weight: 600; border-bottom: 2px solid transparent; }
    .admin-nav a.on { color: var(--brand); border-bottom-color: var(--brand); }
    .admin-body { padding: 22px; max-width: 1180px; margin: 0 auto; }
    @media (max-width: 640px) {
      .admin-bar { padding: 8px 12px; gap: 4px 6px; }
      .tag { display: none; }
      .plain { font-size: 13px; padding: 5px 6px; }
      .admin-body { padding: 14px; }
      .admin-nav { padding: 0 8px; }
      .admin-nav a { padding: 11px 8px; font-size: 13px; }
    }
    :host ::ng-deep h1 { font-size: 22px; margin: 0 0 16px; }
    :host ::ng-deep h2 { font-size: 16px; margin: 0 0 12px; }
    :host ::ng-deep .panel { background: var(--surface); border: 1px solid var(--border); border-radius: 14px; padding: 18px; margin-bottom: 16px; }
    :host ::ng-deep .muted { color: var(--muted); }
    :host ::ng-deep .row-between { display: flex; align-items: center; justify-content: space-between; gap: 12px; padding: 10px 0; border-bottom: 1px solid var(--border); }
    :host ::ng-deep .table { width: 100%; border-collapse: collapse; font-size: 14px; }
    :host ::ng-deep .table th { text-align: start; color: var(--muted); font-weight: 600; padding: 8px 6px; border-bottom: 1px solid var(--border); }
    :host ::ng-deep .table td { padding: 9px 6px; border-bottom: 1px solid var(--border); vertical-align: top; }
    :host ::ng-deep .badge { display: inline-block; padding: 2px 8px; border-radius: 999px; background: var(--brand-soft); color: var(--brand-strong); font-size: 12px; font-weight: 600; }
    :host ::ng-deep .badge.off { background: var(--danger-soft); color: var(--danger-text); }
    :host ::ng-deep .badge.ok { background: var(--accent-soft); color: var(--accent); }
    :host ::ng-deep button.action { border: 1px solid var(--border-strong); background: var(--surface); color: var(--text); border-radius: 9px; padding: 6px 12px; font: inherit; font-size: 13px; cursor: pointer; box-shadow: none; }
    :host ::ng-deep button.action:hover:not(:disabled) { border-color: var(--brand); color: var(--brand); }
    :host ::ng-deep button.action.primary { border-color: var(--brand); background: var(--brand); color: #fff; }
    :host ::ng-deep button.action.primary:hover:not(:disabled) { border-color: var(--brand-strong); background: var(--brand-strong); color: #fff; }
    :host ::ng-deep button.action.danger { border-color: var(--border-strong); background: transparent; color: var(--danger); }
    :host ::ng-deep button.action.danger:hover:not(:disabled) { border-color: var(--danger); color: var(--danger); }
    :host ::ng-deep label { display: block; margin: 8px 0; font-size: 13px; color: var(--muted); }
    :host ::ng-deep input, :host ::ng-deep select { width: 100%; padding: 9px 10px; border: 1px solid var(--border-strong); border-radius: 9px; font: inherit; background: var(--surface); color: var(--text); }
    :host ::ng-deep .error { color: var(--danger); font-size: 13px; margin-top: 8px; }
    :host ::ng-deep .success { color: var(--accent); font-size: 13px; margin-top: 8px; }
    :host ::ng-deep .grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(180px, 1fr)); gap: 12px; }
    :host ::ng-deep .figure { background: var(--surface); border: 1px solid var(--border); border-radius: 14px; padding: 16px; }
    :host ::ng-deep .figure .num { font-size: 22px; font-weight: 700; display: block; margin-top: 6px; }
  `]
})
export class AdminShellComponent implements OnInit {
  auth = inject(AuthService);
  translate = inject(TranslateService);
  theme = inject(ThemeService);
  private router = inject(Router);

  ngOnInit() {
    if (this.auth.role !== 'ADMIN') {
      this.router.navigate(['/']);
    }
  }
}
