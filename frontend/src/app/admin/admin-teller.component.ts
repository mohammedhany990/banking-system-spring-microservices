import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { AdminService, AdminAccount, AdminCustomer, TellerDeposit, TellerWithdrawal, TreasurySnapshot } from '../core/admin.service';
import { TranslatePipe } from '../core/translate.pipe';
import { LabelPipe } from '../core/label.pipe';
import { LocalDatePipe, MoneyPipe, AccountNumberPipe } from '../core/local-format.pipe';
import { errorKey } from '../core/api-error';
import { NoticeComponent } from '../core/notice.component';

@Component({
  selector: 'app-admin-teller',
  standalone: true,
  imports: [NoticeComponent, CommonModule, FormsModule, TranslatePipe, LabelPipe, LocalDatePipe, MoneyPipe, AccountNumberPipe],
  template: `
  <h1>{{ 'adm.teller.title' | t }}</h1>
  <p class="muted">{{ 'adm.teller.hint' | t }}</p>

  <div class="panel">
    <h2>{{ 'adm.teller.find' | t }}</h2>
    <div class="grid">
      <label>{{ 'adm.teller.accountNumber' | t }}
        <input [(ngModel)]="accountNumber" (keyup.enter)="findAccount()" [placeholder]="'adm.teller.accountNumberHint' | t">
      </label>
      <label>{{ 'adm.teller.customerSearch' | t }}
        <input [(ngModel)]="customerSearch" (keyup.enter)="searchCustomers()" [placeholder]="'adm.searchHint' | t">
      </label>
    </div>
    <div>
      <button class="action" (click)="findAccount()" [disabled]="finding || !accountNumber.trim()">{{ 'adm.teller.openAccount' | t }}</button>
      <button class="action" (click)="searchCustomers()" [disabled]="finding || !customerSearch.trim()">{{ 'adm.search' | t }}</button>
    </div>
    <p class="error" *ngIf="findError">{{ findError | t }}</p>

    <div class="table-scroll" *ngIf="customers.length > 0"><table class="table">
      <thead><tr>
        <th>{{ 'adm.name' | t }}</th><th>{{ 'adm.email' | t }}</th><th>{{ 'adm.teller.accounts' | t }}</th>
      </tr></thead>
      <tbody>
        <tr *ngFor="let c of customers">
          <td>{{ c.firstName }} {{ c.lastName }}<div class="muted">{{ c.username }}</div></td>
          <td>{{ c.email }}</td>
          <td><button class="action" (click)="openCustomer(c)">{{ 'adm.teller.showAccounts' | t }}</button></td>
        </tr>
      </tbody>
    </table></div>

    <div *ngIf="customerAccounts.length > 0">
      <h2>{{ 'adm.teller.accountsOf' | t }} {{ selectedCustomer }}</h2>
      <div class="table-scroll"><table class="table">
        <thead><tr>
          <th>{{ 'adm.number' | t }}</th><th>{{ 'adm.type' | t }}</th><th>{{ 'adm.balance' | t }}</th><th></th>
        </tr></thead>
        <tbody>
          <tr *ngFor="let a of customerAccounts" [class.picked]="!!account && account.id === a.id">
            <td class="num">{{ a.accountNumber | acctNo }}</td>
            <td>{{ a.accountType | label:'accountType' }}</td>
            <td class="num">{{ a.balance | money }}</td>
            <td><button class="action" (click)="chooseAccount(a)">{{ 'adm.teller.choose' | t }}</button></td>
          </tr>
        </tbody>
      </table></div>
    </div>
  </div>

  <div class="panel" *ngIf="account">
    <h2>{{ 'adm.teller.post' | t }}</h2>
    <p class="muted" *ngIf="selectedCustomer">{{ 'adm.teller.postingInto' | t }}: {{ selectedCustomer }} · <span class="num">{{ account.accountNumber | acctNo }}</span> · {{ account.balance | money }}</p>
    <div class="grid">
      <label>{{ 'adm.teller.source' | t }}
        <select [(ngModel)]="source" (ngModelChange)="formChanged()">
          <option value="CASH">{{ 'txnSource.cash' | t }}</option>
          <option value="CHEQUE">{{ 'txnSource.cheque' | t }}</option>
          <option value="INCOMING_TRANSFER">{{ 'txnSource.incoming_transfer' | t }}</option>
        </select>
      </label>
      <label>{{ 'adm.amount' | t }}
        <input type="number" min="0.01" step="0.01" [(ngModel)]="amount" (ngModelChange)="formChanged()">
      </label>
      <label>{{ 'adm.teller.reference' | t }}
        <input [(ngModel)]="reference" (ngModelChange)="formChanged()" [placeholder]="'adm.teller.referenceHint' | t">
      </label>
      <label>{{ 'adm.teller.narration' | t }}
        <input [(ngModel)]="narration" (ngModelChange)="formChanged()">
      </label>
    </div>
    <button class="action" (click)="post()" [disabled]="posting || !valid">{{ 'adm.teller.postAction' | t }}</button>
    <p class="error" *ngIf="postError">{{ postError | t }}</p>
    <p class="error" *ngIf="postErrorText">{{ postErrorText }}</p>

    <div class="receipt" *ngIf="receipt">
      <div class="receipt-head">
        <strong>{{ 'adm.teller.posted' | t }}</strong>
        <span class="badge ok">{{ receipt.status | label:'txnStatus' }}</span>
      </div>
      <dl>
        <dt>{{ 'adm.teller.entry' | t }}</dt><dd class="num">{{ receipt.entryNumber }}</dd>
        <dt>{{ 'adm.teller.reference' | t }}</dt><dd class="num">{{ receipt.reference }}</dd>
        <dt>{{ 'adm.teller.source' | t }}</dt><dd>{{ receipt.source | label:'txnSource' }}</dd>
        <dt>{{ 'adm.amount' | t }}</dt><dd class="num">{{ receipt.amount | money }}</dd>
        <dt>{{ 'adm.teller.debit' | t }}</dt><dd class="num">{{ debitLeg }}</dd>
        <dt>{{ 'adm.teller.credit' | t }}</dt><dd class="num">{{ creditLeg }}</dd>
        <dt>{{ 'adm.teller.newBalance' | t }}</dt><dd class="num">{{ receipt.balanceAfter | money }}</dd>
        <dt>{{ 'adm.actor' | t }}</dt><dd>{{ receipt.operator }}</dd>
        <dt>{{ 'common.date' | t }}</dt><dd class="num">{{ receipt.postedAt | localDate:'datetime' }}</dd>
      </dl>
    </div>
  </div>
  <div class="panel" *ngIf="account">
    <h2>{{ 'adm.teller.withdrawalTitle' | t }}</h2>
    <p class="muted" *ngIf="selectedCustomer">{{ 'adm.teller.postingInto' | t }}: {{ selectedCustomer }} · <span class="num">{{ account.accountNumber | acctNo }}</span> · {{ account.balance | money }}</p>
    <p class="muted">{{ 'adm.teller.withdrawalHint' | t }}</p>
    <div class="grid">
      <label>{{ 'adm.teller.withdrawalAmount' | t }}
        <input type="number" min="0.01" step="0.01" [(ngModel)]="withdrawalAmount" (ngModelChange)="withdrawalChanged()">
      </label>
      <label>{{ 'adm.teller.withdrawalReference' | t }}
        <input [(ngModel)]="withdrawalReference" (ngModelChange)="withdrawalChanged()" [placeholder]="'adm.teller.withdrawalReferenceHint' | t">
      </label>
      <label>{{ 'adm.teller.withdrawalNarration' | t }}
        <input [(ngModel)]="withdrawalNarration" (ngModelChange)="withdrawalChanged()">
      </label>
    </div>
    <button class="action danger" (click)="withdraw()" [disabled]="withdrawing || !withdrawalValid">{{ 'adm.teller.withdrawalAction' | t }}</button>
    <p class="error" *ngIf="withdrawalError">{{ withdrawalError | t }}</p>
    <p class="error" *ngIf="withdrawalErrorText">{{ withdrawalErrorText }}</p>
    <div class="receipt" *ngIf="withdrawalReceipt">
      <div class="receipt-head">
        <strong>{{ 'adm.teller.withdrawalPosted' | t }}</strong>
        <span class="badge ok">{{ withdrawalReceipt.status | label:'txnStatus' }}</span>
      </div>
      <dl>
        <dt>{{ 'adm.teller.entry' | t }}</dt><dd class="num">{{ withdrawalReceipt.entryNumber }}</dd>
        <dt>{{ 'adm.teller.reference' | t }}</dt><dd class="num">{{ withdrawalReceipt.reference }}</dd>
        <dt>{{ 'adm.amount' | t }}</dt><dd class="num">{{ withdrawalReceipt.amount | money }}</dd>
        <dt>{{ 'adm.teller.debit' | t }}</dt><dd class="num">{{ withdrawalReceipt.accountNumber | acctNo }}</dd>
        <dt>{{ 'adm.teller.credit' | t }}</dt><dd class="num">{{ withdrawalCashLeg }}</dd>
        <dt>{{ 'adm.teller.newBalance' | t }}</dt><dd class="num">{{ withdrawalReceipt.balanceAfter | money }}</dd>
        <dt>{{ 'adm.actor' | t }}</dt><dd>{{ withdrawalReceipt.operator }}</dd>
        <dt>{{ 'common.date' | t }}</dt><dd class="num">{{ withdrawalReceipt.postedAt | localDate:'datetime' }}</dd>
      </dl>
    </div>
  </div>

  <div class="panel" *ngIf="account">
    <h2>{{ 'adm.teller.withdrawals' | t }}</h2>
    <div class="table-scroll" *ngIf="withdrawals.length > 0"><table class="table">
      <thead><tr>
        <th>{{ 'common.date' | t }}</th><th>{{ 'adm.teller.reference' | t }}</th>
        <th>{{ 'adm.amount' | t }}</th><th>{{ 'adm.status' | t }}</th>
        <th>{{ 'adm.actor' | t }}</th><th>{{ 'adm.teller.entry' | t }}</th>
      </tr></thead>
      <tbody>
        <tr *ngFor="let w of withdrawals">
          <td class="num">{{ w.postedAt | localDate:'datetime' }}</td>
          <td class="num">{{ w.reference }}</td>
          <td class="num">{{ w.amount | money }}</td>
          <td><span class="badge" [class.off]="w.status !== 'COMPLETED'">{{ w.status | label:'txnStatus' }}</span></td>
          <td>{{ w.operator }}</td>
          <td class="num">{{ w.entryNumber }}</td>
        </tr>
      </tbody>
    </table></div>
    <p class="muted" *ngIf="withdrawals.length === 0">{{ 'adm.teller.noWithdrawals' | t }}</p>
  </div>

  <div class="panel" *ngIf="treasury">
    <h2>{{ 'adm.teller.treasury' | t }}</h2>
    <p class="muted">{{ 'adm.teller.treasuryHint' | t }}</p>
    <div class="table-scroll"><table class="table">
      <thead><tr>
        <th>{{ 'adm.teller.treasuryAccount' | t }}</th><th>{{ 'adm.teller.debits' | t }}</th>
        <th>{{ 'adm.teller.credits' | t }}</th><th>{{ 'adm.balance' | t }}</th>
      </tr></thead>
      <tbody>
        <tr *ngFor="let p of treasury.accounts">
          <td class="num">{{ p.code }}</td>
          <td class="num">{{ p.debits | money }}</td>
          <td class="num">{{ p.credits | money }}</td>
          <td class="num">{{ p.balance | money }}</td>
        </tr>
        <tr>
          <td><strong>{{ 'adm.teller.customerLiability' | t }}</strong></td>
          <td></td><td></td>
          <td class="num"><strong>{{ treasury.customerLiability | money }}</strong></td>
        </tr>
      </tbody>
    </table></div>
  </div>

  <div class="panel" *ngIf="account">
    <h2>{{ 'adm.teller.postings' | t }}</h2>
    <div class="table-scroll" *ngIf="deposits.length > 0"><table class="table postings">
      <thead><tr>
        <th>{{ 'common.date' | t }}</th><th>{{ 'adm.teller.source' | t }}</th><th>{{ 'adm.teller.reference' | t }}</th>
        <th>{{ 'adm.amount' | t }}</th><th>{{ 'adm.status' | t }}</th><th>{{ 'adm.actor' | t }}</th>
        <th>{{ 'adm.teller.entry' | t }}</th><th>{{ 'adm.teller.note' | t }}</th>
      </tr></thead>
      <tbody>
        <tr *ngFor="let d of deposits">
          <td class="num">{{ d.postedAt | localDate:'datetime' }}</td>
          <td>{{ d.source | label:'txnSource' }}</td>
          <td class="num">{{ d.reference }}</td>
          <td class="num">{{ d.amount | money }}</td>
          <td><span class="badge" [class.off]="d.status !== 'COMPLETED'">{{ d.status | label:'txnStatus' }}</span></td>
          <td>{{ d.operator }}</td>
          <td class="num">{{ d.entryNumber }}</td>
          <td>
            <ng-container *ngIf="d.status === 'COMPLETED' && !d.reversalOf">
              <div class="note-cell">
                <textarea [(ngModel)]="reasons[d.transactionId]" [name]="'reason' + d.transactionId" rows="2"
                          [placeholder]="'adm.reasonHint' | t" [title]="reasons[d.transactionId] || ''"></textarea>
                <button class="action danger" (click)="askReverse(d)" [disabled]="reversing">{{ 'adm.teller.reverse' | t }}</button>
              </div>
            </ng-container>
            <span class="muted" *ngIf="d.reversalOf">{{ 'adm.teller.reversalOf' | t }} {{ d.reversalOf }}</span>
          </td>
        </tr>
      </tbody>
    </table></div>
    <p class="muted" *ngIf="deposits.length === 0">{{ 'adm.teller.noPostings' | t }}</p>
    <div class="confirm" *ngIf="pendingReversal">
      <strong>{{ 'adm.teller.confirmReverse' | t }}</strong>
      <dl>
        <dt>{{ 'adm.amount' | t }}</dt><dd class="num">{{ pendingReversal.amount | money }}</dd>
        <dt>{{ 'adm.teller.account' | t }}</dt><dd class="num">{{ account?.accountNumber | acctNo }}</dd>
        <dt>{{ 'adm.teller.reference' | t }}</dt><dd class="num">{{ pendingReversal.reference }}</dd>
        <dt>{{ 'adm.teller.entry' | t }}</dt><dd class="num">{{ pendingReversal.entryNumber }}</dd>
        <dt>{{ 'adm.reason' | t }}</dt><dd>{{ pendingReason }}</dd>
      </dl>
      <p class="muted">{{ 'adm.teller.confirmReverseHint' | t }}</p>
      <div class="actions">
        <button class="action danger" (click)="reverse(pendingReversal)" [disabled]="reversing">{{ 'common.confirm' | t }}</button>
        <button class="action" (click)="cancelReverse()" [disabled]="reversing">{{ 'common.cancel' | t }}</button>
      </div>
    </div>
    <p class="error" *ngIf="reverseError">{{ reverseError | t }}</p>
    <p class="success" *ngIf="reversed">{{ reversed | t }}</p>
  </div>`,
  styles: [`
    :host { display: block; }
    .picked { background: var(--brand-soft); }
    .table-scroll { overflow-x: auto; }
    .receipt { margin-top: 14px; border: 1px solid var(--border-strong); border-radius: 12px; padding: 14px 16px; background: var(--surface-2); }
    .receipt-head { display: flex; align-items: center; gap: 10px; margin-bottom: 8px; }
    .receipt dl { display: grid; grid-template-columns: minmax(120px, max-content) 1fr; gap: 6px 16px; margin: 0; font-size: 14px; }
    .receipt dt { color: var(--muted); }
    @media (max-width: 440px) {
      .receipt dl { grid-template-columns: 1fr; gap: 2px 0; }
      .receipt dd { margin: 0 0 6px; }
    }
    .receipt dd { margin: 0; }
    .postings td.num { white-space: nowrap; }
    /* The note is free text of any length: it wraps instead of being cut, and the whole of it stays
       with the button that acts on it, on whichever side the row starts. */
    .note-cell { display: flex; gap: 8px; align-items: flex-start; justify-content: flex-start; flex-wrap: wrap; }
    .note-cell textarea { width: 168px; max-width: 100%; font: inherit; line-height: 1.35; padding: 6px 8px;
      border: 1px solid var(--border-strong); border-radius: 8px; background: var(--surface); color: inherit;
      resize: vertical; overflow-wrap: anywhere; }
    /* Clear of the row above it: this is a decision, not part of the postings table. */
    .confirm { margin-top: 20px; border: 1px solid var(--danger, #b42318); border-radius: 12px; padding: 12px 16px; background: var(--surface-2); width: fit-content; max-width: 100%; }
    /* A label and its value are read as one line, so they sit together and the pair starts at the edge. */
    .confirm dl { display: grid; grid-template-columns: max-content max-content; gap: 4px 10px; margin: 8px 0; font-size: 14px; justify-content: start; }
    .confirm dt { color: var(--muted); }
    .confirm dd { margin: 0; }
    .confirm p { margin: 8px 0; max-width: 46ch; }
    .confirm .actions { display: flex; gap: 8px; flex-wrap: wrap; }
  `]
})
export class AdminTellerComponent implements OnInit {
  private admin = inject(AdminService);

