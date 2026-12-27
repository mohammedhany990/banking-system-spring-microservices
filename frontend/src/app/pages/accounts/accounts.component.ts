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
      <label>{{ 'accounts.type' | t }}
        <select [(ngModel)]="newType">
          <option value="SAVINGS">{{ 'accounts.savings' | t }}</option>
          <option value="CURRENT">{{ 'accounts.current' | t }}</option>
        </select>
      </label>
      <button class="inline-btn" (click)="create()" [disabled]="creating">{{ 'common.submit' | t }}</button>
    </div>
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
        <span class="badge" [class.off]="!a.active">{{ (a.active ? 'accounts.active' : 'accounts.inactive') | t }}</span>
        <span class="badge" *ngIf="a.openingStatus && a.openingStatus !== 'OPEN'"
              [class.off]="a.openingStatus === 'REJECTED'">{{ a.openingStatus | label:'openingStatus' }}</span>
        <button class="link" (click)="toggle(a)">{{ (a.active ? 'accounts.deactivate' : 'accounts.activate') | t }}</button>
      </div>
    </div>
  </div>
  <p class="muted" *ngIf="accounts.length === 0">{{ 'common.none' | t }}</p>`
})
export class AccountsComponent implements OnInit {
  private auth = inject(AuthService);
  private banking = inject(BankingService);

  accounts: Account[] = [];
  newType = 'SAVINGS';
  creating = false;
  created = false;
  error = '';

  ngOnInit() {
    this.load();
  }

  load() {
    const cid = this.auth.customerId;
    if (cid) {
      this.banking.getMyAccounts(cid).subscribe(a => this.accounts = a);
    }
  }

  create() {
    const cid = this.auth.customerId;
    if (!cid) { return; }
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
