import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { AuthService } from '../../core/auth.service';
import {
  BankingService, Account, Loan, LoanProduct, LoanQuote, RepaymentScheduleEntry
} from '../../core/banking.service';
import { TranslatePipe } from '../../core/translate.pipe';
import { TranslateService } from '../../core/translate.service';
import { LabelPipe } from '../../core/label.pipe';
import { LocalDatePipe, MoneyPipe } from '../../core/local-format.pipe';
import { errorKey } from '../../core/api-error';
import { ProblemReferenceComponent } from '../../core/problem-reference.component';
import { NoticeComponent } from '../../core/notice.component';

@Component({
  selector: 'app-loans',
  standalone: true,
  imports: [NoticeComponent, CommonModule, FormsModule, TranslatePipe, LabelPipe, LocalDatePipe, MoneyPipe, ProblemReferenceComponent],
  template: `
  <h1>{{ 'loans.title' | t }}</h1>

  <div class="panel">
    <h2>{{ 'loans.products' | t }}</h2>
    <p class="muted">{{ 'loans.rateNote' | t }}</p>
    <table class="table" *ngIf="products.length > 0">
      <thead><tr>
        <th>{{ 'loans.product' | t }}</th>
        <th>{{ 'loans.amountRange' | t }}</th>
        <th>{{ 'loans.termRange' | t }}</th>
        <th>{{ 'loans.rate' | t }}</th>
      </tr></thead>
      <tbody>
        <tr *ngFor="let p of products">
          <td>{{ productLabel(p.code, p.name) }}</td>
          <td>{{ p.minAmount | money }} – {{ p.maxAmount | money }}</td>
          <td>{{ p.minTermMonths }} – {{ p.maxTermMonths }}</td>
          <td>{{ p.annualInterestRate }}%</td>
        </tr>
      </tbody>
    </table>
    <p class="muted" *ngIf="products.length === 0">{{ 'common.none' | t }}</p>
  </div>

  <div class="panel">
    <h2>{{ 'loans.calculator' | t }}</h2>
    <div class="form-row">
      <label>{{ 'loans.amount' | t }}<input type="number" min="1" [(ngModel)]="calcAmount"></label>
      <label>{{ 'loans.term' | t }}<input type="number" min="1" [(ngModel)]="calcTerm"></label>
      <button class="inline-btn" (click)="calculate()">{{ 'loans.calculate' | t }}</button>
    </div>
    <p class="muted" *ngIf="quoteProduct">
      {{ 'loans.rateApplied' | t }}: {{ productLabel(quoteProduct.code, quoteProduct.name) }} · {{ quoteProduct.annualInterestRate }}%
    </p>
    <div class="stat-row" *ngIf="quote">
      <div class="stat-card"><div class="stat-label">{{ 'loans.monthly' | t }}</div><div class="stat-value small">{{ quote.monthlyPayment | money }}</div></div>
      <div class="stat-card"><div class="stat-label">{{ 'loans.total' | t }}</div><div class="stat-value small">{{ quote.totalPayment | money }}</div></div>
      <div class="stat-card"><div class="stat-label">{{ 'loans.totalInterest' | t }}</div><div class="stat-value small">{{ quote.totalInterest | money }}</div></div>
    </div>
    <app-notice kind="error" *ngIf="quoteError">{{ quoteError | t }}</app-notice>
  </div>

  <div class="panel">
    <h2>{{ 'loans.apply' | t }}</h2>
    <div class="form-row">
      <label>{{ 'loans.disburseAccount' | t }}
        <select [(ngModel)]="applyAccountId">
          <option *ngFor="let a of activeAccounts" [ngValue]="a.id">{{ a.accountType | label:'accountType' }} · {{ a.accountNumber }}</option>
        </select>
      </label>
      <label>{{ 'loans.product' | t }}
        <select [(ngModel)]="applyProductCode">
          <option *ngFor="let p of products" [value]="p.code">{{ productLabel(p.code, p.name) }} · {{ p.annualInterestRate }}%</option>
        </select>
      </label>
      <label>{{ 'loans.amount' | t }}<input type="number" min="1" [(ngModel)]="applyAmount" (change)="pickProduct()"></label>
      <label>{{ 'loans.term' | t }}<input type="number" min="1" [(ngModel)]="applyTerm" (change)="pickProduct()"></label>
    </div>
    <button (click)="apply()" [disabled]="!applyValid">{{ 'common.submit' | t }}</button>
    <app-notice kind="success" *ngIf="applied">{{ 'loans.applied' | t }}</app-notice>
    <app-notice kind="error" *ngIf="error">{{ error | t }}</app-notice>
    <app-problem-reference></app-problem-reference>
  </div>

  <div class="panel">
    <div class="row-actions" role="group" [attr.aria-label]="'loans.viewLabel' | t">
      <button type="button" class="action" [class.filter-active]="loanView === 'CURRENT'" [attr.aria-pressed]="loanView === 'CURRENT'" (click)="loanView = 'CURRENT'">{{ 'loans.currentView' | t }}</button>
      <button type="button" class="action" [class.filter-active]="loanView === 'REJECTED'" [attr.aria-pressed]="loanView === 'REJECTED'" (click)="loanView = 'REJECTED'">{{ 'loans.rejectedView' | t }}</button>
    </div>
    <p class="muted" *ngIf="displayedLoans.length === 0">{{ loanView === 'REJECTED' ? ('loans.noRejected' | t) : ('loans.noCurrent' | t) }}</p>
  </div>

  <div class="panel" *ngFor="let l of displayedLoans">
    <div class="row-between">
      <div>
        <strong>{{ l.amount | money }}</strong>
        <span class="muted"> · {{ l.termInMonths }}{{ 'loans.monthsShort' | t }} · {{ l.interestRate }}% · {{ productLabel(l.productCode, l.productName) }}</span>
        <div class="muted" *ngIf="l.disbursedAt">{{ 'loans.paidOut' | t }} {{ l.disbursedAt | localDate }}</div>
      </div>
      <div class="row-actions">
        <span class="badge" [class.off]="l.status === 'REJECTED' || l.status === 'OVERDUE'"
              [class.muted]="l.status === 'PENDING' || l.status === 'CANCELLED'">{{ l.status | label:'loanStatus' }}</span>
        <button class="link" (click)="toggleSchedule(l)">{{ 'loans.schedule' | t }}</button>
        <button class="link danger" *ngIf="l.status === 'PENDING'" (click)="cancel(l)">{{ 'common.cancel' | t }}</button>
      </div>
    </div>
    <p class="muted" *ngIf="l.status === 'REJECTED' && l.rejectionReason">{{ 'loans.rejectionReason' | t }}: {{ l.rejectionReason }}</p>
    <div class="stat-row">
      <div class="stat-card"><div class="stat-label">{{ 'loans.monthly' | t }}</div><div class="stat-value small">{{ l.monthlyPayment | money }}</div></div>
      <div class="stat-card"><div class="stat-label">{{ 'loans.outstanding' | t }}</div><div class="stat-value small">{{ l.outstandingBalance | money }}</div></div>
      <div class="stat-card"><div class="stat-label">{{ 'loans.repaidSoFar' | t }}</div><div class="stat-value small">{{ l.amountRepaid | money }}</div></div>
      <div class="stat-card"><div class="stat-label">{{ 'loans.installments' | t }}</div><div class="stat-value small">{{ l.installmentsPaid }} / {{ l.installmentsTotal }}</div></div>
    </div>

    <div *ngIf="scheduleLoanId === l.id">
      <div class="form-row" *ngIf="hasUnpaid">
        <label>{{ 'loans.repayFrom' | t }}
          <select [(ngModel)]="repayAccountId">
            <option *ngFor="let a of activeAccounts" [ngValue]="a.id">{{ a.accountType | label:'accountType' }} · {{ a.accountNumber }}</option>
          </select>
        </label>
      </div>
      <app-notice kind="success" *ngIf="repayMessage">{{ repayMessage | t }}</app-notice>
      <app-notice kind="error" *ngIf="scheduleError">{{ scheduleError | t }}</app-notice>
      <p class="muted small-text" *ngIf="hasUnpaid">{{ 'loans.payInOrder' | t }}</p>
      <table class="table" *ngIf="schedule.length > 0">
        <thead><tr>
          <th>#</th>
          <th>{{ 'loans.dueDate' | t }}</th>
          <th>{{ 'common.amount' | t }}</th>
          <th>{{ 'common.status' | t }}</th>
          <th></th>
        </tr></thead>
        <tbody>
          <tr *ngFor="let s of schedule; let i = index">
            <td>{{ i + 1 }}</td>
            <td>{{ s.dueDate | localDate }}</td>
            <td>{{ s.amountDue | money }}</td>
            <td><span class="badge" [class.off]="s.status === 'OVERDUE'" [class.muted]="s.status !== 'PAID' && s.status !== 'OVERDUE'">{{ s.status | label:'repaymentStatus' }}</span></td>
            <td><button class="link" *ngIf="s.status !== 'PAID'" (click)="repay(l, s)"
              [disabled]="paying || !isNextUnpaidInstallment(s)">{{ 'loans.repay' | t }}</button>
              <small class="muted small-text" *ngIf="s.status !== 'PAID' && !isNextUnpaidInstallment(s)">{{ 'loans.payPreviousFirst' | t }}</small></td>
          </tr>
        </tbody>
      </table>
      <p class="muted" *ngIf="schedule.length === 0 && !scheduleError">{{ 'loans.noSchedule' | t }}</p>
    </div>
  </div>
`
})
export class LoansComponent implements OnInit {
  private auth = inject(AuthService);
  private banking = inject(BankingService);
  private translate = inject(TranslateService);

