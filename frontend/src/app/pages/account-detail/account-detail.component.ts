import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterModule } from '@angular/router';
import { BankingService, Account, Page, TransactionItem } from '../../core/banking.service';
import { TranslatePipe } from '../../core/translate.pipe';
import { LabelPipe } from '../../core/label.pipe';
import { LocalDatePipe, MoneyPipe, AccountNumberPipe } from '../../core/local-format.pipe';
import { errorKey } from '../../core/api-error';
import { NoticeComponent } from '../../core/notice.component';
import { DateFieldComponent } from '../../core/date-field.component';

@Component({
  selector: 'app-account-detail',
  standalone: true,
  imports: [NoticeComponent, CommonModule, FormsModule, RouterModule, TranslatePipe, LabelPipe, LocalDatePipe, MoneyPipe, AccountNumberPipe, DateFieldComponent],
  template: `
  <a routerLink="/accounts" class="muted">← {{ 'common.back' | t }}</a>
  <div *ngIf="account">
    <h1>{{ account.accountType | label:'accountType' }} · <span class="num">{{ account.accountNumber | acctNo }}</span></h1>
    <p class="muted" *ngIf="account.iban">{{ 'accounts.iban' | t }}: <span class="num">{{ account.iban | acctNo:true }}</span></p>
    <div class="stat-card total">
      <div class="stat-label">{{ 'accounts.balance' | t }}</div>
      <div class="stat-value"><span>{{ account.balance | money }}</span></div>
    </div>

    <h2>{{ 'accountDetail.history' | t }}</h2>
    <div class="panel">
      <div class="form-row">
        <label>{{ 'statements.start' | t }}<app-date-field [value]="from"
          (valueChange)="from = $event; loadPage(0)" [placeholder]="'common.dateFormat' | t"></app-date-field></label>
        <label>{{ 'statements.end' | t }}<app-date-field [value]="to"
          (valueChange)="to = $event; loadPage(0)" [placeholder]="'common.dateFormat' | t"></app-date-field></label>
        <label>{{ 'history.type' | t }}
          <select [(ngModel)]="type" (change)="loadPage(0)">
            <option value="">{{ 'history.anyType' | t }}</option>
            <option value="DEPOSIT">{{ 'txnType.deposit' | t }}</option>
            <option value="WITHDRAWAL">{{ 'txnType.withdraw' | t }}</option>
            <option value="TRANSFER">{{ 'txnType.transfer' | t }}</option>
            <option value="BILL_PAYMENT">{{ 'txnType.billPayment' | t }}</option>
            <option value="LOAN_DISBURSEMENT">{{ 'txnType.loan_disbursement' | t }}</option>
            <option value="LOAN_REPAYMENT">{{ 'txnType.loan_repayment' | t }}</option>
          </select>
        </label>
        <label>{{ 'history.fromAmount' | t }}<input type="number" min="0" step="0.01" [(ngModel)]="minAmount" (change)="loadPage(0)"></label>
        <label>{{ 'history.toAmount' | t }}<input type="number" min="0" step="0.01" [(ngModel)]="maxAmount" (change)="loadPage(0)"></label>
        <label>{{ 'history.search' | t }}<input type="text" [(ngModel)]="search" (keyup.enter)="loadPage(0)" [placeholder]="'history.searchHint' | t"></label>
      </div>
      <div class="row-actions">
        <button class="inline-btn" (click)="loadPage(0)">{{ 'history.apply' | t }}</button>
        <button class="link" (click)="clearFilters()">{{ 'history.clear' | t }}</button>
        <span class="spacer"></span>
        <button class="ghost" (click)="downloadCsv()">{{ 'statements.downloadCsv' | t }}</button>
        <a class="link" [routerLink]="['/accounts', id, 'statement']"
           [queryParams]="{ from: from || null, to: to || null }">{{ 'statements.openPdf' | t }}</a>
      </div>
      <app-notice kind="error" *ngIf="historyError">{{ historyError | t }}</app-notice>
      <table class="table" *ngIf="page && page.content.length > 0">
        <thead><tr>
          <th>{{ 'common.date' | t }}</th><th>{{ 'common.description' | t }}</th>
          <th>{{ 'common.amount' | t }}</th><th>{{ 'common.status' | t }}</th>
        </tr></thead>
        <tbody>
          <tr *ngFor="let tx of page.content">
            <td>{{ tx.transactionDate | localDate:'datetime' }}</td>
            <td>{{ tx.transactionType | label:'txnType' }} · {{ tx.referenceNumber | acctNo }}
              <div class="muted" *ngIf="tx.source">{{ tx.source | label:'txnSource' }} · {{ tx.sourceReference }}</div>
            </td>
            <td [class.neg]="!isCredit(tx)"><span class="amount-cell">{{ tx.amount | money:(isCredit(tx) ? '+' : '-') }}</span></td>
            <td><span class="badge" [class.off]="tx.transactionStatus !== 'COMPLETED' && tx.transactionStatus !== 'PENDING'" [class.muted]="tx.transactionStatus === 'PENDING'">{{ tx.transactionStatus | label:'txnStatus' }}</span></td>
          </tr>
        </tbody>
      </table>
      <p class="muted" *ngIf="page && page.content.length === 0 && !historyError">{{ 'common.none' | t }}</p>
      <div class="pager" *ngIf="page && page.totalPages > 1">
        <button class="link" (click)="loadPage(page.number - 1)" [disabled]="page.number === 0">‹</button>
        <span>{{ page.number + 1 }} / {{ page.totalPages }}</span>
        <button class="link" (click)="loadPage(page.number + 1)" [disabled]="page.number + 1 >= page.totalPages">›</button>
      </div>
    </div>
  </div>
  <p class="muted" *ngIf="!account">{{ 'common.loading' | t }}</p>`
})
export class AccountDetailComponent implements OnInit {
  private route = inject(ActivatedRoute);
  private banking = inject(BankingService);