  accountNumber = '';
  customerSearch = '';
  customers: AdminCustomer[] = [];
  customerAccounts: AdminAccount[] = [];
  selectedCustomer = '';
  account: AdminAccount | null = null;
  finding = false;
  findError = '';

  source = 'CASH';
  amount: number | null = null;
  reference = '';
  narration = '';
  posting = false;
  postError = '';
  postErrorText = '';
  receipt: TellerDeposit | null = null;
  private idempotencyKey = '';
  withdrawalAmount: number | null = null;
  withdrawalReference = '';
  withdrawalNarration = '';
  withdrawing = false;
  withdrawalError = '';
  withdrawalErrorText = '';
  withdrawalReceipt: TellerWithdrawal | null = null;
  withdrawals: TellerWithdrawal[] = [];
  private withdrawalIdempotencyKey = '';

  treasury: TreasurySnapshot | null = null;
  deposits: TellerDeposit[] = [];
  reasons: Record<string, string> = {};
  reversing = false;
  pendingReversal: TellerDeposit | null = null;
  pendingReason = '';
  reverseError = '';
  reversed = '';

  ngOnInit() {
    this.loadTreasury();
  }

  get valid(): boolean {
    return !!this.account && !!this.amount && this.amount > 0 && this.reference.trim().length > 0;
  }

