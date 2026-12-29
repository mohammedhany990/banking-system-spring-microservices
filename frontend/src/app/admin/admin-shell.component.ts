import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { AuthService, UserProfile } from '../core/auth.service';
import { TranslatePipe } from '../core/translate.pipe';
import { TranslateService } from '../core/translate.service';
import { ThemeService } from '../core/theme.service';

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
      <span class="tag">{{ 'op.console' | t }}</span>
      <span class="spacer"></span>
      <span class="operator" *ngIf="profile">
        <span class="avatar" aria-hidden="true">{{ initials }}</span>
        <span class="operator-name">{{ profile.fullName }}</span>
      </span>
      <button type="button" class="bar-btn" (click)="translate.toggle()">{{ translate.lang === 'en' ? 'العربية' : 'English' }}</button>
      <button type="button" class="bar-btn icon" (click)="theme.toggle()" [attr.aria-label]="'nav.theme' | t">
        <svg *ngIf="theme.theme === 'light'" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"><path d="M21 13A9 9 0 1 1 11 3a7 7 0 0 0 10 10z"/></svg>
        <svg *ngIf="theme.theme === 'dark'" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"><circle cx="12" cy="12" r="4"/><path d="M12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4"/></svg>
      </button>
      <a class="bar-btn customer-site" routerLink="/login">{{ 'op.customerSite' | t }}</a>
      <button type="button" class="bar-btn" (click)="auth.logout('OPERATOR')">{{ 'nav.signOut' | t }}</button>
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
    :host { display: block; }
    .admin { min-height: 100vh; background: var(--bg); color: var(--text); }
    .admin-bar { display: flex; flex-wrap: wrap; align-items: center; gap: 8px 10px; padding: 12px 22px; background: var(--ink); color: #fff; }
    .mark { display: inline-flex; align-items: center; justify-content: center; width: 26px; height: 26px; border-radius: 8px; background: var(--brand); flex: 0 0 auto; }
    .name { font-weight: 700; letter-spacing: .2px; white-space: nowrap; }
    .tag { font-size: 11px; text-transform: uppercase; letter-spacing: .12em; padding: 3px 9px; border: 1px solid rgba(255, 255, 255, .35); border-radius: 999px; white-space: nowrap; flex: 0 0 auto; }
    :host-context([dir='rtl']) .tag { letter-spacing: normal; }
    .spacer { flex: 1 1 auto; }
    .operator { display: inline-flex; align-items: center; gap: 8px; min-width: 0; flex: 0 1 auto; }
    .operator .avatar { display: inline-flex; align-items: center; justify-content: center; width: 28px; height: 28px; border-radius: 999px; background: rgba(255, 255, 255, .16); font-size: 12px; font-weight: 700; flex: 0 0 auto; }
    .operator-name { font-size: 14px; color: #dce3f5; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; max-width: 200px; }
    .bar-btn { width: auto; flex: 0 0 auto; background: none; border: 0; box-shadow: none; color: #dce3f5; font: inherit; font-size: 14px; font-weight: 600; padding: 7px 10px; border-radius: 9px; text-decoration: none; white-space: nowrap; }
    .bar-btn:hover:not(:disabled) { background: rgba(255, 255, 255, .12); filter: none; transform: none; }
    .bar-btn.icon { display: inline-flex; align-items: center; padding: 8px; }
    .admin-nav { display: flex; flex-wrap: wrap; gap: 4px; padding: 0 18px; background: var(--surface); border-bottom: 1px solid var(--border); }
    .admin-nav a { padding: 13px 12px; color: var(--muted); text-decoration: none; font-size: 14px; font-weight: 600; border-bottom: 2px solid transparent; }
    .admin-nav a.on { color: var(--brand); border-bottom-color: var(--brand); }
    .admin-body { padding: 22px; max-width: 1180px; margin: 0 auto; min-width: 0; }
    :host ::ng-deep .admin-body { overflow-x: auto; }
    :host ::ng-deep .admin-body .panel { overflow-x: auto; }
    /* The table fits the panel and its text wraps: a table laid out at its max-content width grows
       past the panel and the last column is the one that gets eaten. */
    :host ::ng-deep .admin-body .table { width: 100%; table-layout: auto; }
    :host ::ng-deep .admin-body .table th { white-space: nowrap; }
    :host ::ng-deep .admin-body .table td { overflow-wrap: break-word; }
    :host ::ng-deep .admin-body .table td:first-child, :host ::ng-deep .admin-body .table th:first-child { white-space: nowrap; }
    :host ::ng-deep h1 { font-size: 22px; margin: 0 0 16px; }
    :host ::ng-deep h2 { font-size: 16px; margin: 0 0 12px; }
    :host ::ng-deep .panel { background: var(--surface); border: 1px solid var(--border); border-radius: 14px; padding: 18px; margin-bottom: 16px; }
    :host ::ng-deep .muted { color: var(--muted); }
    :host ::ng-deep .row-between { display: flex; align-items: center; justify-content: space-between; gap: 12px; padding: 10px 0; border-bottom: 1px solid var(--border); }
    :host ::ng-deep .table { width: 100%; border-collapse: collapse; font-size: 14px; }
    :host ::ng-deep .table th { text-align: start; color: var(--muted); font-weight: 600; padding: 8px 6px; border-bottom: 1px solid var(--border); }
    :host ::ng-deep .table td { padding: 9px 6px; border-bottom: 1px solid var(--border); vertical-align: top; }
    :host ::ng-deep .badge { display: inline-block; padding: 2px 8px; border-radius: 999px; background: var(--brand-soft); color: var(--info-text); font-size: 12px; font-weight: 600; }
    :host ::ng-deep .badge.off { background: var(--danger-soft); color: var(--danger-text); }
    :host ::ng-deep .badge.ok { background: var(--accent-soft); color: var(--accent-text); }
    :host ::ng-deep button.action, :host ::ng-deep a.action { width: auto; border: 1px solid var(--border-strong); background: var(--surface); color: var(--text); border-radius: 9px; padding: 6px 12px; font: inherit; font-size: 13px; font-weight: 600; cursor: pointer; text-decoration: none; box-shadow: none; display: inline-block; }
    :host ::ng-deep button.action:hover, :host ::ng-deep a.action:hover { border-color: var(--brand); color: var(--brand); filter: none; transform: none; }
    :host ::ng-deep button.action.primary, :host ::ng-deep a.action.primary { border-color: var(--brand); background: var(--brand); color: #fff; }
    :host ::ng-deep button.action.primary:hover, :host ::ng-deep a.action.primary:hover { border-color: var(--brand-strong); background: var(--brand-strong); color: #fff; }
    :host ::ng-deep button.action.danger { border-color: var(--border-strong); background: transparent; color: var(--danger); }
    :host ::ng-deep button.action.danger:hover { border-color: var(--danger); color: var(--danger); }
    :host ::ng-deep label { display: block; margin: 8px 0; font-size: 13px; color: var(--muted); }
    :host ::ng-deep input, :host ::ng-deep select { width: 100%; padding: 9px 10px; border: 1px solid var(--border-strong); border-radius: 9px; font: inherit; background: var(--surface); color: var(--text); }
    :host ::ng-deep .error { color: var(--danger-text); font-size: 13px; margin-top: 8px; }
    :host ::ng-deep .success { color: var(--accent-text); font-size: 13px; margin-top: 8px; }
    :host ::ng-deep .grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(180px, 1fr)); gap: 12px; }
    :host ::ng-deep .figure { background: var(--surface); border: 1px solid var(--border); border-radius: 14px; padding: 16px; }
    :host ::ng-deep .figure .num { font-size: 22px; font-weight: 700; display: block; margin-top: 6px; }
    :host ::ng-deep .request { border: 1px solid var(--border); border-radius: 12px; padding: 12px; margin-bottom: 10px; }
    :host ::ng-deep .filters { display: flex; flex-wrap: wrap; gap: 10px; align-items: flex-end; margin-bottom: 12px; }
    :host ::ng-deep .pager { display: flex; gap: 10px; align-items: center; margin-top: 12px; }
    :host ::ng-deep .pager button { width: auto; padding: 7px 14px; font-size: 13px; }
    @media (min-width: 721px) {
      :host ::ng-deep .admin-body .panel { box-shadow: inset -18px 0 16px -16px rgba(15, 23, 42, .5); }
      :host-context([dir='rtl']) ::ng-deep .admin-body .panel { box-shadow: inset 18px 0 16px -16px rgba(15, 23, 42, .5); }
    }
    @media (max-width: 720px) {
      /* On a phone a row is a card with its own labels, not a six column table squeezed until the
         columns are three characters wide and the controls are off the side. Every value stays
         visible, and the role control is reachable without discovering a scroll. */
      :host ::ng-deep .admin-body .table, :host ::ng-deep .admin-body .table tbody,
      :host ::ng-deep .admin-body .table tr, :host ::ng-deep .admin-body .table td { display: block; width: auto; }
      :host ::ng-deep .admin-body .table thead { display: none; }
      :host ::ng-deep .admin-body .table tr {
        border: 1px solid var(--border); border-radius: 12px; padding: 10px 12px; margin-bottom: 10px;
      }
      :host ::ng-deep .admin-body .table td {
        border: 0; padding: 3px 0; display: flex; gap: 10px; justify-content: space-between;
        white-space: normal; overflow-wrap: anywhere; text-align: end;
      }
      :host ::ng-deep .admin-body .table td::before {
        content: attr(data-label); color: var(--muted); font-weight: 600; flex: 0 0 auto;
        text-align: start;
      }
      :host ::ng-deep .admin-body .row-actions { flex-wrap: wrap; white-space: normal; justify-content: flex-end; }
      /* Nothing scrolls here any more, so nothing claims to. */
      :host ::ng-deep .admin-body .panel, :host-context([dir='rtl']) ::ng-deep .admin-body .panel { box-shadow: var(--shadow-sm); }
      .tag { display: none; }
      .operator-name { display: none; }
      .customer-site { display: none; }
      .name { overflow: hidden; text-overflow: ellipsis; min-width: 0; }
      .admin-nav { flex-wrap: nowrap; overflow-x: auto; scrollbar-width: thin; }
      .admin-nav a { white-space: nowrap; flex: 0 0 auto; }
      .admin-bar { padding: 10px 12px; gap: 2px; }
      .bar-btn { padding: 7px 8px; }
      .admin-body { padding: 14px; }
    }
  `]
})
export class AdminShellComponent implements OnInit {
  auth = inject(AuthService);
  translate = inject(TranslateService);
  theme = inject(ThemeService);

  profile: UserProfile | null = null;

  get initials(): string {
    const name = this.profile?.fullName?.trim() || '';
    if (!name) {
      return '';
    }
    const parts = name.split(/\s+/);
    return (parts[0][0] + (parts.length > 1 ? parts[parts.length - 1][0] : '')).toUpperCase();
  }

  ngOnInit() {
    this.auth.loadOperatorProfile().subscribe({ next: p => this.profile = p, error: () => this.profile = null });
  }
}