  account: Account | null = null;
  page: Page<TransactionItem> | null = null;
  from = '';
  to = '';
  type = '';
  minAmount: number | null = null;
  maxAmount: number | null = null;
  search = '';
  historyError = '';
  id = 0;

  ngOnInit() {
    this.id = Number(this.route.snapshot.paramMap.get('id'));
    this.banking.getAccount(this.id).subscribe(a => this.account = a);
    this.loadPage(0);
  }

  loadPage(n: number) {
    this.historyError = '';
    this.banking.history(this.id, this.asIso(this.from), this.asIso(this.to, true), n, 20, {
      type: this.type || undefined,
      minAmount: this.minAmount ?? undefined,
      maxAmount: this.maxAmount ?? undefined,
      search: this.search.trim() || undefined
    }).subscribe({
      next: p => this.page = p,
      error: e => { this.page = null; this.historyError = errorKey(e); }
    });
  }

  clearFilters() {
    this.from = '';
    this.to = '';
    this.type = '';
    this.minAmount = null;
    this.maxAmount = null;
    this.search = '';
    this.loadPage(0);
  }

  /**
   * The sign belongs to the direction the money moved, not to the type of the row: a received
   * transfer is a TRANSFER that arrived, so it is money in. A row written before directions were
   * recorded falls back to the type.
   */
  isCredit(tx: TransactionItem): boolean {
    return tx.direction ? tx.direction === 'IN' : tx.transactionType === 'DEPOSIT';
  }

  downloadCsv() {
    this.banking.statementCsv(this.id, this.asIso(this.from), this.asIso(this.to, true)).subscribe(csv => {
      const blob = new Blob([csv], { type: 'text/csv' });
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `statement-${this.id}.csv`;
      a.click();
      URL.revokeObjectURL(url);
    });
  }

  private asIso(date: string, endOfDay = false): string | null {
    if (!date) { return null; }
    return `${date}T${endOfDay ? '23:59:59' : '00:00:00'}`;
  }
}