  get debitLeg(): string {
    if (!this.receipt) {
      return '';
    }
    return this.receipt.source === 'CHEQUE'
      ? 'CHEQUE-CLEARING'
      : this.receipt.source === 'INCOMING_TRANSFER' ? 'INCOMING-TRANSFER-CLEARING' : 'CASH-AT-BRANCH';
  }

  get withdrawalValid(): boolean {
    return !!this.account && !!this.withdrawalAmount && this.withdrawalAmount > 0
      && this.withdrawalReference.trim().length > 0;
  }

  get withdrawalCashLeg(): string {
    return 'CASH-AT-BRANCH';
  }

  get creditLeg(): string {
    return this.receipt?.accountNumber ? this.receipt.accountNumber : '';
  }

  findAccount() {
    const number = this.accountNumber.trim();
    if (!number || this.finding) {
      return;
    }
    this.finding = true;
    this.findError = '';
    this.customers = [];
    this.admin.tellerAccount(number).subscribe({
      next: account => {
        this.finding = false;
        this.customerAccounts = [account];
        this.selectedCustomer = '';
        this.chooseAccount(account);
      },
      error: e => {
        this.finding = false;
        this.findError = errorKey(e);
      }
    });
  }

  searchCustomers() {
    const search = this.customerSearch.trim();
    if (!search || this.finding) {
      return;
    }
    this.finding = true;
    this.findError = '';
    this.admin.customers(search).subscribe({
      next: page => {
        this.finding = false;
        this.customers = page.content;
        if (this.customers.length === 0) {
          this.findError = 'adm.teller.noCustomer';
        }
      },
      error: e => {
        this.finding = false;
        this.findError = errorKey(e);
      }
    });
  }

