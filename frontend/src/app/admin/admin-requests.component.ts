import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { AdminService, AdminAccount } from '../core/admin.service';
import { TranslatePipe } from '../core/translate.pipe';
import { LocalDatePipe, MoneyPipe, AccountNumberPipe } from '../core/local-format.pipe';
import { LabelPipe } from '../core/label.pipe';
import { errorKey } from '../core/api-error';
import { NoticeComponent } from '../core/notice.component';

/** The account-opening queue: a decision needs a reason, because the customer is told it. */
@Component({
  selector: 'app-admin-requests',
  standalone: true,
  imports: [NoticeComponent, CommonModule, FormsModule, TranslatePipe, LocalDatePipe, MoneyPipe, AccountNumberPipe, LabelPipe],
  template: `
  <h1>{{ 'adm.requests.title' | t }}</h1>
  <div class="panel">
    <p class="muted">{{ 'adm.requests.hint' | t }}</p>
    <div *ngFor="let a of requests" class="request">
      <div class="row-between">
        <div>
          <strong>{{ a.accountType | label:'accountType' }}</strong>
          <span class="muted"> · {{ a.accountNumber | acctNo }} · {{ 'adm.customer' | t }} <span class="num">{{ a.customerId | acctNo }}</span> · {{ a.balance | money }}</span>
        </div>
        <span class="badge">{{ a.openingStatus | label:'openingStatus' }}</span>
      </div>
      <label>{{ 'adm.reason' | t }}
        <input [(ngModel)]="reasons[a.id]" [name]="'reason' + a.id" [placeholder]="'adm.reasonHint' | t">
      </label>
      <div>
        <button class="action" (click)="decide(a.id, true)">{{ 'admin.approve' | t }}</button>
        <button class="action danger" (click)="decide(a.id, false)">{{ 'admin.reject' | t }}</button>
      </div>
    </div>
    <p class="muted" *ngIf="requests.length === 0">{{ 'adm.noPendingRequests' | t }}</p>
    <app-notice kind="error" *ngIf="error">{{ error | t }}</app-notice>
    <app-notice kind="success" *ngIf="decided">{{ decided | t }}</app-notice>
  </div>`,
  styles: [`
    :host { display: block; }
  `]
})
export class AdminRequestsComponent implements OnInit {
  private admin = inject(AdminService);

  requests: AdminAccount[] = [];
  reasons: Record<number, string> = {};
  error = '';
  decided = '';

  ngOnInit() {
    this.load();
  }

  load() {
    this.admin.accountRequests().subscribe({
      next: list => this.requests = list,
      error: e => this.error = errorKey(e)
    });
  }

  decide(accountId: number, approved: boolean) {
    this.error = '';
    this.decided = '';
    const reason = (this.reasons[accountId] || '').trim();
    if (!reason) {
      this.error = 'adm.reasonRequired';
      return;
    }
    this.admin.decideAccountRequest(accountId, approved, reason).subscribe({
      next: () => {
        this.decided = approved ? 'adm.requests.approved' : 'adm.requests.rejected';
        this.reasons[accountId] = '';
        this.load();
      },
      error: e => this.error = errorKey(e)
    });
  }
}
