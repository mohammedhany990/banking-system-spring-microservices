import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { forkJoin, of } from 'rxjs';
import { catchError, map } from 'rxjs/operators';
import { AuthService, UserProfile } from '../../core/auth.service';
import { BankingService, Account, TransactionItem, UpcomingPayment } from '../../core/banking.service';
import { TranslatePipe } from '../../core/translate.pipe';
import { LabelPipe } from '../../core/label.pipe';
import { LocalDatePipe, MoneyPipe, AccountNumberPipe } from '../../core/local-format.pipe';
import { errorKey, failureReasonKey } from '../../core/api-error';
import { NoticeComponent } from '../../core/notice.component';
import { SectionState, SectionStateComponent } from '../../core/section-state.component';

/** A movement with the account it belongs to, because the list covers every account. */
interface RecentRow extends TransactionItem {
  accountType: string;
}

@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [NoticeComponent, SectionStateComponent, CommonModule, RouterModule, TranslatePipe, LabelPipe, LocalDatePipe, MoneyPipe, AccountNumberPipe],
  template: `
  <div *ngIf="profile">
    <h1>{{ 'dashboard.welcome' | t }}, <span class="num">{{ firstName }}</span></h1>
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
    <app-section-state [state]="upcomingState" message="dashboard.upcomingFailed"
                       empty="dashboard.nothingUpcoming" (retry)="retryUpcoming()"></app-section-state>
    <div class="panel" *ngIf="upcomingState === 'ready'">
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

    <h2>{{ 'dashboard.recentTransactions' | t }}</h2>
    <app-section-state [state]="recentState" message="dashboard.recentFailed"
                       empty="dashboard.nothingRecent" (retry)="retryRecent()"></app-section-state>
    <div class="panel" *ngIf="recentState === 'ready'">
      <div class="tx-row" *ngFor="let tx of recent">
        <span class="tx-type" [class.neg]="!isCredit(tx)">{{ tx.transactionType | label:'txnType' }}</span>
        <span class="tx-msg">{{ tx.accountType | label:'accountType' }} · {{ tx.accountNumber | acctNo }}</span>
        <span class="tx-amount" [class.neg]="!isCredit(tx)">
          {{ tx.amount | money:(isCredit(tx) ? '+' : '-') }}
        </span>
        <span class="muted small-text">{{ tx.transactionDate | localDate:'datetime' }}</span>
      </div>
    </div>
  </div>
  <app-notice kind="error" *ngIf="loadError">{{ loadError | t }}</app-notice>
  <p class="muted" *ngIf="!profile && !loadError">{{ 'common.loading' | t }}</p>`
})
export class DashboardComponent implements OnInit {

  /** The sentence for the code that says why a payment did not go out. */
  reasonKey(code: string | null): string {
    return failureReasonKey(code);
  }

  private auth = inject(AuthService);
  private banking = inject(BankingService);

  /** How many movements the panel shows in total, taken across every account. */
  private static readonly RECENT_HOW_MANY = 5;
  /** Enough from each account that the newest five overall are certainly among them. */
  private static readonly RECENT_PER_ACCOUNT = 5;
  /** One more ask before saying a section failed: the service may still be coming up. */
  private static readonly ONE_MORE_TRY_MS = 1500;

  profile: UserProfile | null = null;
  accounts: Account[] = [];
  recent: RecentRow[] = [];
  upcoming: UpcomingPayment[] = [];
  upcomingState: SectionState = 'loading';
  recentState: SectionState = 'loading';
  loadError = '';

  private upcomingTries = 0;
  private recentTries = 0;

  get firstName(): string {
    return this.profile?.fullName?.split(' ')[0] || '';
  }

  /** A received transfer is money in; the type says TRANSFER, the direction says it arrived. */
  isCredit(tx: TransactionItem): boolean {
    return tx.direction ? tx.direction === 'IN' : tx.transactionType === 'DEPOSIT';
  }

  get totalBalance(): number {
    return this.accounts.reduce((sum, a) => sum + (a.active ? Number(a.balance) : 0), 0);
  }

  ngOnInit() {
    this.auth.loadProfile().subscribe({
      next: p => {
        this.profile = p;
        if (!p.customerId) { return; }
        this.loadAccounts(p.customerId);
      },
      // Without this the page sat on "Loading..." for as long as the tab was open.
      error: () => this.loadError = 'dashboard.loadFailed'
    });
  }

  retryUpcoming() {
    this.upcomingTries = 0;
    this.loadUpcoming();
  }

  retryRecent() {
    this.recentTries = 0;
    this.loadRecent(this.accounts);
  }

  private loadAccounts(customerId: number) {
    this.banking.getMyAccounts(customerId).subscribe({
      next: accounts => {
        this.accounts = accounts;
        this.loadRecent(accounts);
        if (accounts.length === 0) {
          this.upcomingState = 'empty';
          return;
        }
        this.loadUpcoming();
      },
      error: () => this.loadError = 'dashboard.loadFailed'
    });
  }

  /**
   * The payments the customer has set up and not paid yet. A section that cannot load says so in
   * its own card and offers to ask again; it never paints a banner across a page that works.
   */
  private loadUpcoming() {
    if (this.accounts.length === 0) {
      this.upcomingState = 'empty';
      return;
    }
    this.upcomingState = 'loading';
    this.banking.upcomingPayments().subscribe({
      next: payments => {
        this.upcoming = payments;
        this.upcomingTries = 0;
        this.upcomingState = payments.length > 0 ? 'ready' : 'empty';
      },
      error: () => {
        if (this.upcomingTries++ < 1) {
          setTimeout(() => this.loadUpcoming(), DashboardComponent.ONE_MORE_TRY_MS);
          return;
        }
        this.upcomingState = 'failed';
      }
    });
  }

  /**
   * The newest movements across every account the customer holds, not only the first one.
   * One account failing to answer does not blank the panel; every one failing says so.
   */
  private loadRecent(accounts: Account[]) {
    if (accounts.length === 0) {
      this.recentState = 'empty';
      return;
    }
    this.recentState = 'loading';
    const perAccount = accounts.map(account =>
      this.banking.history(account.id, null, null, 0, DashboardComponent.RECENT_PER_ACCOUNT).pipe(
        map(page => page.content.map(tx => ({ ...tx, accountType: account.accountType }) as RecentRow)),
        catchError(() => of(null))
      ));
    forkJoin(perAccount).subscribe(lists => {
      const rows = lists
        .filter((list): list is RecentRow[] => list !== null)
        .flat()
        .sort((a, b) => new Date(b.transactionDate).getTime() - new Date(a.transactionDate).getTime())
        .slice(0, DashboardComponent.RECENT_HOW_MANY);
      this.recent = rows;
      if (rows.length > 0) {
        this.recentTries = 0;
        this.recentState = 'ready';
        return;
      }
      if (lists.every(list => list === null)) {
        if (this.recentTries++ < 1) {
          setTimeout(() => this.loadRecent(accounts), DashboardComponent.ONE_MORE_TRY_MS);
          return;
        }
        this.recentState = 'failed';
        return;
      }
      this.recentState = 'empty';
    });
  }
}
