import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { AuthService } from '../../core/auth.service';
import { BankingService, Account, Loan, LoanQuote, RepaymentScheduleEntry } from '../../core/banking.service';
import { TranslatePipe } from '../../core/translate.pipe';
import { LabelPipe } from '../../core/label.pipe';
import { LocalDatePipe, MoneyPipe } from '../../core/local-format.pipe';
import { errorKey } from '../../core/api-error';
import { ProblemReferenceComponent } from '../../core/problem-reference.component';

@Component({
  selector: 'app-loans',
  standalone: true,
  imports: [CommonModule, FormsModule, TranslatePipe, LabelPipe, LocalDatePipe, MoneyPipe, ProblemReferenceComponent],
  template: `
  <h1>{{ 'loans.title' | t }}</h1>

  <div class="panel">
    <h2>{{ 'loans.calculator' | t }}</h2>
    <div class="form-row">
      <label>{{ 'loans.amount' | t }}<input type="number" min="1" [(ngModel)]="calcAmount"></label>
      <label>{{ 'loans.term' | t }}<input type="number" min="1" [(ngModel)]="calcTerm"></label>
      <label>{{ 'loans.rate' | t }}<input type="number" min="0" step="0.1" [(ngModel)]="calcRate"></label>
      <button class="inline-btn" (click)="calculate()">{{ 'loans.calculate' | t }}</button>
    </div>
    <div class="stat-row" *ngIf="quote">
      <div class="stat-card"><div class="stat-label">{{ 'loans.monthly' | t }}</div><div class="stat-value small">{{ quote.monthlyPayment | number:'1.2-2' }}</div></div>
      <div class="stat-card"><div class="stat-label">{{ 'loans.total' | t }}</div><div class="stat-value small">{{ quote.totalPayment | number:'1.2-2' }}</div></div>
      <div class="stat-card"><div class="stat-label">{{ 'loans.totalInterest' | t }}</div><div class="stat-value small">{{ quote.totalInterest | number:'1.2-2' }}</div></div>
    </div>
  </div>

  <div class="panel">
    <h2>{{ 'loans.apply' | t }}</h2>
    <div class="form-row">
      <label>{{ 'loans.disburseAccount' | t }}
        <select [(ngModel)]="applyAccountId">
          <option *ngFor="let a of activeAccounts" [ngValue]="a.id">{{ a.accountType | label:'accountType' }} · {{ a.accountNumber }}</option>
        </select>
      </label>
      <label>{{ 'loans.amount' | t }}<input type="number" min="1" [(ngModel)]="applyAmount"></label>
      <label>{{ 'loans.term' | t }}<input type="number" min="1" [(ngModel)]="applyTerm"></label>
      <label>{{ 'loans.rate' | t }}<input type="number" min="0" step="0.1" [(ngModel)]="applyRate"></label>
    </div>
    <button (click)="apply()" [disabled]="!applyValid">{{ 'common.submit' | t }}</button>
    <div class="success" *ngIf="applied">{{ 'loans.applied' | t }}</div>
    <div class="error" *ngIf="error">{{ error | t }}</div>
    <app-problem-reference></app-problem-reference>
  </div>

  <div class="panel" *ngFor="let l of loans">
    <div class="row-between">
      <div>
        <strong>{{ l.amount | money }}</strong>
        <span class="muted"> · {{ l.termInMonths }}m · {{ l.interestRate }}% · {{ 'loans.appliedOn' | t }} {{ l.createdAt | localDate }}</span>
      </div>
      <div class="row-actions">
        <span class="badge" [class.off]="l.status !== 'APPROVED'">{{ l.status | label:'loanStatus' }}</span>
        <button class="link" (click)="toggleSchedule(l.id)">{{ 'loans.schedule' | t }}</button>
      </div>
    </div>
    <table class="table" *ngIf="scheduleLoanId === l.id && schedule.length > 0">
      <thead><tr><th>#</th><th>{{ 'loans.dueDate' | t }}</th><th>{{ 'common.amount' | t }}</th><th>{{ 'common.status' | t }}</th></tr></thead>
      <tbody>
        <tr *ngFor="let s of schedule; let i = index">
          <td>{{ i + 1 }}</td>
          <td>{{ s.dueDate | localDate }}</td>
          <td>{{ s.amountDue | money }}</td>
          <td><span class="badge" [class.off]="s.status !== 'PAID'">{{ s.status | label:'repaymentStatus' }}</span></td>
        </tr>
      </tbody>
    </table>
  </div>
  <p class="muted" *ngIf="loans.length === 0">{{ 'common.none' | t }}</p>`
})
export class LoansComponent implements OnInit {
  private auth = inject(AuthService);
  private banking = inject(BankingService);

  accounts: Account[] = [];
  loans: Loan[] = [];
  calcAmount = 10000;
  calcTerm = 12;
  calcRate = 12;
  quote: LoanQuote | null = null;
  applyAccountId: number | null = null;
  applyAmount: number | null = null;
  applyTerm = 12;
  applyRate = 12;
  applied = false;
  error = '';
  scheduleLoanId: number | null = null;
  schedule: RepaymentScheduleEntry[] = [];

  get activeAccounts(): Account[] {
    return this.accounts.filter(a => a.active);
  }

  get applyValid(): boolean {
    return !!(this.applyAccountId && this.applyAmount && this.applyAmount > 0 && this.applyTerm > 0);
  }

  ngOnInit() {
    const cid = this.auth.customerId;
    if (!cid) { return; }
    this.banking.getMyAccounts(cid).subscribe(a => { this.accounts = a; const first = a.find(x => x.active); if (first && !this.applyAccountId) { this.applyAccountId = first.id; } });
    this.load(cid);
  }

  load(cid: number) {
    this.banking.getMyLoans(cid).subscribe(l => this.loans = l);
  }

  calculate() {
    this.banking.loanQuote(Number(this.calcAmount), Number(this.calcTerm), Number(this.calcRate))
      .subscribe(q => this.quote = q);
  }

  apply() {
    const cid = this.auth.customerId;
    if (!cid) { return; }
    this.error = '';
    this.applied = false;
    this.banking.applyLoan(cid, this.applyAccountId!, Number(this.applyAmount), Number(this.applyTerm), Number(this.applyRate))
      .subscribe({
        next: () => { this.applied = true; this.load(cid); },
        error: e => this.error = errorKey(e)
      });
  }

  toggleSchedule(loanId: number) {
    if (this.scheduleLoanId === loanId) {
      this.scheduleLoanId = null;
      return;
    }
    this.scheduleLoanId = loanId;
    this.banking.getRepaymentSchedule(loanId).subscribe(s => this.schedule = s);
  }
}
