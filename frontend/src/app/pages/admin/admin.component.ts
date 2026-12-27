import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { BankingService, Loan, Page, AuditEvent } from '../../core/banking.service';
import { TranslatePipe } from '../../core/translate.pipe';
import { LocalDatePipe, MoneyPipe, AccountNumberPipe } from '../../core/local-format.pipe';
import { LabelPipe } from '../../core/label.pipe';
import { errorKey } from '../../core/api-error';
import { ProblemReferenceComponent } from '../../core/problem-reference.component';

@Component({
  selector: 'app-admin',
  standalone: true,
  imports: [CommonModule, TranslatePipe, LocalDatePipe, MoneyPipe, AccountNumberPipe, LabelPipe, ProblemReferenceComponent],
  template: `
  <h1>{{ 'admin.title' | t }}</h1>

  <div class="panel">
    <h2>{{ 'admin.pendingLoans' | t }}</h2>
    <div class="row-between" *ngFor="let l of pendingLoans">
      <div>
        <strong>{{ l.amount | money }}</strong>
        <span class="muted"> · {{ l.termInMonths }}m · {{ l.interestRate }}% · {{ l.productName }} · {{ 'admin.customerId' | t }} <span class="num">{{ l.customerId | acctNo }}</span> · {{ l.createdAt | localDate }}</span>
      </div>
      <div class="row-actions">
        <button class="link" (click)="approve(l.id)">{{ 'admin.approve' | t }}</button>
        <button class="link danger" (click)="reject(l.id)">{{ 'admin.reject' | t }}</button>
      </div>
    </div>
    <p class="muted" *ngIf="pendingLoans.length === 0">{{ 'admin.noPending' | t }}</p>
    <div class="error" *ngIf="error">{{ error | t }}</div>
    <app-problem-reference></app-problem-reference>
  </div>

  <div class="panel">
    <h2>{{ 'admin.audit' | t }}</h2>
    <table class="table" *ngIf="audit && audit.content.length > 0">
      <thead><tr>
        <th>{{ 'admin.when' | t }}</th><th>{{ 'admin.user' | t }}</th>
        <th>{{ 'admin.event' | t }}</th><th>{{ 'admin.ip' | t }}</th>
      </tr></thead>
      <tbody>
        <tr *ngFor="let e of audit.content">
          <td>{{ e.occurredAt | localDate:'datetime' }}</td>
          <td>{{ e.username }}</td>
          <td>{{ e.eventType | label:'audit' }}</td>
          <td>{{ e.ipAddress || '—' }}</td>
        </tr>
      </tbody>
    </table>
    <p class="muted" *ngIf="audit && audit.content.length === 0">{{ 'common.none' | t }}</p>
    <div class="pager" *ngIf="audit && audit.totalPages > 1">
      <button class="link" (click)="loadAudit(audit.number - 1)" [disabled]="audit.number === 0">‹</button>
      <span>{{ audit.number + 1 }} / {{ audit.totalPages }}</span>
      <button class="link" (click)="loadAudit(audit.number + 1)" [disabled]="audit.number + 1 >= audit.totalPages">›</button>
    </div>
  </div>`
})
export class AdminComponent implements OnInit {
  private banking = inject(BankingService);

  pendingLoans: Loan[] = [];
  audit: Page<AuditEvent> | null = null;
  error = '';

  ngOnInit() {
    this.loadPending();
    this.loadAudit(0);
  }

  loadPending() {
    this.banking.adminGetLoansByStatus('PENDING').subscribe({
      next: l => this.pendingLoans = l,
      error: e => this.error = errorKey(e)
    });
  }

  approve(id: number) {
    this.banking.adminApproveLoan(id).subscribe(() => this.loadPending());
  }

  reject(id: number) {
    this.banking.adminRejectLoan(id).subscribe(() => this.loadPending());
  }

  loadAudit(page: number) {
    this.banking.adminAuditEvents(page, 20).subscribe(a => this.audit = a);
  }
}