  openCustomer(customer: AdminCustomer) {
    this.findError = '';
    this.admin.customerFile(customer.id).subscribe({
      next: file => {
        this.selectedCustomer = `${customer.firstName} ${customer.lastName}`;
        this.customerAccounts = file.accounts;
        this.account = null;
        this.receipt = null;
        this.withdrawalReceipt = null;
        this.withdrawals = [];
      },
      error: e => this.findError = errorKey(e)
    });
  }

  chooseAccount(account: AdminAccount) {
    this.account = account;
    this.receipt = null;
    this.withdrawalReceipt = null;
    this.deposits = [];
    this.withdrawals = [];
    this.withdrawalError = '';
    this.withdrawalErrorText = '';
    this.postError = '';
    this.postErrorText = '';
    this.idempotencyKey = '';
    this.reversed = '';
    this.withdrawalAmount = null;
    this.withdrawalReference = '';
    this.withdrawalNarration = '';
    this.withdrawalIdempotencyKey = '';
    this.loadDeposits();
    this.loadWithdrawals();
  }

  formChanged() {
    this.idempotencyKey = '';
  }

  withdrawalChanged() {
    this.withdrawalIdempotencyKey = '';
    this.withdrawalError = '';
    this.withdrawalErrorText = '';
  }

  withdraw() {
    if (!this.withdrawalValid || this.withdrawing || !this.account) {
      return;
    }
    this.withdrawing = true;
    this.withdrawalError = '';
    this.withdrawalErrorText = '';
    if (!this.withdrawalIdempotencyKey) {
      this.withdrawalIdempotencyKey = crypto.randomUUID();
    }
    this.admin.postTellerWithdrawal({
      accountId: this.account.id,
      amount: Number(this.withdrawalAmount),
      reference: this.withdrawalReference.trim(),
      narration: this.withdrawalNarration.trim()
    }, this.withdrawalIdempotencyKey).subscribe({
      next: posted => {
        this.withdrawing = false;
        this.withdrawalReceipt = posted;
        this.withdrawalAmount = null;
        this.withdrawalReference = '';
        this.withdrawalNarration = '';
        this.withdrawalIdempotencyKey = '';
        this.reloadAccount();
        this.loadDeposits();
        this.loadWithdrawals();
        this.loadTreasury();
      },
      error: e => {
        this.withdrawing = false;
        this.withdrawalError = errorKey(e);
        this.withdrawalErrorText = (e && e.error && e.error.message) ? e.error.message : '';
      }
    });
  }

