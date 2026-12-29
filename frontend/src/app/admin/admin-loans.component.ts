import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { AdminService, AdminLoan } from '../core/admin.service';
import { TranslatePipe } from '../core/translate.pipe';
import { LocalDatePipe, MoneyPipe, AccountNumberPipe } from '../core/local-format.pipe';
import { LabelPipe } from '../core/label.pipe';
import { errorKey } from '../core/api-error';
import { NoticeComponent } from '../core/notice.component';

/** Loan applications. A reason is offered but not demanded: the customer is told the outcome. */
@Component({
  selector: 'app-admin-loans',
  standalone: true,
  imports: [NoticeComponent, CommonModule, FormsModule, TranslatePipe, LocalDatePipe, MoneyPipe, AccountNumberPipe, LabelPipe],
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
        <div>
          <strong>{{ l.amount | money }}</strong>
          <span class="muted"> · {{ l.termInMonths }}m · {{ l.interestRate }}% · {{ 'adm.customer' | t }} <span class="num">{{ l.customerId | acctNo }}</span> · {{ l.createdAt | localDate }}</span>
        </div>
        <span class="badge" [class.ok]="l.status === 'APPROVED'" [class.off]="l.status === 'REJECTED'">{{ l.status | label:'loanStatus' }}</span>
      </div>
      <div *ngIf="l.status === 'PENDING'">
        <label>{{ 'adm.reason' | t }}<input [(ngModel)]="reasons[l.id]" [name]="'reason' + l.id" [placeholder]="'adm.reasonHint' | t"></label>
        <button class="action" (click)="decide(l.id, true)">{{ 'admin.approve' | t }}</button>
        <button class="action danger" (click)="decide(l.id, false)">{{ 'admin.reject' | t }}</button>
      </div>
    </div>
    <p class="muted" *ngIf="loans.length === 0">{{ 'adm.loans.none' | t }}</p>
    <app-notice kind="error" *ngIf="error">{{ error | t }}</app-notice>
  </div>`,
  styles: [`
    :host { display: block; }
  `]
})
export class AdminLoansComponent implements OnInit {
  private admin = inject(AdminService);

  status = 'PENDING';
  loans: AdminLoan[] = [];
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
