import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { AuthService } from '../../core/auth.service';
import { BankingService, Account, Beneficiary, TransferLimits, ScheduledTransfer, TransferRow, TransferConfirmation } from '../../core/banking.service';
import { TranslatePipe } from '../../core/translate.pipe';
import { TranslateService } from '../../core/translate.service';
import { LabelPipe } from '../../core/label.pipe';
import { MoneyPipe, AccountNumberPipe, LocalDatePipe } from '../../core/local-format.pipe';
import { errorKey } from '../../core/api-error';
import { ProblemReferenceComponent } from '../../core/problem-reference.component';

/** How many rows the transfer history asks for at a time. */
const TRANSFER_PAGE_SIZE = 10;
/** Codes that mean the challenge on screen is finished and only a new one can be used. */
const DEAD_CODE_ERRORS = ['error.transfer_code_used', 'error.transfer_code_expired'];

@Component({
  selector: 'app-transfer',
  standalone: true,
  imports: [CommonModule, FormsModule, TranslatePipe, LabelPipe, MoneyPipe, AccountNumberPipe, LocalDatePipe, ProblemReferenceComponent],
  template: `
  <h1>{{ 'transfer.title' | t }}</h1>

  <div class="panel">
    <h2>{{ 'transfer.new' | t }}</h2>
    <div class="tabs">
      <button class="tab" [class.on]="mode === 'transfer'" (click)="setMode('transfer')">{{ 'transfer.send' | t }}</button>
      <button class="tab" [class.on]="mode === 'deposit'" (click)="setMode('deposit')">{{ 'transfer.deposit' | t }}</button>
      <button class="tab" [class.on]="mode === 'withdraw'" (click)="setMode('withdraw')">{{ 'transfer.withdraw' | t }}</button>
      <button class="tab" [class.on]="mode === 'toAccount'" (click)="setMode('toAccount')">{{ 'transfer.toAccountNumber' | t }}</button>
    </div>

    <label>{{ (mode === 'transfer' ? 'common.from' : 'common.account') | t }}
      <select [(ngModel)]="fromAccountId">
        <option *ngFor="let a of activeAccounts" [ngValue]="a.id">{{ a.accountType | label:'accountType' }} · {{ a.accountNumber | acctNo }} ({{ a.balance | money }})</option>
      </select>
    </label>

    <label *ngIf="mode === 'toAccount'">{{ 'transfer.destinationAccount' | t }}
      <input [(ngModel)]="toAccountNumber" [placeholder]="'transfer.destinationHint' | t">
    </label>

    <label *ngIf="mode === 'transfer'">{{ 'common.to' | t }}
      <select [(ngModel)]="toAccountId">
        <option *ngFor="let a of otherAccounts" [ngValue]="a.id">{{ 'transfer.toMyAccount' | t }}: {{ a.accountType | label:'accountType' }} · {{ a.accountNumber | acctNo }}</option>
        <option *ngFor="let b of beneficiaries" [ngValue]="b.accountId">{{ b.nickname }} · {{ b.accountNumber | acctNo }}</option>
      </select>
    </label>

    <label>{{ 'common.amount' | t }}<input type="number" min="0.01" step="0.01" [(ngModel)]="amount"></label>
    <p class="muted" *ngIf="limits && limits.dailyRemaining !== null">
      {{ 'limits.leftToday' | t }}: <span class="num">{{ limits.dailyRemaining | money }}</span>
    </p>
    <label>{{ 'common.description' | t }}<input [(ngModel)]="description"></label>
    <label *ngIf="mode === 'transfer' || mode === 'toAccount'" class="check-row">
      <input type="checkbox" [(ngModel)]="sendLater"> {{ 'scheduled.sendLater' | t }}
    </label>
    <label *ngIf="sendLater && (mode === 'transfer' || mode === 'toAccount')">{{ 'scheduled.when' | t }}
      <input type="date" [(ngModel)]="laterDate">
    </label>
    <label *ngIf="confirmation">{{ 'transfer.code' | t }}
      <input inputmode="numeric" autocomplete="one-time-code" [(ngModel)]="transferCode">
    </label>
    <p class="muted" *ngIf="confirmation">{{ 'transfer.codeSent' | t }}</p>
    <button class="link" *ngIf="confirmation" (click)="requestCode()" [disabled]="requestingCode">
      {{ 'transfer.codeResend' | t }}
    </button>
    <button (click)="submit()" [disabled]="busy || !valid">{{ 'common.submit' | t }}</button>
    <div class="success" *ngIf="doneMsg">{{ doneMsg | t }}</div>
    <div class="error" *ngIf="error">{{ error | t }}</div>
    <app-problem-reference></app-problem-reference>
  </div>

  <div class="panel">
    <h2>{{ 'transfer.beneficiaries' | t }}</h2>
    <div class="form-row">
      <label>{{ 'transfer.nickname' | t }}<input [(ngModel)]="benNickname"></label>
      <label>{{ 'transfer.accountNumber' | t }}<input [(ngModel)]="benAccountNumber"></label>
      <button class="inline-btn" (click)="addBeneficiary()" [disabled]="!benNickname || !benAccountNumber">{{ 'transfer.addBeneficiary' | t }}</button>
    </div>
    <div class="success" *ngIf="benSaved">{{ 'transfer.beneficiarySaved' | t }}</div>
    <div class="error" *ngIf="benError">{{ benError | t }}</div>
    <app-problem-reference></app-problem-reference>
    <div class="row-between" *ngFor="let b of beneficiaries">
      <span>{{ b.nickname }} <span class="muted">· {{ b.accountNumber | acctNo }}</span></span>
      <button class="link" (click)="removeBeneficiary(b.id)">{{ 'common.delete' | t }}</button>
    </div>
    <p class="muted" *ngIf="beneficiaries.length === 0">{{ 'common.none' | t }}</p>
  </div>

  <div class="panel">
    <h2>{{ 'scheduled.title' | t }}</h2>
    <div class="success" *ngIf="scheduledMsg">{{ scheduledMsg | t }}</div>
    <div class="error" *ngIf="scheduledError">{{ scheduledError | t }}</div>
    <div class="row-between" *ngFor="let s of scheduled">
      <span>
        <span class="num">{{ s.amount | money }}</span>
        <span class="muted"> · {{ s.toAccountNumber | acctNo }} · {{ 'scheduled.executesOn' | t }} {{ s.executeOn | localDate }}</span>
        <span class="muted" *ngIf="s.description"> · {{ s.description }}</span>
        <span class="neg small-text" *ngIf="s.status === 'FAILED' && reason(s.failureReason)"> · {{ 'scheduled.reason' | t }}: {{ reason(s.failureReason) }}</span>
      </span>
      <span>
        <span class="badge" [class.off]="s.status !== 'EXECUTED'">{{ s.status | label:'scheduledStatus' }}</span>
        <button class="link" *ngIf="s.status === 'SCHEDULED'" (click)="cancelScheduled(s.id)">{{ 'scheduled.cancel' | t }}</button>
      </span>
    </div>
    <p class="muted" *ngIf="scheduled.length === 0">{{ 'scheduled.none' | t }}</p>
  </div>

  <div class="panel">
    <h2>{{ 'transfers.history' | t }}</h2>
    <div class="error" *ngIf="transfersError">{{ transfersError | t }}</div>
    <div class="row-between tx-transfer" *ngFor="let row of transfers">
      <span>
        <span class="badge" [class.off]="row.direction !== 'OUT'">{{ row.direction | label:'direction' }}</span>
        <span class="num">{{ row.amount | money }}</span>
        <span class="muted" *ngIf="row.counterpartyAccountNumber"> · <span class="num">{{ row.counterpartyAccountNumber }}</span></span>
        <span class="muted"> · {{ row.transactionDate | localDate:'datetime' }}</span>
      </span>
      <span class="badge" [class.off]="row.status !== 'COMPLETED'">{{ row.status | label:'txnStatus' }}</span>
    </div>
    <p class="muted" *ngIf="transfers.length === 0 && !transfersError">{{ 'common.none' | t }}</p>
    <div class="pager" *ngIf="transferHasMore">
      <button class="inline-btn" (click)="loadMoreTransfers()">{{ 'transfers.loadMore' | t }}</button>
    </div>
  </div>`
})
export class TransferComponent implements OnInit {
  private auth = inject(AuthService);
  private banking = inject(BankingService);
  private translate = inject(TranslateService);