  post() {
    if (!this.valid || this.posting || !this.account) {
      return;
    }
    this.posting = true;
    this.postError = '';
    this.postErrorText = '';
    if (!this.idempotencyKey) {
      this.idempotencyKey = crypto.randomUUID();
    }
    this.admin.postTellerDeposit({
      accountId: this.account.id,
      amount: Number(this.amount),
      source: this.source,
      reference: this.reference.trim(),
      narration: this.narration.trim()
    }, this.idempotencyKey).subscribe({
      next: posted => {
        this.posting = false;
        this.receipt = posted;
        this.amount = null;
        this.reference = '';
        this.narration = '';
        this.idempotencyKey = '';
        this.reloadAccount();
        this.loadDeposits();
        this.loadTreasury();
      },
      error: e => {
        this.posting = false;
        this.postError = errorKey(e);
        this.postErrorText = (e && e.error && e.error.message) ? e.error.message : '';
      }
    });
  }

  /** A reversal takes money back out of an account, so the row is read back before it is posted. */
  askReverse(deposit: TellerDeposit) {
    const reason = (this.reasons[deposit.transactionId] || '').trim();
    this.reverseError = '';
    this.reversed = '';
    if (!reason) {
      this.reverseError = 'adm.reasonRequired';
      return;
    }
    this.pendingReason = reason;
    this.pendingReversal = deposit;
  }

