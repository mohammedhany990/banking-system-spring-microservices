import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { AuthService } from '../../core/auth.service';
import { BankingService, Account, BillPayment, BillerView } from '../../core/banking.service';
import { TranslateService } from '../../core/translate.service';
import { TranslatePipe } from '../../core/translate.pipe';
import { LabelPipe } from '../../core/label.pipe';
import { LocalDatePipe, MoneyPipe } from '../../core/local-format.pipe';
import { errorKey } from '../../core/api-error';
import { ProblemReferenceComponent } from '../../core/problem-reference.component';
import { NoticeComponent } from '../../core/notice.component';
import { SectionState, SectionStateComponent } from '../../core/section-state.component';

@Component({
  selector: 'app-bills',
  standalone: true,
  imports: [NoticeComponent, SectionStateComponent, CommonModule, FormsModule, TranslatePipe, LabelPipe, LocalDatePipe, MoneyPipe, ProblemReferenceComponent],
  template: `
  <h1>{{ 'bills.title' | t }}</h1>

  <div class="panel">
    <div class="form-row">
      <label>{{ 'bills.biller' | t }}
        <select [(ngModel)]="billerCode" (ngModelChange)="reset()" [disabled]="billersState !== 'ready'">
          <option *ngIf="billersState !== 'ready'" [ngValue]="null" disabled>{{ providerHint }}</option>
          <option *ngFor="let b of billers" [ngValue]="b.code">{{ name(b.code) }}</option>
        </select>
      </label>
      <label>{{ 'common.account' | t }}
        <select [(ngModel)]="accountId" (ngModelChange)="reset()" [disabled]="activeAccounts.length === 0">
          <option *ngIf="accountsState !== 'ready'" [ngValue]="null" disabled>{{ accountHint }}</option>
          <option *ngFor="let a of activeAccounts" [ngValue]="a.id">{{ a.accountType | label:'accountType' }} · {{ a.accountNumber }}</option>
        </select>
      </label>
    </div>
    <p class="muted small-text" *ngIf="billersState === 'failed'">
      {{ 'bills.billersFailed' | t }}
      <button class="link" type="button" (click)="loadBillers()">{{ 'section.retry' | t }}</button>
    </p>
    <p class="muted small-text" *ngIf="accountsState === 'failed'">
      {{ 'bills.accountsFailed' | t }}
      <button class="link" type="button" (click)="loadAccounts()">{{ 'section.retry' | t }}</button>
    </p>
    <div class="form-row">
      <label>{{ 'bills.reference' | t }}<input [(ngModel)]="billReference" (ngModelChange)="reset()"></label>
      <label>{{ 'common.amount' | t }}<input type="number" min="0.01" step="0.01" [(ngModel)]="amount" (ngModelChange)="reset()"></label>
    </div>
    <p class="muted" *ngIf="maxAmount">{{ 'bills.limit' | t }} {{ maxAmount | money }}</p>
    <button (click)="ask()" [disabled]="busy || !valid || overLimit">{{ 'bills.pay' | t }}</button>
    <app-notice kind="error" *ngIf="overLimit">{{ 'bills.overLimit' | t }}</app-notice>
    <div class="confirm" *ngIf="pending">
      <strong>{{ 'bills.confirmAsk' | t }}</strong>
      <dl>
        <dt>{{ 'bills.biller' | t }}</dt><dd>{{ billerCode ? name(billerCode) : '' }}</dd>
        <dt>{{ 'bills.reference' | t }}</dt><dd>{{ billReference }}</dd>
        <dt>{{ 'common.amount' | t }}</dt><dd class="num">{{ amount | money }}</dd>
        <dt *ngIf="chosenAccount">{{ 'common.account' | t }}</dt>
        <dd *ngIf="chosenAccount" class="num">{{ chosenAccount.accountType | label:'accountType' }} · {{ chosenAccount.accountNumber }}</dd>
        <dt *ngIf="maxAmount">{{ 'bills.limit' | t }}</dt><dd *ngIf="maxAmount" class="num">{{ maxAmount | money }}</dd>
      </dl>
      <div class="actions">
        <button class="inline-btn" (click)="pay()" [disabled]="busy">{{ 'common.confirm' | t }}</button>
        <button class="link" (click)="pending = false">{{ 'common.cancel' | t }}</button>
      </div>
    </div>
    <app-notice kind="success" *ngIf="paid">{{ 'bills.paid' | t }}</app-notice>
    <app-notice kind="error" *ngIf="error">{{ error | t }}</app-notice>
    <app-problem-reference></app-problem-reference>
  </div>

  <h2>{{ 'bills.history' | t }}</h2>
  <app-section-state [state]="paymentsState" message="bills.historyFailed"
                     (retry)="load()"></app-section-state>
  <div class="panel" *ngIf="paymentsState === 'ready'">
    <table class="table">
      <thead><tr><th>{{ 'common.date' | t }}</th><th>{{ 'bills.biller' | t }}</th><th>{{ 'bills.reference' | t }}</th><th>{{ 'common.amount' | t }}</th><th>{{ 'common.status' | t }}</th></tr></thead>
      <tbody>
        <tr *ngFor="let p of payments">
          <td>{{ p.paidAt | localDate:'datetime' }}</td>
          <td>{{ name(p.billerCode) }}</td>
          <td>{{ p.billReference }}</td>
          <td>{{ p.amount | money }}</td>
          <td><span class="badge" [class.off]="p.status !== 'COMPLETED' && p.status !== 'PENDING'" [class.muted]="p.status === 'PENDING'">{{ p.status | label:'billStatus' }}</span></td>
        </tr>
      </tbody>
    </table>
  </div>`,
  styles: [`
    /* The same shape as the reversal confirmation: the question, then one fact per line, then the
       buttons. The heading comes first in the reading direction, not in a row that can run backwards. */
    .confirm { margin-top: 14px; border: 1px solid var(--border-strong); border-radius: 12px; padding: 12px 16px;
      background: var(--surface-2); width: fit-content; max-width: 100%; }
    .confirm dl { display: grid; grid-template-columns: max-content max-content; gap: 4px 10px; margin: 8px 0;
      font-size: 14px; justify-content: start; }
    .confirm dt { color: var(--muted); }
    .confirm dd { margin: 0; }
    .confirm .actions { display: flex; gap: 8px; margin-top: 10px; flex-wrap: wrap; }
    .confirm .actions .inline-btn, .confirm .actions .link { width: auto; flex: 0 0 auto; }
    .form-row .link { width: auto; }
  `]
})
export class BillsComponent implements OnInit {
  private auth = inject(AuthService);
  private banking = inject(BankingService);
  private translate = inject(TranslateService);