  /** A product's name in the reader's language: the catalogue's code picks the label, and a product
   *  the dictionary does not know yet keeps the name the server gave it. */
  productLabel(code: string | null | undefined, name: string | null | undefined): string {
    if (!code) {
      return name ?? '';
    }
    const key = `loanProduct.${code.toLowerCase()}`;
    const text = this.translate.t(key);
    return text === key ? (name ?? '') : text;
  }

  accounts: Account[] = [];
  products: LoanProduct[] = [];
  loans: Loan[] = [];
  calcAmount = 10000;
  calcTerm = 12;
  quote: LoanQuote | null = null;
  quoteProduct: LoanProduct | null = null;
  quoteError = '';
  applyAccountId: number | null = null;
  applyAmount: number | null = null;
  applyTerm = 12;
  applyProductCode = '';
  applied = false;
  error = '';
  scheduleLoanId: number | null = null;
  schedule: RepaymentScheduleEntry[] = [];
  scheduleError = '';
  loanView: 'CURRENT' | 'REJECTED' = 'CURRENT';
  repayAccountId: number | null = null;
  repayMessage = '';
  paying = false;
  private scheduleRequest = 0;

  get activeAccounts(): Account[] {
    return this.accounts.filter(a => a.active);
  }

  get displayedLoans(): Loan[] {
    return this.loans.filter(loan => this.loanView === 'REJECTED'
      ? loan.status === 'REJECTED'
      : loan.status !== 'REJECTED');
  }