  accounts: Account[] = [];
  beneficiaries: Beneficiary[] = [];
  mode: 'transfer' | 'deposit' | 'withdraw' | 'toAccount' = 'transfer';
  limits: TransferLimits | null = null;
  scheduled: ScheduledTransfer[] = [];
  confirmation: TransferConfirmation | null = null;
  transferCode = '';
  requestingCode = false;
  transfers: TransferRow[] = [];
  transfersError = '';
  transferPage = 0;
  transferHasMore = false;
  sendLater = false;
  laterDate = '';
  scheduledMsg = '';
  scheduledError = '';
  fromAccountId: number | null = null;
  toAccountId: number | null = null;
  toAccountNumber = '';
  amount: number | null = null;
  description = '';
  busy = false;
  doneMsg = '';
  error = '';
  benNickname = '';
  benAccountNumber = '';
  benSaved = false;
  benError = '';

  get activeAccounts(): Account[] {
    return this.accounts.filter(a => a.active);
  }

  get otherAccounts(): Account[] {
    return this.activeAccounts.filter(a => a.id !== this.fromAccountId);
  }

  get valid(): boolean {
    if (!this.fromAccountId || !this.amount || this.amount <= 0) { return false; }
    if (this.mode === 'transfer') { return !!this.toAccountId; }
    if (this.mode === 'toAccount') { return this.toAccountNumber.trim().length > 0; }
    return true;
  }

