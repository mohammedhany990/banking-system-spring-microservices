import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { AuthService, UserProfile } from '../../core/auth.service';
import { BankingService, Account, TransactionItem, UpcomingPayment } from '../../core/banking.service';
import { TranslatePipe } from '../../core/translate.pipe';
import { LabelPipe } from '../../core/label.pipe';
import { LocalDatePipe, MoneyPipe } from '../../core/local-format.pipe';
import { errorKey, failureReasonKey } from '../../core/api-error';

@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [CommonModule, RouterModule, TranslatePipe, LabelPipe, LocalDatePipe, MoneyPipe],
  template: `
  <div *ngIf="profile">
    <h1>{{ 'dashboard.welcome' | t }}, {{ firstName }}</h1>
    <p class="muted">{{ 'dashboard.subtitle' | t }}</p>

    <div class="stat-row">
      <div class="stat-card total">
        <div class="stat-label">{{ 'dashboard.totalBalance' | t }}</div>
        <div class="stat-value">{{ totalBalance | number:'1.2-2' }} <span>{{ 'common.egp' | t }}</span></div>
      </div>
      <div class="stat-card" *ngFor="let a of accounts">
        <div class="stat-label">{{ a.accountType | label:'accountType' }} · {{ a.accountNumber }}</div>
        <div class="stat-value small">{{ a.balance | money }}</div>
      </div>
    </div>

    <p class="muted" *ngIf="accounts.length === 0">{{ 'dashboard.noAccounts' | t }}</p>

    <h2>{{ 'dashboard.quickActions' | t }}</h2>
    <div class="quick-actions">
      <a class="qa" routerLink="/transfer">
        <span class="qa-icon" aria-hidden="true"><svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><path d="M7 10h11l-3.5-3.5"/><path d="M17 14H6l3.5 3.5"/></svg></span>
        {{ 'dashboard.newTransfer' | t }}
      </a>
      <a class="qa" routerLink="/bills">
        <span class="qa-icon" aria-hidden="true"><svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><path d="M13 2 4.5 13.5H11L9.5 22 19 10h-6.5z"/></svg></span>
        {{ 'dashboard.payBill' | t }}
      </a>
      <a class="qa" routerLink="/accounts">
        <span class="qa-icon" aria-hidden="true"><svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><path d="M3 8.5 12 4l9 4.5"/><path d="M5 10v8M9.5 10v8M14.5 10v8M19 10v8"/><path d="M3 20h18"/></svg></span>
        {{ 'dashboard.openAccount' | t }}
      </a>
    </div>

    <h2>{{ 'dashboard.upcoming' | t }}</h2>
    <div class="error" *ngIf="upcomingError">{{ upcomingError | t }}</div>
    <div class="panel" *ngIf="upcoming.length > 0; else nothingUpcoming">
      <div class="row-between tx-upcoming" *ngFor="let payment of upcoming">
        <span>
          <span class="badge" [class.off]="payment.kind !== 'SCHEDULED_TRANSFER'">{{ payment.kind | label:'paymentKind' }}</span>
          <span class="badge off" *ngIf="payment.state === 'FAILED'">{{ 'paymentState.failed' | t }}</span>
          <span class="num">{{ payment.amount | money }}</span>
          <span class="muted" *ngIf="payment.toAccountNumber"> · <span class="num">{{ payment.toAccountNumber }}</span></span>
          <span class="muted" *ngIf="payment.description"> · {{ payment.description }}</span>
          <span class="muted" *ngIf="payment.state === 'FAILED'"> · {{ reasonKey(payment.failureReason) | t }}</span>
        </span>
        <span class="muted small-text">{{ payment.dueOn | localDate }}</span>
      </div>
    </div>
    <ng-template #nothingUpcoming><p class="muted" *ngIf="!upcomingError">{{ 'dashboard.nothingUpcoming' | t }}</p></ng-template>

    <h2>{{ 'dashboard.recentTransactions' | t }}</h2>
    <div class="error" *ngIf="recentError">{{ recentError | t }}</div>
    <div class="panel" *ngIf="recent.length > 0; else noTx">
      <div class="tx-row" *ngFor="let tx of recent">
        <span class="tx-type" [class.neg]="tx.transactionType !== 'DEPOSIT'">{{ tx.transactionType | label:'txnType' }}</span>
        <span class="tx-msg">{{ tx.message || tx.referenceNumber }}</span>
        <span class="tx-amount" [class.neg]="tx.transactionType !== 'DEPOSIT'">
          {{ tx.amount | money:(tx.transactionType === 'DEPOSIT' ? '+' : '-') }}
        </span>
        <span class="muted small-text">{{ tx.transactionDate | localDate:'datetime' }}</span>
      </div>
    </div>
    <ng-template #noTx><p class="muted" *ngIf="!recentError">{{ 'common.none' | t }}</p></ng-template>
  </div>
  <p class="muted" *ngIf="!profile">{{ 'common.loading' | t }}</p>`
})
export class DashboardComponent implements OnInit {

  /** The sentence for the code that says why a payment did not go out. */
  reasonKey(code: string | null): string {
    return failureReasonKey(code);
  }

  private auth = inject(AuthService);
  private banking = inject(BankingService);

  profile: UserProfile | null = null;
  accounts: Account[] = [];
  recent: TransactionItem[] = [];
  upcoming: UpcomingPayment[] = [];
  upcomingError = '';
  recentError = '';

  get firstName(): string {
    return this.profile?.fullName?.split(' ')[0] || '';
  }

  get totalBalance(): number {
    return this.accounts.reduce((sum, a) => sum + (a.active ? Number(a.balance) : 0), 0);
  }

  ngOnInit() {
    this.auth.loadProfile().subscribe(p => {
      this.profile = p;
      if (!p.customerId) { return; }
      this.banking.getMyAccounts(p.customerId).subscribe(accounts => {
        this.accounts = accounts;
        if (accounts.length > 0) {
          this.banking.upcomingPayments().subscribe({
            next: payments => this.upcoming = payments,
            error: e => this.upcomingError = errorKey(e)
          });
          this.banking.history(accounts[0].id, null, null, 0, 5).subscribe({
            next: page => this.recent = page.content,
            error: e => this.recentError = errorKey(e)
          });
        }
      });
    });
  }
}
