import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { AdminService, AdminLoanApplication } from '../core/admin.service';
import { TranslatePipe } from '../core/translate.pipe';
import { LocalDatePipe, MoneyPipe, AccountNumberPipe } from '../core/local-format.pipe';
import { LabelPipe } from '../core/label.pipe';
import { errorKey } from '../core/api-error';
import { NoticeComponent } from '../core/notice.component';

type LoanApplicationFilter = 'PENDING' | 'ACTIVE' | 'REJECTED';

@Component({
  selector: 'app-admin-loans',
  standalone: true,
  imports: [NoticeComponent, CommonModule, FormsModule, RouterModule, TranslatePipe, LocalDatePipe, MoneyPipe, AccountNumberPipe, LabelPipe],
  template: `
  <h1>{{ 'adm.loans.title' | t }}</h1>
  <div class="panel">
    <div class="loan-filters" role="group" [attr.aria-label]="'adm.loans.filterLabel' | t">
      <span class="muted" aria-hidden="true">{{ 'adm.loans.filterLabel' | t }}</span>
      <button type="button" class="action" [class.filter-active]="applicationFilter === 'PENDING'" [attr.aria-pressed]="applicationFilter === 'PENDING'" (click)="setApplicationFilter('PENDING')">{{ 'adm.loans.pending' | t }}</button>
      <button type="button" class="action" [class.filter-active]="applicationFilter === 'ACTIVE'" [attr.aria-pressed]="applicationFilter === 'ACTIVE'" (click)="setApplicationFilter('ACTIVE')">{{ 'adm.loans.approved' | t }}</button>
      <button type="button" class="action" [class.filter-active]="applicationFilter === 'REJECTED'" [attr.aria-pressed]="applicationFilter === 'REJECTED'" (click)="setApplicationFilter('REJECTED')">{{ 'adm.loans.rejected' | t }}</button>
    </div>
    <div *ngFor="let l of loans" class="request">
      <div class="row-between">
        <div class="loan-summary">
          <strong dir="auto">{{ l.customerName }}</strong>
          <div class="loan-details">
            <span>{{ l.amount | money }}</span>
            <span>{{ l.termInMonths }}{{ 'loans.monthsShort' | t }}</span>
            <span>{{ 'adm.interestRate' | t }}: {{ l.interestRate }}%</span>
            <span>{{ 'common.date' | t }}: <span class="stamp loan-date">{{ l.createdAt | localDate }}</span></span>
            <span>{{ 'adm.customer' | t }} <span class="num">{{ l.customerId | acctNo }}</span></span>
          </div>
        </div>
        <div class="loan-actions">
          <a class="action" [routerLink]="['/admin/customers', l.customerId]">{{ 'adm.openFile' | t }}</a>
          <span class="badge" [class.ok]="l.status === 'APPROVED'" [class.off]="l.status === 'REJECTED'">{{ l.status | label:'loanStatus' }}</span>
        </div>
      </div>
      <p class="muted" *ngIf="l.status === 'REJECTED' && l.rejectionReason">{{ 'loans.rejectionReason' | t }}: {{ l.rejectionReason }}</p>
      <div *ngIf="l.status === 'PENDING'" class="decision">
        <label>{{ 'adm.reason' | t }}<input [(ngModel)]="reasons[l.id]" [name]="'reason' + l.id" [placeholder]="'adm.reasonHint' | t" maxlength="500"></label>
        <div class="decision-actions">
          <button class="action" (click)="decide(l.id, true)">{{ 'admin.approve' | t }}</button>
          <button class="action danger" (click)="decide(l.id, false)">{{ 'admin.reject' | t }}</button>
        </div>
      </div>
    </div>
    <p class="muted" *ngIf="loans.length === 0">{{ 'adm.loans.none' | t }}</p>
    <app-notice kind="error" *ngIf="error">{{ error | t }}</app-notice>
  </div>`,
  styles: [`
    :host { display: block; }
    .request { display: flex; flex-direction: column; gap: 10px; padding: 14px 0; border-top: 1px solid var(--border); }
    .request:first-of-type { border-top: none; }
    .loan-filters { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; margin-bottom: 12px; }
    .loan-filters .filter-active { background: var(--accent-soft); color: var(--accent-text); }
    .loan-summary { display: flex; flex-direction: column; gap: 5px; min-width: 0; }
    .loan-details, .loan-actions, .decision-actions { display: flex; flex-wrap: wrap; align-items: center; gap: 6px 12px; }
    .decision-actions { gap: 8px; }
    @media (max-width: 700px) {
      .request .row-between { align-items: flex-start; flex-direction: column; gap: 10px; }
    }
  `]
})
export class AdminLoansComponent implements OnInit, OnDestroy {
  private admin = inject(AdminService);
  private refreshTimer?: ReturnType<typeof setInterval>;
  private loading = false;
  private reloadAfterCurrentRequest = false;
  private refreshWhenVisible = () => {
    if (document.visibilityState === 'visible') this.load();
  };

  applicationFilter: LoanApplicationFilter = 'PENDING';
  loans: AdminLoanApplication[] = [];
  reasons: Record<number, string> = {};
  error = '';

  ngOnInit() {
    this.load();
    this.refreshTimer = setInterval(this.refreshWhenVisible, 15000);
    document.addEventListener('visibilitychange', this.refreshWhenVisible);
  }

  ngOnDestroy() {
    if (this.refreshTimer) clearInterval(this.refreshTimer);
    document.removeEventListener('visibilitychange', this.refreshWhenVisible);
  }

  load() {
    if (this.loading) {
      this.reloadAfterCurrentRequest = true;
      return;
    }
    this.loading = true;
    this.error = '';
    this.admin.loans(this.applicationFilter).subscribe({
      next: list => {
        this.loans = list;
        this.finishLoad();
      },
      error: e => {
        this.error = errorKey(e);
        this.finishLoad();
      }
    });
  }

  private finishLoad() {
    this.loading = false;
    if (this.reloadAfterCurrentRequest) {
      this.reloadAfterCurrentRequest = false;
      this.load();
    }
  }

  setApplicationFilter(filter: LoanApplicationFilter) {
    if (this.applicationFilter === filter) return;
    this.applicationFilter = filter;
    this.load();
  }

  decide(loanId: number, approved: boolean) {
    this.error = '';
    const reason = (this.reasons[loanId] || '').trim();
    if (!approved && !reason) {
      this.error = 'adm.reasonRequired';
      return;
    }
    this.admin.decideLoan(loanId, approved, reason).subscribe({
      next: () => this.load(),
      error: e => this.error = errorKey(e)
    });
  }
}
