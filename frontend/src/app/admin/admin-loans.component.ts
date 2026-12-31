import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { AdminService, AdminLoanApplication } from '../core/admin.service';
import { TranslatePipe } from '../core/translate.pipe';
import { LocalDatePipe, MoneyPipe, AccountNumberPipe } from '../core/local-format.pipe';
import { LabelPipe } from '../core/label.pipe';
import { errorKey } from '../core/api-error';
import { NoticeComponent } from '../core/notice.component';

/** Loan applications. A reason is offered but not demanded: the customer is told the outcome. */
@Component({
  selector: 'app-admin-loans',
  standalone: true,
  imports: [NoticeComponent, CommonModule, FormsModule, RouterModule, TranslatePipe, LocalDatePipe, MoneyPipe, AccountNumberPipe, LabelPipe],
  template: `
  <h1>{{ 'adm.loans.title' | t }}</h1>
  <div class="panel">
    <label>{{ 'adm.status' | t }}
      <select [(ngModel)]="status" name="status" (ngModelChange)="load()">
        <option value="PENDING">{{ 'adm.loans.pending' | t }}</option>
        <option value="APPROVED">{{ 'adm.loans.approved' | t }}</option>
        <option value="REJECTED">{{ 'adm.loans.rejected' | t }}</option>
      </select>
    </label>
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
      <div *ngIf="l.status === 'PENDING'" class="decision">
        <label>{{ 'adm.reason' | t }}<input [(ngModel)]="reasons[l.id]" [name]="'reason' + l.id" [placeholder]="'adm.reasonHint' | t"></label>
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
    .loan-summary { display: flex; flex-direction: column; gap: 5px; min-width: 0; }
    .loan-details, .loan-actions, .decision-actions { display: flex; flex-wrap: wrap; align-items: center; gap: 6px 12px; }
    .decision-actions { gap: 8px; }
    @media (max-width: 700px) {
      .request .row-between { align-items: flex-start; flex-direction: column; gap: 10px; }
    }
  `]
})
export class AdminLoansComponent implements OnInit {
  private admin = inject(AdminService);

  status = 'PENDING';
  loans: AdminLoanApplication[] = [];
  reasons: Record<number, string> = {};
  error = '';

  ngOnInit() {
    this.load();
  }

  load() {
    this.error = '';
    this.admin.loans(this.status).subscribe({
      next: list => this.loans = list,
      error: e => this.error = errorKey(e)
    });
  }

  decide(loanId: number, approved: boolean) {
    this.error = '';
    this.admin.decideLoan(loanId, approved, (this.reasons[loanId] || '').trim()).subscribe({
      next: () => this.load(),
      error: e => this.error = errorKey(e)
    });
  }
}
