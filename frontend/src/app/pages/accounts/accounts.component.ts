import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { BankingService, Account } from '../../core/banking.service';
import { TranslatePipe } from '../../core/translate.pipe';
import { LabelPipe } from '../../core/label.pipe';
import { MoneyPipe, AccountNumberPipe } from '../../core/local-format.pipe';
import { errorKey } from '../../core/api-error';
import { ProblemReferenceComponent } from '../../core/problem-reference.component';
import { NoticeComponent } from '../../core/notice.component';

@Component({
  selector: 'app-accounts',
  standalone: true,
  imports: [NoticeComponent, CommonModule, FormsModule, RouterModule, TranslatePipe, LabelPipe, MoneyPipe, AccountNumberPipe, ProblemReferenceComponent],
  template: `
  <h1>{{ 'accounts.title' | t }}</h1>

  <div class="panel">
    <h2>{{ 'accounts.new' | t }}</h2>
    <div class="form-row">
      <ng-container *ngIf="availableTypes.length > 0">
        <label>{{ 'accounts.type' | t }}
          <select [(ngModel)]="newType">
            <option *ngFor="let type of availableTypes" [value]="type">{{ typeKey(type) | t }}</option>
          </select>
        </label>
        <button class="inline-btn" (click)="create()" [disabled]="creating">{{ 'common.submit' | t }}</button>
      </ng-container>
    </div>
    <p class="muted small-text" *ngIf="heldTypes.length > 0">{{ 'accounts.youHold' | t }}:
      <span *ngFor="let type of heldTypes; let last = last">{{ typeKey(type) | t }}{{ last ? '' : ' · ' }}</span>
    </p>
    <p class="muted small-text" *ngIf="availableTypes.length === 0">{{ 'accounts.allTypesHeld' | t }}</p>
    <app-notice kind="success" *ngIf="created">{{ 'accounts.created' | t }}</app-notice>
    <app-notice kind="error" *ngIf="error">{{ error | t }}</app-notice>
    <app-problem-reference></app-problem-reference>
  </div>

  <div class="panel" *ngFor="let a of accounts">
    <div class="row-between">
      <div>
        <a [routerLink]="['/accounts', a.id]" class="acct-link">{{ a.accountType | label:'accountType' }} · <span class="num">{{ a.accountNumber | acctNo }}</span></a>
        <div class="muted">{{ 'accounts.balance' | t }}: {{ a.balance | money }}</div>
        <div class="muted small-text" *ngIf="a.iban">{{ 'accounts.iban' | t }}: <span class="num">{{ a.iban | acctNo:true }}</span></div>
      </div>
      <div class="row-actions">
        <span class="badge" *ngIf="a.openingStatus && a.openingStatus !== 'OPEN'"
              [class.off]="a.openingStatus === 'REJECTED'">{{ a.openingStatus | label:'openingStatus' }}</span>
        <button type="button" class="state-toggle" [class.off]="!a.active" (click)="toggle(a)">
          <span class="dot" aria-hidden="true"></span>
          <span class="state">{{ (a.active ? 'accounts.active' : 'accounts.inactive') | t }}</span>
          <span class="action">{{ (a.active ? 'accounts.deactivate' : 'accounts.activate') | t }}</span>
        </button>
      </div>
    </div>
  </div>
  <p class="muted" *ngIf="accounts.length === 0">{{ 'common.none' | t }}</p>`,
  styles: [`
    .state-toggle {
      display: inline-flex; align-items: center; gap: 8px; width: auto;
      background: var(--accent-soft); color: var(--accent); border: 1px solid transparent;
      border-radius: 999px; padding: 5px 12px; font-size: .78rem; font-weight: 650; cursor: pointer;
    }
    .state-toggle.off { background: var(--danger-soft); color: var(--danger); }
    .state-toggle .dot { width: 7px; height: 7px; border-radius: 50%; background: currentColor; }
    .state-toggle .action { color: var(--muted); font-weight: 600; }
    .state-toggle .action::before { content: '·'; margin-inline-end: 6px; }
    .state-toggle:hover { border-color: currentColor; }
  `]
})
export class AccountsComponent implements OnInit {
  private auth = inject(AuthService);
  private banking = inject(BankingService);

  accounts: Account[] = [];
  newType = 'SAVINGS';

  /** Every type the bank opens in this screen; a customer is offered the ones he does not hold. */
  private static readonly OPENABLE = ['SAVINGS', 'CURRENT'];

  get heldTypes(): string[] {
    return Array.from(new Set(this.accounts.map(a => a.accountType)));
  }

  get availableTypes(): string[] {
    return AccountsComponent.OPENABLE.filter(type => !this.heldTypes.includes(type));
  }

  typeKey(type: string): string {
    return `accounts.${type.toLowerCase()}`;
  }
  creating = false;
  created = false;
  error = '';

  ngOnInit() {
    this.load();
  }

  load() {
    const cid = this.auth.customerId;
    if (cid) {
      this.banking.getMyAccounts(cid).subscribe(a => {
        this.accounts = a;
        // The field opens on a type this customer can still open, never on one he already holds.
        if (!this.availableTypes.includes(this.newType)) {
          this.newType = this.availableTypes[0] ?? '';
        }
      });
    }
  }

  create() {
    const cid = this.auth.customerId;
    if (!cid || this.availableTypes.length === 0) { return; }
    if (!this.availableTypes.includes(this.newType)) { this.newType = this.availableTypes[0]; }
    this.creating = true;
    this.created = false;
    this.error = '';
    this.banking.createAccount(cid, this.newType).subscribe({
      next: () => { this.creating = false; this.created = true; this.load(); },
      error: e => { this.creating = false; this.error = errorKey(e); }
    });
  }

  toggle(a: Account) {
    this.banking.setAccountActive(a.id, !a.active).subscribe(() => this.load());
  }
}