  get applyValid(): boolean {
    return !!(this.applyAccountId && this.applyProductCode
      && this.applyAmount && this.applyAmount > 0 && this.applyTerm > 0);
  }

  get hasUnpaid(): boolean {
    return this.schedule.some(entry => entry.status !== 'PAID');
  }

  ngOnInit() {
    this.banking.loanProducts().subscribe({
      next: products => {
        this.products = [...products].sort((a, b) => Number(a.minAmount) - Number(b.minAmount));
        this.pickProduct();
      },
      error: () => this.products = []
    });
    const cid = this.auth.customerId;
    if (!cid) { return; }
    this.loadAccounts(cid);
    this.load(cid);
  }

  loadAccounts(cid: number) {
    this.banking.getMyAccounts(cid).subscribe(accounts => {
      this.accounts = accounts;
      const first = accounts.find(account => account.active);
      if (first && !this.applyAccountId) { this.applyAccountId = first.id; }
      if (first && !this.repayAccountId) { this.repayAccountId = first.id; }
    });
  }

  load(cid: number) {
    this.banking.getMyLoans(cid).subscribe({
      next: loans => this.loans = loans,
      error: e => this.error = errorKey(e)
    });
  }

  productFor(amount: number | null, term: number | null): LoanProduct | null {
    if (!amount || !term) { return null; }
    return this.products.find(product =>
      amount >= Number(product.minAmount) && amount <= Number(product.maxAmount)
      && term >= product.minTermMonths && term <= product.maxTermMonths) ?? null;
  }

