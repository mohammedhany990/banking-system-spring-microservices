import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { AuthService } from '../../core/auth.service';
import { BankingService, Account, BillPayment } from '../../core/banking.service';
import { TranslatePipe } from '../../core/translate.pipe';
import { LabelPipe } from '../../core/label.pipe';
import { LocalDatePipe, MoneyPipe } from '../../core/local-format.pipe';
import { errorKey } from '../../core/api-error';
import { ProblemReferenceComponent } from '../../core/problem-reference.component';
import { NoticeComponent } from '../../core/notice.component';

@Component({
  selector: 'app-bills',
  standalone: true,
  imports: [NoticeComponent, CommonModule, FormsModule, TranslatePipe, LabelPipe, LocalDatePipe, MoneyPipe, ProblemReferenceComponent],
  template: `
  <h1>{{ 'bills.title' | t }}</h1>

  <div class="panel">
    <div class="form-row">
      <label>{{ 'bills.biller' | t }}
        <select [(ngModel)]="billerCode" (ngModelChange)="reset()">
          <option *ngFor="let code of billers" [ngValue]="code">{{ code | label:'biller' }}</option>
        </select>
      </label>
      <label>{{ 'common.account' | t }}
        <select [(ngModel)]="accountId" (ngModelChange)="reset()">
          <option *ngFor="let a of activeAccounts" [ngValue]="a.id">{{ a.accountType | label:'accountType' }} · {{ a.accountNumber }}</option>
        </select>
      </label>
    </div>
    <div class="form-row">
      <label>{{ 'bills.reference' | t }}<input [(ngModel)]="billReference" (ngModelChange)="reset()"></label>
      <label>{{ 'common.amount' | t }}<input type="number" min="0.01" step="0.01" [(ngModel)]="amount" (ngModelChange)="reset()"></label>
    </div>
    <p class="muted" *ngIf="maxAmount">{{ 'bills.limit' | t }} {{ maxAmount | money }}</p>
    <button (click)="ask()" [disabled]="busy || !valid || overLimit">{{ 'bills.pay' | t }}</button>
    <app-notice kind="error" *ngIf="overLimit">{{ 'bills.overLimit' | t }}</app-notice>
    <div class="confirm-row" *ngIf="pending">
      <span class="small-text">{{ 'bills.confirmAsk' | t }}</span>
      <strong>{{ billerCode | label:'biller' }}</strong>
      <strong>{{ billReference }}</strong>
      <strong>{{ amount | money }}</strong>
      <button class="inline-btn" (click)="pay()" [disabled]="busy">{{ 'common.confirm' | t }}</button>
      <button class="link" (click)="pending = false">{{ 'common.cancel' | t }}</button>
    </div>
    <app-notice kind="success" *ngIf="paid">{{ 'bills.paid' | t }}</app-notice>
    <app-notice kind="error" *ngIf="error">{{ error | t }}</app-notice>
    <app-problem-reference></app-problem-reference>
  </div>

  <h2>{{ 'bills.history' | t }}</h2>
  <div class="panel" *ngIf="payments.length > 0; else none">
    <table class="table">
      <thead><tr><th>{{ 'common.date' | t }}</th><th>{{ 'bills.biller' | t }}</th><th>{{ 'bills.reference' | t }}</th><th>{{ 'common.amount' | t }}</th><th>{{ 'common.status' | t }}</th></tr></thead>
      <tbody>
        <tr *ngFor="let p of payments">
          <td>{{ p.paidAt | localDate:'datetime' }}</td>
          <td>{{ p.billerCode | label:'biller' }}</td>
          <td>{{ p.billReference }}</td>
          <td>{{ p.amount | money }}</td>
          <td><span class="badge" [class.off]="p.status !== 'COMPLETED'">{{ p.status | label:'billStatus' }}</span></td>
        </tr>
      </tbody>
    </table>
  </div>
  <ng-template #none><p class="muted">{{ 'common.none' | t }}</p></ng-template>`,
  styles: [`
    .confirm-row { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; margin-top: 12px;
      border: 1px solid var(--border); border-radius: 10px; padding: 10px 14px; }
    .confirm-row .inline-btn { flex: 0 0 auto; width: auto; }
  `]
})
export class BillsComponent implements OnInit {
  private auth = inject(AuthService);
  private banking = inject(BankingService);

  accounts: Account[] = [];
  billers: string[] = [];
  payments: BillPayment[] = [];
  maxAmount = 0;
  billerCode = '';
  accountId: number | null = null;
  billReference = '';
  amount: number | null = null;
  busy = false;
  pending = false;
  paid = false;
  error = '';

  get activeAccounts(): Account[] {
    return this.accounts.filter(a => a.active);
  }

  get valid(): boolean {
    return !!(this.billerCode && this.accountId && this.billReference && this.amount && this.amount > 0);
  }

  get overLimit(): boolean {
    return !!this.amount && this.maxAmount > 0 && this.amount > this.maxAmount;
  }

  ngOnInit() {
    const cid = this.auth.customerId;
    if (cid) {
      this.banking.getMyAccounts(cid).subscribe(a => { this.accounts = a; const first = a.find(x => x.active); if (first && !this.accountId) { this.accountId = first.id; } });
    }
    this.banking.listBillers().subscribe(b => {
      this.billers = b.billers;
      this.maxAmount = b.maxAmount;
      if (!this.billerCode && this.billers.length) { this.billerCode = this.billers[0]; }
    });
    this.load();
  }

  load() {
    this.banking.listBillPayments().subscribe(p => this.payments = p);
  }

  reset() {
    this.pending = false;
    this.error = '';
  }

  ask() {
    if (!this.valid || this.overLimit) {
      return;
    }
    this.error = '';
    this.paid = false;
    this.pending = true;
  }

  pay() {
    this.busy = true;
    this.error = '';
    this.paid = false;
    this.banking.payBill(this.accountId!, this.billerCode, this.billReference, Number(this.amount), crypto.randomUUID())
      .subscribe({
        next: () => {
          this.busy = false;
          this.pending = false;
          this.paid = true;
          this.billReference = '';
          this.amount = null;
          this.load();
        },
        error: e => {
          this.busy = false;
          this.pending = false;
          this.error = errorKey(e);
        }
      });
  }
}
