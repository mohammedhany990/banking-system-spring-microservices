import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { AdminService, AdminAccountApplication } from '../core/admin.service';
import { TranslatePipe } from '../core/translate.pipe';
import { LocalDatePipe, AccountNumberPipe } from '../core/local-format.pipe';
import { LabelPipe } from '../core/label.pipe';
import { errorKey } from '../core/api-error';
import { NoticeComponent } from '../core/notice.component';

@Component({
  selector: 'app-admin-requests',
  standalone: true,
  imports: [NoticeComponent, CommonModule, FormsModule, TranslatePipe, LocalDatePipe, AccountNumberPipe, LabelPipe],
  template: `
  <h1>{{ 'adm.applications.title' | t }}</h1>
  <div class="panel">
    <p class="muted">{{ 'adm.applications.hint' | t }}</p>
    <app-notice kind="error" *ngIf="error">{{ error | t }}</app-notice>
    <app-notice kind="success" *ngIf="message">{{ message | t }}</app-notice>

    <div *ngFor="let a of applications" class="application">
      <div class="row-between">
        <div>
          <strong>{{ a.fullName }}</strong>
          <span class="muted"> · {{ a.accountType | label:'accountType' }} · {{ 'adm.customer' | t }} <span class="num">{{ a.customerId | acctNo }}</span></span>
        </div>
        <span class="badge" [class.off]="a.status === 'REJECTED'" [class.pending]="a.status === 'SUBMITTED' || a.status === 'IN_REVIEW'">{{ a.status | label:'applicationStatus' }}</span>
      </div>

      <dl class="facts">
        <div><dt>{{ 'adm.applications.nationalId' | t }}</dt><dd class="num" dir="ltr">{{ a.nationalId }}</dd></div>
        <div><dt>{{ 'adm.applications.dateOfBirth' | t }}</dt><dd class="num">{{ a.dateOfBirth | localDate }}</dd></div>
        <div><dt>{{ 'adm.applications.address' | t }}</dt><dd>{{ a.address }}<span *ngIf="a.city"> · {{ a.city }}</span></dd></div>
        <div><dt>{{ 'adm.applications.contact' | t }}</dt><dd class="num" dir="ltr">{{ a.contactPhone }}<span *ngIf="a.contactEmail"> · {{ a.contactEmail }}</span></dd></div>
        <div><dt>{{ 'adm.applications.submitted' | t }}</dt><dd>{{ a.submittedAt | localDate:'datetime' }}</dd></div>
        <div *ngIf="a.reviewedBy"><dt>{{ 'adm.applications.reviewedBy' | t }}</dt><dd>{{ a.reviewedBy }}</dd></div>
        <div *ngIf="a.accountNumber"><dt>{{ 'adm.applications.accountOpened' | t }}</dt><dd class="num">{{ a.accountNumber | acctNo }}</dd></div>
      </dl>

      <label>{{ 'adm.applications.reason' | t }}
        <input [(ngModel)]="reasons[a.id]" [name]="'reason' + a.id" [placeholder]="'adm.applications.reasonHint' | t" maxlength="500">
      </label>

      <div class="actions">
        <button *ngIf="a.status === 'SUBMITTED'" class="action" (click)="startReview(a)">{{ 'adm.applications.startReview' | t }}</button>
        <button class="action primary" (click)="decide(a, true)">{{ 'adm.applications.approve' | t }}</button>
        <button class="action danger" (click)="decide(a, false)">{{ 'adm.applications.reject' | t }}</button>
      </div>
    </div>

    <p class="muted" *ngIf="applications.length === 0">{{ 'adm.applications.none' | t }}</p>
  </div>`,
  styles: [`
    .application { padding: 14px 0; border-top: 1px solid var(--border); }
    .application:first-of-type { border-top: none; }
    .facts { display: grid; grid-template-columns: repeat(auto-fit, minmax(190px, 1fr)); gap: 8px 18px; margin: 10px 0; }
    .facts dt { color: var(--muted); font-size: .76rem; }
    .facts dd { margin: 2px 0 0; font-size: .9rem; }
    .actions { display: flex; gap: 8px; flex-wrap: wrap; align-items: center; }
    .actions .action { width: auto; }
    .actions .action.primary { background: var(--brand); border-color: var(--brand); color: #fff; box-shadow: var(--shadow-sm); }
    .actions .action.primary:hover { background: var(--brand-strong); border-color: var(--brand-strong); color: #fff; }
    .actions .action.danger { background: transparent; color: var(--danger); border: 1px solid var(--border); box-shadow: none; }
    .badge.pending { background: var(--accent-soft); color: var(--accent); }
  `]
})
export class AdminRequestsComponent implements OnInit {
  private admin = inject(AdminService);

  applications: AdminAccountApplication[] = [];
  reasons: Record<number, string> = {};
  error = '';
  message = '';

  ngOnInit() {
    this.load();
  }

  load() {
    this.admin.accountApplications().subscribe({
      next: list => this.applications = list,
      error: e => this.error = errorKey(e)
    });
  }

  startReview(application: AdminAccountApplication) {
    this.clear();
    this.admin.startApplicationReview(application.id).subscribe({
      next: () => {
        this.message = 'adm.applications.reviewStarted';
        this.load();
      },
      error: e => this.error = errorKey(e)
    });
  }

  decide(application: AdminAccountApplication, approved: boolean) {
    this.clear();
    const reason = (this.reasons[application.id] || '').trim();
    if (!approved && !reason) {
      this.error = 'adm.reasonRequired';
      return;
    }
    this.admin.decideAccountApplication(application.id, approved, reason).subscribe({
      next: () => {
        this.message = approved ? 'adm.applications.approved' : 'adm.applications.rejected';
        this.reasons[application.id] = '';
        this.load();
      },
      error: e => this.error = errorKey(e)
    });
  }

  private clear() {
    this.error = '';
    this.message = '';
  }
}
