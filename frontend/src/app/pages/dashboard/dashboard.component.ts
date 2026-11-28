import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { AuthService, UserProfile } from '../../core/auth.service';
import { BankingService, BankAccount, TransactionItem } from '../../core/banking.service';
import { TranslatePipe } from '../../core/translate.pipe';

@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [CommonModule, RouterModule, TranslatePipe],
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
        <div class="stat-label">{{ a.accountType }} · {{ a.accountNumber }}</div>
        <div class="stat-value small">{{ a.balance | number:'1.2-2' }} {{ 'common.egp' | t }}</div>
      </div>
    </div>

    <p class="muted" *ngIf="accounts.length === 0">{{ 'dashboard.noAccounts' | t }}</p>

    <h2>{{ 'dashboard.quickActions' | t }}</h2>
    <div class="quick-actions">
      <a class="qa" routerLink="/transfer">⇄ {{ 'dashboard.newTransfer' | t }}</a>
      <a class="qa" routerLink="/bills">⚡ {{ 'dashboard.payBill' | t }}</a>
      <a class="qa" routerLink="/accounts">▤ {{ 'dashboard.openAccount' | t }}</a>
    </div>

    <h2>{{ 'dashboard.recentTransactions' | t }}</h2>
    <div class="panel" *ngIf="recent.length > 0; else noTx">
      <div class="tx-row" *ngFor="let tx of recent">
        <span class="tx-type" [class.neg]="tx.transactionType !== 'DEPOSIT'">{{ tx.transactionType }}</span>
        <span class="tx-msg">{{ tx.message || tx.referenceNumber }}</span>
        <span class="tx-amount" [class.neg]="tx.transactionType !== 'DEPOSIT'">
          {{ tx.transactionType === 'DEPOSIT' ? '+' : '-' }}{{ tx.amount | number:'1.2-2' }}
        </span>
        <span class="muted small-text">{{ tx.transactionDate | date:'MMM d, HH:mm' }}</span>
      </div>
    </div>
    <ng-template #noTx><p class="muted">{{ 'common.none' | t }}</p></ng-template>
  </div>
  <p class="muted" *ngIf="!profile">{{ 'common.loading' | t }}</p>`
})
export class DashboardComponent implements OnInit {
  private auth = inject(AuthService);
  private banking = inject(BankingService);

  profile: UserProfile | null = null;
  accounts: BankAccount[] = [];
  recent: TransactionItem[] = [];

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
          this.banking.history(accounts[0].id, null, null, 0, 5)
            .subscribe(page => this.recent = page.content);
        }
      });
    });
  }
}
