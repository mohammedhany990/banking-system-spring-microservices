import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { TranslateService } from '../core/translate.service';
import { AdminService, AdminAuditEntry, AdminLoanApplication, AdminAccountApplication, AdminSummary } from '../core/admin.service';
import { TranslatePipe } from '../core/translate.pipe';
import { LocalDatePipe, MoneyPipe, AccountNumberPipe } from '../core/local-format.pipe';
import { LabelPipe } from '../core/label.pipe';
import { errorKey } from '../core/api-error';
import { NoticeComponent } from '../core/notice.component';

/**
 * What needs a person, first: accounts waiting for a decision and loans waiting for a review, then
 * the figures, then the newest events from every service.
 */
@Component({
  selector: 'app-admin-overview',
  standalone: true,
  imports: [NoticeComponent, CommonModule, RouterModule, TranslatePipe, LocalDatePipe, MoneyPipe, AccountNumberPipe, LabelPipe],
  template: `
  <h1>{{ 'adm.title' | t }}</h1>

  <div class="grid" *ngIf="summary">
    <div class="figure"><span class="muted">{{ 'adm.customers' | t }}</span><span class="num">{{ summary.customers }}</span></div>
    <div class="figure"><span class="muted">{{ 'adm.pendingRequests' | t }}</span><span class="num">{{ summary.pendingAccountRequests }}</span></div>
    <div class="figure"><span class="muted">{{ 'adm.pendingLoans' | t }}</span><span class="num">{{ summary.pendingLoans }}</span></div>
    <div class="figure"><span class="muted">{{ 'adm.totalBalance' | t }}</span><span class="num">{{ summary.totalBalance | money }}</span></div>
  </div>

  <div class="panel">
    <h2>{{ 'adm.accountRequests' | t }}</h2>
    <div class="row-between" *ngFor="let a of pendingAccounts">
      <div>
        <strong>{{ a.fullName }}</strong>
        <span class="muted"> · {{ a.accountType | label:'accountType' }} · {{ 'adm.customer' | t }} <span class="num">{{ a.customerId | acctNo }}</span></span>
      </div>
      <a class="action" routerLink="/admin/requests">{{ 'adm.review' | t }}</a>
    </div>
    <p class="muted" *ngIf="pendingAccounts.length === 0">{{ 'adm.noPendingRequests' | t }}</p>
  </div>

  <div class="panel">
    <h2>{{ 'admin.pendingLoans' | t }}</h2>
    <div class="row-between request loan-request" *ngFor="let l of pendingLoans">
      <div class="loan-summary">
        <strong dir="auto">{{ l.customerName }}</strong>
        <div class="loan-details">
          <span>{{ l.amount | money }}</span>
          <span>{{ l.termInMonths }}{{ 'loans.monthsShort' | t }}</span>
          <span>{{ 'adm.interestRate' | t }}: {{ l.interestRate }}%</span>
          <span>{{ 'common.date' | t }}: <span class="stamp">{{ l.createdAt | localDate }}</span></span>
          <span>{{ 'adm.customer' | t }} <span class="num">{{ l.customerId | acctNo }}</span></span>
        </div>
      </div>
      <div class="loan-actions">
        <a class="action" [routerLink]="['/admin/customers', l.customerId]">{{ 'adm.openFile' | t }}</a>
        <button class="action" (click)="approveLoan(l.id)">{{ 'admin.approve' | t }}</button>
        <a class="action" routerLink="/admin/loans">{{ 'adm.review' | t }}</a>
      </div>
    </div>
    <p class="muted" *ngIf="pendingLoans.length === 0">{{ 'admin.noPending' | t }}</p>
    <app-notice kind="error" *ngIf="error">{{ error | t }}</app-notice>
  </div>

  <div class="panel">
    <h2>{{ 'admin.audit' | t }}</h2>
    <table class="table" *ngIf="audit.length > 0">
      <thead><tr>
        <th>{{ 'admin.when' | t }}</th><th>{{ 'adm.actor' | t }}</th><th>{{ 'admin.event' | t }}</th><th>{{ 'adm.details' | t }}</th>
      </tr></thead>
      <tbody>
        <tr *ngFor="let e of audit">
          <td><span class="stamp">{{ e.occurredAt | localDate:'datetime' }}</span></td>
          <td>{{ e.actorUsername }}</td>
          <td>{{ e.action | label:'audit' }}</td>
          <td>{{ detailsOf(e) }}</td>
        </tr>
      </tbody>
    </table>
    <p class="muted" *ngIf="audit.length === 0">{{ 'common.none' | t }}</p>
    <a class="action" routerLink="/admin/audit">{{ 'adm.openAudit' | t }}</a>
  </div>`,
  styles: [`
    :host { display: block; }
    .loan-request { gap: 12px; padding: 10px 0; border-top: 1px solid var(--border); }
    .loan-request:first-of-type { border-top: none; }
    .loan-summary { display: flex; flex-direction: column; gap: 5px; min-width: 0; }
    .loan-details, .loan-actions { display: flex; flex-wrap: wrap; align-items: center; gap: 6px 12px; }
    @media (max-width: 700px) {
      .loan-request { align-items: flex-start; flex-direction: column; }
    }
  `]
})
export class AdminOverviewComponent implements OnInit {
  private admin = inject(AdminService);
  private translate = inject(TranslateService);

  summary: AdminSummary | null = null;
  pendingAccounts: AdminAccountApplication[] = [];
  pendingLoans: AdminLoanApplication[] = [];
  audit: AdminAuditEntry[] = [];
  error = '';

  detailsOf(entry: AdminAuditEntry): string {
    if (!entry.detailsCode) {
      return entry.details;
    }
    return this.translate.t(`auditDetail.${entry.detailsCode}`).replace('{0}', entry.detailsParam ?? '');
  }

  ngOnInit() {
    this.admin.summary().subscribe({ next: s => this.summary = s, error: e => this.error = errorKey(e) });
    this.load();
    this.admin.audit({ page: 0, size: 8 }).subscribe({
      next: page => this.audit = page.entries,
      error: e => this.error = errorKey(e)
    });
  }

  load() {
    this.admin.accountApplications().subscribe({
      next: a => this.pendingAccounts = a,
      error: e => this.error = errorKey(e)
    });
    this.admin.loans('PENDING').subscribe({
      next: l => this.pendingLoans = l,
      error: e => this.error = errorKey(e)
    });
  }

  approveLoan(loanId: number) {
    this.error = '';
    this.admin.decideLoan(loanId, true, '').subscribe({
      next: () => this.load(),
      error: e => this.error = errorKey(e)
    });
  }
}