  cancelReverse() {
    this.pendingReversal = null;
    this.pendingReason = '';
  }

  reverse(deposit: TellerDeposit) {
    const reason = this.pendingReason.trim();
    if (!reason) {
      this.reverseError = 'adm.reasonRequired';
      return;
    }
    this.reversing = true;
    this.admin.reverseTellerDeposit(deposit.transactionId, reason).subscribe({
      next: () => {
        this.reversing = false;
        this.reversed = 'adm.teller.reversed';
        this.reasons[deposit.transactionId] = '';
        this.pendingReversal = null;
        this.pendingReason = '';
        this.reloadAccount();
        this.loadDeposits();
        this.loadTreasury();
      },
      error: e => {
        this.reversing = false;
        this.reverseError = errorKey(e);
      }
    });
  }

  private reloadAccount() {
    if (!this.account) {
      return;
    }
    this.admin.tellerAccount(this.account.accountNumber).subscribe({
      next: account => {
        this.account = account;
        this.customerAccounts = this.customerAccounts.map(a => a.id === account.id ? account : a);
      },
      error: () => undefined
    });
  }

  private loadDeposits() {
    if (!this.account) {
      return;
    }
    this.admin.tellerDeposits(this.account.id).subscribe({
      next: page => this.deposits = page.content,
      error: e => this.reverseError = errorKey(e)
    });
  }

  private loadWithdrawals() {
    if (!this.account) {
      this.withdrawals = [];
      return;
    }
    this.admin.tellerWithdrawals(this.account.id).subscribe({
      next: page => this.withdrawals = page.content,
      error: e => this.withdrawalError = errorKey(e)
    });
  }

  private loadTreasury() {
    this.admin.treasury().subscribe({
      next: snapshot => this.treasury = snapshot,
      error: () => this.treasury = null
    });
  }
}