  ngOnInit() {
    this.reload();
  }

  setMode(m: 'transfer' | 'deposit' | 'withdraw' | 'toAccount') {
    this.mode = m;
    this.doneMsg = '';
    this.error = '';
    this.confirmation = null;
    this.transferCode = '';
  }

  reload() {
    const cid = this.auth.customerId;
    if (cid) {
      this.banking.getMyAccounts(cid).subscribe(a => { this.accounts = a; const first = a.find(x => x.active); if (first && !this.fromAccountId) { this.fromAccountId = first.id; } });
    }
    this.banking.listBeneficiaries().subscribe(b => this.beneficiaries = b);
    this.banking.transferLimits().subscribe({
      next: limits => this.limits = limits,
      error: () => this.limits = null
    });
    this.banking.scheduledTransfers().subscribe({
      next: list => this.scheduled = list,
      error: e => this.scheduledError = errorKey(e)
    });
    this.transferPage = 0;
    this.loadTransfers(false);
  }

  /** The history is a page at a time: the first one here, older ones on request. */
  private loadTransfers(append: boolean) {
    this.transfersError = '';
    this.banking.transfers(this.transferPage, TRANSFER_PAGE_SIZE).subscribe({
      next: found => {
        this.transfers = append ? [...this.transfers, ...found.content] : found.content;
        this.transferHasMore = found.number + 1 < found.totalPages;
      },
      error: e => this.transfersError = errorKey(e)
    });
  }

  loadMoreTransfers() {
    this.transferPage++;
    this.loadTransfers(true);
  }

  submit() {
    if (this.sendLater && (this.mode === 'transfer' || this.mode === 'toAccount')) {
      this.schedule();
      return;
    }
    this.busy = true;
    this.error = '';
    this.doneMsg = '';
    const key = crypto.randomUUID();
    const amount = Number(this.amount);
    const op = this.mode === 'deposit'
      ? this.banking.deposit(this.fromAccountId!, amount, this.description, key)
      : this.mode === 'withdraw'
        ? this.banking.withdraw(this.fromAccountId!, amount, this.description, key)
        : this.mode === 'toAccount'
          ? this.banking.transferToAccount(this.fromAccountId!, this.toAccountNumber.trim(), amount, this.description, key, this.code())
          : this.banking.transfer(this.fromAccountId!, this.toAccountId!, amount, this.description, key, this.code());
    op.subscribe({
      next: () => {
        this.busy = false;
        this.confirmation = null;
        this.transferCode = '';
        this.doneMsg = this.mode === 'transfer' || this.mode === 'toAccount' ? 'transfer.sent' : 'transfer.done';
        this.amount = null;
        this.description = '';
        this.reload();
      },
      error: e => {
        this.busy = false;
        this.error = errorKey(e);
        if (this.error === 'error.transfer_confirmation_required' && !this.confirmation) {
          this.requestCode();
        } else if (DEAD_CODE_ERRORS.includes(this.error)) {
          // The code on the screen can never be accepted again (it was used, it expired, or the
          // transfer it was issued for changed). Ask for a new one instead of leaving every
          // further submit answering "already used".
          this.confirmation = null;
          this.transferCode = '';
          this.requestCode();
        }
      }
    });
  }

