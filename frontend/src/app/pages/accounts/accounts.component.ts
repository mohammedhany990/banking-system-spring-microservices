import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterModule } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { BankingService, Account, AccountApplication } from '../../core/banking.service';
import { TranslatePipe } from '../../core/translate.pipe';
import { LabelPipe } from '../../core/label.pipe';
import { MoneyPipe, AccountNumberPipe, LocalDatePipe } from '../../core/local-format.pipe';
import { ProblemReferenceComponent } from '../../core/problem-reference.component';
import { NoticeComponent } from '../../core/notice.component';

@Component({
  selector: 'app-accounts',
  standalone: true,
  imports: [NoticeComponent, CommonModule, FormsModule, RouterModule, TranslatePipe, LabelPipe, MoneyPipe,
    AccountNumberPipe, LocalDatePipe, ProblemReferenceComponent],
  template: `
  <h1>{{ 'accounts.title' | t }}</h1>

  <div class="panel">
    <div class="row-between">
      <h2>{{ 'accounts.applications.title' | t }}</h2>
      <a class="inline-btn" routerLink="/accounts/apply">{{ 'accounts.applications.apply' | t }}</a>
    </div>
    <p class="muted small-text">{{ 'accounts.applications.hint' | t }}</p>
    <app-notice kind="success" *ngIf="applied">{{ 'accounts.applications.received' | t }}</app-notice>
    <div class="application" *ngFor="let a of applications">
      <div class="row-between">
        <div>
          <strong>{{ a.accountType | label:'accountType' }}</strong>
          <span class="muted"> · {{ 'accounts.applications.submitted' | t }} <span class="stamp">{{ a.submittedAt | localDate }}</span></span>
        </div>
        <span class="badge" [class.off]="a.status === 'REJECTED'"
              [class.pending]="a.status === 'SUBMITTED' || a.status === 'IN_REVIEW'">{{ a.status | label:'applicationStatus' }}</span>
      </div>
      <p class="muted small-text" *ngIf="a.status === 'IN_REVIEW'">{{ 'accounts.applications.inReview' | t }}</p>
      <p class="muted small-text declined" *ngIf="a.status === 'REJECTED' && a.decisionReason">
        {{ 'accounts.applications.reason' | t }}: {{ a.decisionReason }}
      </p>
      <p class="small-text" *ngIf="a.status === 'APPROVED' && a.accountNumber">
        {{ 'accounts.applications.opened' | t }}
        <a [routerLink]="['/accounts', a.accountId]" class="num">{{ a.accountNumber | acctNo }}</a>
      </p>
    </div>
    <p class="muted" *ngIf="applications.length === 0">{{ 'accounts.applications.none' | t }}</p>
    <app-problem-reference></app-problem-reference>
  </div>

  <h2 class="list-title">{{ 'accounts.list.title' | t }}</h2>
  <div class="panel" *ngFor="let a of accounts">
    <div class="row-between">
      <div>
        <a [routerLink]="['/accounts', a.id]" class="acct-link">{{ a.accountType | label:'accountType' }} · <span class="num">{{ a.accountNumber | acctNo }}</span></a>
        <div class="muted">{{ 'accounts.balance' | t }}: {{ a.balance | money }}</div>
        <div class="muted small-text" *ngIf="a.iban">{{ 'accounts.iban' | t }}: <span class="num">{{ a.iban | acctNo:true }}</span></div>
      </div>
      <div class="row-actions">
        <span class="state-toggle frozen" *ngIf="!a.active && a.deactivatedBy === 'BANK'">
          <span class="dot" aria-hidden="true"></span>
          <span class="state">{{ 'accounts.inactive' | t }}</span>
          <span class="action">{{ 'accounts.frozenByBank' | t }}</span>
        </span>
        <button type="button" class="state-toggle" *ngIf="a.active || a.deactivatedBy !== 'BANK'"
                [class.off]="!a.active" (click)="toggle(a)">
          <span class="dot" aria-hidden="true"></span>
          <span class="state">{{ (a.active ? 'accounts.active' : 'accounts.inactive') | t }}</span>
          <span class="action">{{ (a.active ? 'accounts.deactivate' : 'accounts.activate') | t }}</span>
        </button>
      </div>
    </div>
  </div>
  <p class="muted" *ngIf="accounts.length === 0">{{ 'accounts.list.none' | t }}</p>`,
  styles: [`
    .state-toggle {
      display: inline-flex; align-items: center; gap: 8px; width: auto;
      background: var(--accent-soft); color: var(--accent-text); border: 1px solid transparent;
      border-radius: 999px; padding: 5px 12px; font-size: .78rem; font-weight: 650; cursor: pointer;
    }
    .state-toggle.off { background: var(--danger-soft); color: var(--danger-text); }
    .state-toggle.frozen { cursor: default; }
    .state-toggle .dot { width: 7px; height: 7px; border-radius: 50%; background: currentColor; }
    .state-toggle .action { color: var(--muted); font-weight: 600; }
    .state-toggle .action::before { content: '·'; margin-inline-end: 6px; }
    .state-toggle:hover { border-color: currentColor; }
    .application { padding: 10px 0; border-top: 1px solid var(--border); }
    .application:first-of-type { border-top: none; }
    .application.declined { color: var(--danger); }
    .badge.pending { background: var(--accent-soft); color: var(--accent-text); }
    .list-title { margin: 22px 0 10px; font-size: 1.05rem; }
  `]
})
export class AccountsComponent implements OnInit {
  private auth = inject(AuthService);
  private banking = inject(BankingService);
  private route = inject(ActivatedRoute);

  accounts: Account[] = [];
  applications: AccountApplication[] = [];
  applied = false;

  ngOnInit() {
    this.applied = this.route.snapshot.queryParamMap.get('applied') === '1';
    this.load();
  }

  load() {
    const cid = this.auth.customerId;
    if (cid) {
      this.banking.getMyAccounts(cid).subscribe(a => this.accounts = a);
    }
    this.banking.myApplications().subscribe(a => this.applications = a);
  }

  toggle(a: Account) {
    this.banking.setAccountActive(a.id, !a.active).subscribe(() => this.load());
  }
}
