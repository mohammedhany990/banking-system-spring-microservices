import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { AuthService } from '../../core/auth.service';
import { BankingService, Account, Biller, BillPayment } from '../../core/banking.service';
import { TranslatePipe } from '../../core/translate.pipe';
import { LabelPipe } from '../../core/label.pipe';
import { LocalDatePipe, MoneyPipe } from '../../core/local-format.pipe';
import { errorKey } from '../../core/api-error';
import { ProblemReferenceComponent } from '../../core/problem-reference.component';

@Component({
  selector: 'app-bills',
  standalone: true,
  imports: [CommonModule, FormsModule, TranslatePipe, LabelPipe, LocalDatePipe, MoneyPipe, ProblemReferenceComponent],
  template: `
  <h1>{{ 'bills.title' | t }}</h1>

  <div class="panel">
    <div class="form-row">
      <label>{{ 'bills.biller' | t }}
        <select [(ngModel)]="billerCode">
          <option *ngFor="let b of billers" [ngValue]="b.code">{{ b.name }}</option>
        </select>
      </label>
      <label>{{ 'common.account' | t }}
        <select [(ngModel)]="accountId">
          <option *ngFor="let a of activeAccounts" [ngValue]="a.id">{{ a.accountType | label:'accountType' }} · {{ a.accountNumber }}</option>
        </select>
      </label>
    </div>
    <div class="form-row">
      <label>{{ 'bills.reference' | t }}<input [(ngModel)]="billReference"></label>
      <label>{{ 'common.amount' | t }}<input type="number" min="0.01" step="0.01" [(ngModel)]="amount"></label>
    </div>
    <button (click)="pay()" [disabled]="busy || !valid">{{ 'bills.pay' | t }}</button>
    <div class="success" *ngIf="paid">{{ 'bills.paid' | t }}</div>
    <div class="error" *ngIf="error">{{ error | t }}</div>
    <app-problem-reference></app-problem-reference>
  </div>

  <h2>{{ 'bills.history' | t }}</h2>
  <div class="panel" *ngIf="payments.length > 0; else none">
    <table class="table">
      <thead><tr><th>{{ 'common.date' | t }}</th><th>{{ 'bills.biller' | t }}</th><th>{{ 'bills.reference' | t }}</th><th>{{ 'common.amount' | t }}</th><th>{{ 'common.status' | t }}</th></tr></thead>
      <tbody>
        <tr *ngFor="let p of payments">
          <td>{{ p.paidAt | localDate:'datetime' }}</td>
          <td>{{ p.billerName }}</td>
          <td>{{ p.billReference }}</td>
          <td>{{ p.amount | money }}</td>
          <td><span class="badge" [class.off]="p.status !== 'COMPLETED'">{{ p.status | label:'billStatus' }}</span></td>
        </tr>
      </tbody>
    </table>
  </div>
  <ng-template #none><p class="muted">{{ 'common.none' | t }}</p></ng-template>`
})
export class BillsComponent implements OnInit {
  private auth = inject(AuthService);
  private banking = inject(BankingService);

  accounts: Account[] = [];
  billers: Biller[] = [];
  payments: BillPayment[] = [];
  billerCode = '';
  accountId: number | null = null;
  billReference = '';
  amount: number | null = null;
  busy = false;
  paid = false;
  error = '';

  get activeAccounts(): Account[] {
    return this.accounts.filter(a => a.active);
  }

  get valid(): boolean {
    return !!(this.billerCode && this.accountId && this.billReference && this.amount && this.amount > 0);
  }

  ngOnInit() {
    const cid = this.auth.customerId;
    if (cid) {
      this.banking.getMyAccounts(cid).subscribe(a => { this.accounts = a; const first = a.find(x => x.active); if (first && !this.accountId) { this.accountId = first.id; } });
    }
    this.banking.listBillers().subscribe(b => this.billers = b);
    this.load();
  }

  load() {
    this.banking.listBillPayments().subscribe(p => this.payments = p);
  }

  pay() {
    this.busy = true;
    this.error = '';
    this.paid = false;
    this.banking.payBill(this.accountId!, this.billerCode, this.billReference, Number(this.amount), crypto.randomUUID())
      .subscribe({
        next: () => {
          this.busy = false;
          this.paid = true;
          this.billReference = '';
          this.amount = null;
          this.load();
        },
        error: e => {
          this.busy = false;
          this.error = errorKey(e);
        }
      });
  }
}