  private code(): { id: number; code: string } | undefined {
    return this.confirmation && this.transferCode.trim()
      ? { id: this.confirmation.confirmationId, code: this.transferCode.trim() }
      : undefined;
  }

  /** Asks for the code the server says this transfer needs, and says where it went. */
  requestCode() {
    const toAccountNumber = this.destinationNumber();
    if (!this.fromAccountId || !toAccountNumber || !this.amount || this.requestingCode) {
      return;
    }
    this.requestingCode = true;
    this.error = '';
    this.banking.requestTransferConfirmation(this.fromAccountId, toAccountNumber, Number(this.amount),
      this.description).subscribe({
      next: confirmation => {
        this.confirmation = confirmation;
        this.transferCode = '';
        this.requestingCode = false;
      },
      error: e => {
        this.requestingCode = false;
        this.error = errorKey(e);
      }
    });
  }

  /** The destination number of the account picked in the To list, for a transfer dated later. */
  private destinationNumber(): string {
    if (this.mode === 'toAccount') {
      return this.toAccountNumber.trim();
    }
    const own = this.otherAccounts.find(a => a.id === this.toAccountId);
    if (own) {
      return own.accountNumber;
    }
    const saved = this.beneficiaries.find(b => b.accountId === this.toAccountId);
    return saved ? saved.accountNumber : '';
  }

  private schedule() {
    const toAccountNumber = this.destinationNumber();
    if (!this.fromAccountId || !toAccountNumber || !this.amount || !this.laterDate) {
      this.error = 'error.request_invalid';
      return;
    }
    this.busy = true;
    this.error = '';
    this.doneMsg = '';
    this.scheduledMsg = '';
    this.scheduledError = '';
    this.banking.scheduleTransfer(this.fromAccountId, toAccountNumber, Number(this.amount),
      this.description, this.laterDate).subscribe({
      next: () => {
        this.busy = false;
        this.scheduledMsg = 'scheduled.scheduled';
        this.amount = null;
        this.description = '';
        this.sendLater = false;
        this.laterDate = '';
        this.reload();
      },
      error: e => {
        this.busy = false;
        this.error = errorKey(e);
      }
    });
  }

  cancelScheduled(id: number) {
    this.scheduledMsg = '';
    this.scheduledError = '';
    this.banking.cancelScheduledTransfer(id).subscribe({
      next: () => this.reload(),
      error: e => this.scheduledError = errorKey(e)
    });
  }

  /** Why a dated transfer did not go out, in the reader's language; the server sends the code. */
  reason(code: string | null): string {
    if (!code) {
      return '';
    }
    const key = `error.${code.toLowerCase()}`;
    const text = this.translate.t(key);
    return text === key ? '' : text;
  }

  addBeneficiary() {
    this.benSaved = false;
    this.benError = '';
    this.banking.addBeneficiary(this.benAccountNumber, this.benNickname).subscribe({
      next: () => {
        this.benSaved = true;
        this.benNickname = '';
        this.benAccountNumber = '';
        this.banking.listBeneficiaries().subscribe(b => this.beneficiaries = b);
      },
      error: e => this.benError = errorKey(e)
    });
  }

  removeBeneficiary(id: number) {
    this.benError = '';
    this.banking.deleteBeneficiary(id).subscribe({
      next: () => this.banking.listBeneficiaries().subscribe(b => this.beneficiaries = b),
      error: e => this.benError = errorKey(e)
    });
  }
}
