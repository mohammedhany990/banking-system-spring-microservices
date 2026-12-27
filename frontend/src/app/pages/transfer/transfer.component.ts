import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { AuthService } from '../../core/auth.service';
import { BankingService, Account, Beneficiary, TransferLimits } from '../../core/banking.service';
import { TranslatePipe } from '../../core/translate.pipe';
import { LabelPipe } from '../../core/label.pipe';
import { MoneyPipe, AccountNumberPipe } from '../../core/local-format.pipe';
import { errorKey } from '../../core/api-error';
import { ProblemReferenceComponent } from '../../core/problem-reference.component';

@Component({
  selector: 'app-transfer',
  standalone: true,
  imports: [CommonModule, FormsModule, TranslatePipe, LabelPipe, MoneyPipe, AccountNumberPipe, ProblemReferenceComponent],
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
  </div>`
})
export class TransferComponent implements OnInit {
  private auth = inject(AuthService);
  private banking = inject(BankingService);

  accounts: Account[] = [];
  beneficiaries: Beneficiary[] = [];
  mode: 'transfer' | 'deposit' | 'withdraw' | 'toAccount' = 'transfer';
  limits: TransferLimits | null = null;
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
  }

  submit() {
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
          ? this.banking.transferToAccount(this.fromAccountId!, this.toAccountNumber.trim(), amount, this.description, key)
          : this.banking.transfer(this.fromAccountId!, this.toAccountId!, amount, this.description, key);
    op.subscribe({
      next: () => {
        this.busy = false;
        this.doneMsg = this.mode === 'transfer' || this.mode === 'toAccount' ? 'transfer.sent' : 'transfer.done';
        this.amount = null;
        this.description = '';
        this.reload();
      },
      error: e => {
        this.busy = false;
        this.error = errorKey(e);
      }
    });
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
    this.banking.deleteBeneficiary(id).subscribe(() =>
      this.banking.listBeneficiaries().subscribe(b => this.beneficiaries = b));
  }
}