  accounts: Account[] = [];
  billers: BillerView[] = [];
  payments: BillPayment[] = [];
  maxAmount = 0;
  billerCode = '';
  accountId: number | null = null;
  billReference = '';
  amount: number | null = null;
  busy = false;
  pending = false;
  paid = false;
  error = '';

  accountsState: SectionState = 'loading';
  billersState: SectionState = 'loading';
  paymentsState: SectionState = 'loading';

  get activeAccounts(): Account[] {
    return this.accounts.filter(a => a.active);
  }

  /** What the closed field says while it has nothing to offer, so it is never an empty box. */
  get providerHint(): string {
    return this.billersState === 'failed' ? 'bills.billersFailed' : 'section.loading';
  }

  get accountHint(): string {
    return this.accountsState === 'failed' ? 'bills.accountsFailed' : 'section.loading';
  }

  /**
   * A biller's name as the bank writes it in the language on screen. The catalogue carries both, so
   * this prints the one it is given rather than translating anything here.
   */
  name(code: string): string {
    const biller = this.billers.find(b => b.code === code);
    if (!biller) {
      return code;
    }
    return this.translate.lang === 'ar' && biller.nameAr ? biller.nameAr : biller.name;
  }

  /** The account the money leaves, so the confirmation can name it instead of pointing back up the form. */
  get chosenAccount(): Account | null {
    return this.activeAccounts.find(a => a.id === this.accountId) ?? null;
  }

  get valid(): boolean {
    return !!(this.billerCode && this.accountId && this.billReference && this.amount && this.amount > 0);
  }

  get overLimit(): boolean {
    return !!this.amount && this.maxAmount > 0 && this.amount > this.maxAmount;
  }

  ngOnInit() {
    this.loadAccounts();
    this.loadBillers();
    this.load();
  }

  loadAccounts() {
    const cid = this.auth.customerId;
    if (!cid) {
      this.accountsState = 'empty';
      return;
    }
    this.accountsState = 'loading';
    this.banking.getMyAccounts(cid).subscribe({
      next: a => {
        this.accounts = a;
        this.accountsState = a.some(x => x.active) ? 'ready' : 'empty';
        const first = a.find(x => x.active);
        if (first && !this.accountId) {
          this.accountId = first.id;
        }
      },
      error: () => this.accountsState = 'failed'
    });
  }

  /**
   * The providers the bank pays. They come from the transaction service, so an empty list is a
   * service that could not answer rather than a bank with nothing to pay, and the field says which.
   */
  loadBillers() {
    this.billersState = 'loading';
    this.banking.listBillers().subscribe({
      next: b => {
        this.billers = b.billers ?? [];
        this.maxAmount = b.maxAmount;
        this.billersState = this.billers.length > 0 ? 'ready' : 'empty';
        if (!this.billerCode && this.billers.length) {
          this.billerCode = this.billers[0].code;
        }
      },
      error: () => {
        this.billers = [];
        this.billersState = 'failed';
      }
    });
  }

  load() {
    this.paymentsState = 'loading';
    this.banking.listBillPayments().subscribe({
      next: p => {
        this.payments = p;
        this.paymentsState = p.length > 0 ? 'ready' : 'empty';
      },
      error: () => {
        this.payments = [];
        this.paymentsState = 'failed';
      }
    });
  }

  reset() {
    this.pending = false;
    this.error = '';
  }

  ask() {
    if (!this.valid || this.overLimit) {
      return;
    }
    this.error = '';
    this.paid = false;
    this.pending = true;
  }

  pay() {
    this.busy = true;
    this.error = '';
    this.paid = false;
    this.banking.payBill(this.accountId!, this.billerCode, this.billReference, Number(this.amount), crypto.randomUUID())
      .subscribe({
        next: () => {
          this.busy = false;
          this.pending = false;
          this.paid = true;
          this.billReference = '';
          this.amount = null;
          this.load();
        },
        error: e => {
          this.busy = false;
          this.pending = false;
          this.error = errorKey(e);
        }
      });
  }
}
