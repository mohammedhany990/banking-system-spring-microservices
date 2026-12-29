import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { AuthService } from '../../core/auth.service';
import { BankingService, Account, Beneficiary, StandingOrder } from '../../core/banking.service';
import { TranslatePipe } from '../../core/translate.pipe';
import { LabelPipe } from '../../core/label.pipe';
import { AccountNumberPipe, LocalDatePipe, MoneyPipe } from '../../core/local-format.pipe';
import { errorKey } from '../../core/api-error';
import { ProblemReferenceComponent } from '../../core/problem-reference.component';
import { NoticeComponent } from '../../core/notice.component';
import { DateFieldComponent } from '../../core/date-field.component';

@Component({
  selector: 'app-standing-orders',
  standalone: true,
  imports: [NoticeComponent, CommonModule, FormsModule, TranslatePipe, LabelPipe, AccountNumberPipe, LocalDatePipe, MoneyPipe, DateFieldComponent, ProblemReferenceComponent],
  template: `
  <h1>{{ 'so.title' | t }}</h1>

  <div class="panel">
    <h2>{{ 'so.new' | t }}</h2>
    <div class="form-row">
      <label>{{ 'so.fromAccount' | t }}
        <select [(ngModel)]="fromAccountId">
          <option *ngFor="let a of activeAccounts" [ngValue]="a.id">{{ a.accountType | label:'accountType' }} · {{ a.accountNumber }}</option>
        </select>
      </label>
      <label>{{ 'so.toAccount' | t }}
        <select [(ngModel)]="toAccountId">
          <optgroup *ngIf="destinationBeneficiaries.length" [label]="'so.beneficiaries' | t">
            <option *ngFor="let b of destinationBeneficiaries" [ngValue]="b.accountId">{{ b.nickname }} · {{ b.accountNumber | acctNo }}</option>
          </optgroup>
          <optgroup *ngIf="destinationAccounts.length" [label]="'so.yourAccounts' | t">
            <option *ngFor="let a of destinationAccounts" [ngValue]="a.id">{{ a.accountType | label:'accountType' }} · {{ a.accountNumber | acctNo }}</option>
          </optgroup>
        </select>
      </label>
    </div>
    <div class="form-row">
      <label>{{ 'common.amount' | t }}<input type="number" min="0.01" step="0.01" [(ngModel)]="amount"></label>
      <label>{{ 'so.frequency' | t }}
        <select [(ngModel)]="frequency">
          <option value="WEEKLY">{{ 'so.weekly' | t }}</option>
          <option value="MONTHLY">{{ 'so.monthly' | t }}</option>
        </select>
      </label>
      <label>{{ 'so.firstDate' | t }}<app-date-field [value]="firstDate" (valueChange)="firstDate = $event"
        [placeholder]="'common.dateFormat' | t"></app-date-field></label>
    </div>
    <label>{{ 'common.description' | t }}<input [(ngModel)]="description"></label>
    <button (click)="create()" [disabled]="!valid">{{ 'common.submit' | t }}</button>
    <app-notice kind="success" *ngIf="created">{{ 'so.created' | t }}</app-notice>
    <app-notice kind="error" *ngIf="error">{{ error | t }}</app-notice>
    <app-problem-reference></app-problem-reference>
  </div>

  <div class="panel" *ngFor="let o of orders">
    <div class="row-between">
      <div>
        <strong>{{ o.amount | money }}</strong>
        <span class="muted"> · {{ o.frequency | label:'frequency' }} · {{ o.description }}</span>
        <div class="muted small-text so-destination">
          {{ 'so.to' | t }}: {{ o.toAccountName }} · {{ o.toAccountNumber | acctNo }}
        </div>
        <div class="muted small-text">
          {{ 'so.nextRun' | t }}: {{ o.nextExecutionDate | localDate }}
          <span *ngIf="o.lastExecutedDate"> · {{ 'so.lastRun' | t }}: {{ o.lastExecutedDate | localDate }}</span>
        </div>
        <div class="error small-text so-failure" *ngIf="o.failureCount > 0">
          <ng-container *ngIf="o.active">{{ 'so.failed' | t }} ({{ o.failureCount }}/3) · </ng-container>
          <ng-container *ngIf="!o.active">{{ 'so.stoppedAfterFailures' | t }} · </ng-container>
          {{ o.lastFailureReason }}
        </div>
      </div>
      <div class="row-actions">
        <span class="badge" [class.off]="!o.active">{{ (o.active ? 'so.active' : 'so.stopped') | t }}</span>
        <button class="link" *ngIf="o.active" (click)="cancel(o.id)">{{ 'common.cancel' | t }}</button>
      </div>
    </div>
  </div>
  <p class="muted" *ngIf="orders.length === 0">{{ 'common.none' | t }}</p>`
})
export class StandingOrdersComponent implements OnInit {
  private auth = inject(AuthService);
  private banking = inject(BankingService);

  accounts: Account[] = [];
  beneficiaries: Beneficiary[] = [];
  orders: StandingOrder[] = [];
  fromAccountId: number | null = null;
  toAccountId: number | null = null;
  amount: number | null = null;
  frequency = 'MONTHLY';
  firstDate = '';
  description = '';
  created = false;
  error = '';

  get activeAccounts(): Account[] {
    return this.accounts.filter(a => a.active);
  }

  get destinationBeneficiaries(): Beneficiary[] {
    return this.beneficiaries.filter(b => b.accountId !== this.fromAccountId);
  }

  get destinationAccounts(): Account[] {
    return this.activeAccounts.filter(a => a.id !== this.fromAccountId);
  }

  get destinationNumber(): string {
    const saved = this.beneficiaries.find(b => b.accountId === this.toAccountId);
    if (saved) { return saved.accountNumber; }
    const own = this.accounts.find(a => a.id === this.toAccountId);
    return own ? own.accountNumber : '';
  }

  get valid(): boolean {
    return !!(this.fromAccountId && this.toAccountId && this.amount && this.amount > 0 && this.firstDate);
  }

  ngOnInit() {
    const cid = this.auth.customerId;
    if (cid) {
      this.banking.getMyAccounts(cid).subscribe(a => { this.accounts = a; const first = a.find(x => x.active); if (first && !this.fromAccountId) { this.fromAccountId = first.id; } });
    }
    this.banking.listBeneficiaries().subscribe(b => this.beneficiaries = b);
    this.load();
  }

  load() {
    this.banking.listStandingOrders().subscribe(o => this.orders = o);
  }

  create() {
    this.error = '';
    this.created = false;
    this.banking.createStandingOrder(this.fromAccountId!, this.toAccountId, this.destinationNumber,
      Number(this.amount), this.description, this.frequency, this.firstDate).subscribe({
      next: () => { this.created = true; this.load(); },
      error: e => this.error = errorKey(e)
    });
  }

  cancel(id: number) {
    this.banking.cancelStandingOrder(id).subscribe(() => this.load());
  }
}