  pickProduct() {
    const fitting = this.productFor(Number(this.applyAmount), Number(this.applyTerm));
    if (fitting) { this.applyProductCode = fitting.code; }
  }

  calculate() {
    this.quoteError = '';
    this.banking.loanQuote(Number(this.calcAmount), Number(this.calcTerm)).subscribe({
      next: quote => {
        this.quote = quote;
        this.quoteProduct = this.productFor(Number(this.calcAmount), Number(this.calcTerm));
      },
      error: e => {
        this.quote = null;
        this.quoteProduct = null;
        this.quoteError = errorKey(e, 'error.loan_invalid');
      }
    });
  }

  apply() {
    const cid = this.auth.customerId;
    if (!cid || !this.applyAccountId) { return; }
    this.error = '';
    this.applied = false;
    this.banking.applyLoan(cid, this.applyAccountId, Number(this.applyAmount), Number(this.applyTerm),
      this.applyProductCode).subscribe({
        next: () => { this.applied = true; this.load(cid); },
        error: e => this.error = errorKey(e, 'error.loan_invalid')
      });
  }

  cancel(loan: Loan) {
    const cid = this.auth.customerId;
    this.error = '';
    this.banking.cancelLoan(loan.id).subscribe({
      next: () => { if (cid) { this.load(cid); } },
      error: e => this.error = errorKey(e)
    });
  }

  toggleSchedule(loan: Loan) {
    this.repayMessage = '';
    if (this.scheduleLoanId === loan.id) {
      this.scheduleLoanId = null;
      this.schedule = [];
      this.scheduleError = '';
      return;
    }
    this.scheduleLoanId = loan.id;
    this.schedule = [];
    this.scheduleError = '';
    this.loadSchedule(loan.id, true);
  }

  private loadSchedule(loanId: number, pickAccount = false) {
    const request = ++this.scheduleRequest;
    this.banking.getRepaymentSchedule(loanId).subscribe({
      next: schedule => {
        if (request !== this.scheduleRequest || this.scheduleLoanId !== loanId) { return; }
        this.schedule = schedule;
        if (pickAccount) { this.pickRepayAccount(schedule); }
      },
      error: e => {
        if (request !== this.scheduleRequest || this.scheduleLoanId !== loanId) { return; }
        this.schedule = [];
        this.scheduleError = errorKey(e);
      }
    });
  }

  pickRepayAccount(schedule: RepaymentScheduleEntry[]) {
    const next = schedule.find(entry => entry.status !== 'PAID');
    if (!next) { return; }
    const covering = this.activeAccounts.find(account => Number(account.balance) >= Number(next.amountDue));
    if (covering) { this.repayAccountId = covering.id; }
  }

  isNextUnpaidInstallment(installment: RepaymentScheduleEntry): boolean {
    return this.schedule.find(entry => entry.status !== 'PAID')?.repaymentId === installment.repaymentId;
  }

  repay(loan: Loan, installment: RepaymentScheduleEntry) {
    if (!this.repayAccountId) { return; }
    this.paying = true;
    this.scheduleError = '';
    this.repayMessage = '';
    this.banking.payLoanInstallment(loan.id, installment.repaymentId, this.repayAccountId).subscribe({
      next: () => {
        this.paying = false;
        this.repayMessage = 'loans.repaid';
        const cid = this.auth.customerId;
        if (cid) {
          this.load(cid);
          this.loadAccounts(cid);
        }
        this.loadSchedule(loan.id);
      },
      error: e => {
        this.paying = false;
        this.scheduleError = errorKey(e);
      }
    });
  }
}
