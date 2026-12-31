import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { AdminService, AdminCustomer, AdminCustomerFile } from '../core/admin.service';
import { TranslatePipe } from '../core/translate.pipe';
import { LocalDatePipe, MoneyPipe, AccountNumberPipe } from '../core/local-format.pipe';
import { LabelPipe } from '../core/label.pipe';
import { errorKey } from '../core/api-error';
import { NoticeComponent } from '../core/notice.component';

/** Find a customer, read their file, and freeze, suspend or reactivate them with a reason. */
@Component({
  selector: 'app-admin-customers',
  standalone: true,
  imports: [NoticeComponent, CommonModule, FormsModule, TranslatePipe, LocalDatePipe, MoneyPipe, AccountNumberPipe, LabelPipe],
  template: `
  <h1>{{ 'adm.nav.customers' | t }}</h1>

  <div class="panel">
    <label>{{ 'adm.search' | t }}
      <input [(ngModel)]="search" name="search" [placeholder]="'adm.searchHint' | t" (keyup.enter)="run()">
    </label>
    <button class="action" (click)="run()">{{ 'adm.search' | t }}</button>
    <table class="table" *ngIf="customers.length > 0">
      <thead><tr>
        <th>{{ 'adm.name' | t }}</th><th>{{ 'adm.email' | t }}</th><th>{{ 'adm.status' | t }}</th><th>{{ 'common.actions' | t }}</th>
      </tr></thead>
      <tbody>
        <tr *ngFor="let c of customers">
          <td>{{ c.firstName }} {{ c.lastName }}</td>
          <td>{{ c.username }}</td>
          <td><span class="badge" [class.off]="c.status !== 'ACTIVE'">{{ c.status | label:'customerStatus' }}</span></td>
          <td><button class="action" (click)="open(c.id)">{{ 'adm.openFile' | t }}</button></td>
        </tr>
      </tbody>
    </table>
    <p class="muted" *ngIf="customers.length === 0 && searched">{{ 'adm.noResults' | t }}</p>
    <app-notice kind="error" *ngIf="error">{{ error | t }}</app-notice>
  </div>

  <div class="panel" *ngIf="file">
    <h2>{{ file.customer.firstName }} {{ file.customer.lastName }} <span class="muted">({{ file.customer.username }})</span></h2>
    <p class="muted">{{ file.customer.email }} · {{ file.customer.phone || '—' }}</p>
    <p>
      <span class="badge" [class.off]="file.customer.status !== 'ACTIVE'">{{ file.customer.status | label:'customerStatus' }}</span>
      <span class="muted" *ngIf="file.customer.statusReason"> · {{ file.customer.statusReason }}</span>
    </p>

    <label>{{ 'adm.reason' | t }}<input [(ngModel)]="statusReason" name="statusReason" [placeholder]="'adm.reasonHint' | t"></label>
    <div>
      <button class="action" (click)="setStatus('FROZEN')">{{ 'adm.freeze' | t }}</button>
      <button class="action danger" (click)="setStatus('SUSPENDED')">{{ 'adm.suspend' | t }}</button>
      <button class="action" (click)="setStatus('ACTIVE')">{{ 'adm.reactivate' | t }}</button>
    </div>
    <app-notice kind="success" *ngIf="statusDone">{{ statusDone | t }}</app-notice>

    <h2>{{ 'adm.accounts' | t }}</h2>
    <table class="table" *ngIf="file.accounts.length > 0">
      <thead><tr><th>{{ 'adm.number' | t }}</th><th>{{ 'adm.type' | t }}</th><th>{{ 'adm.balance' | t }}</th><th>{{ 'adm.status' | t }}</th></tr></thead>
      <tbody>
        <tr *ngFor="let a of file.accounts">
          <td>{{ a.accountNumber | acctNo }}</td>
          <td>{{ a.accountType | label:'accountType' }}</td>
          <td>{{ a.balance | money }}</td>
          <td><span class="badge" [class.off]="!a.active">{{ (a.active ? 'adm.on' : 'adm.off') | t }}</span></td>
        </tr>
      </tbody>
    </table>
    <p class="muted" *ngIf="file.accounts.length === 0">{{ 'common.none' | t }}</p>

    <h2>{{ 'nav.cards' | t }}</h2>
    <table class="table" *ngIf="file.cards.length > 0">
      <thead><tr><th>{{ 'adm.card' | t }}</th><th>{{ 'adm.type' | t }}</th><th>{{ 'adm.status' | t }}</th></tr></thead>
      <tbody>
        <tr *ngFor="let c of file.cards">
          <td class="num">{{ c.cardNumber }}</td>
          <td>{{ c.cardType | label:'cardType' }}</td>
          <td>{{ c.status | label:'cardStatus' }}</td>
        </tr>
      </tbody>
    </table>
    <p class="muted" *ngIf="file.cards.length === 0">{{ 'common.none' | t }}</p>

    <h2>{{ 'nav.loans' | t }}</h2>
    <table class="table" *ngIf="file.loans.length > 0">
      <thead><tr><th>{{ 'adm.amount' | t }}</th><th>{{ 'adm.term' | t }}</th><th>{{ 'adm.status' | t }}</th></tr></thead>
      <tbody>
        <tr *ngFor="let l of file.loans">
          <td>{{ l.amount | money }}</td>
          <td>{{ l.termInMonths }}</td>
          <td>{{ l.status | label:'loanStatus' }}</td>
        </tr>
      </tbody>
    </table>
    <p class="muted" *ngIf="file.loans.length === 0">{{ 'common.none' | t }}</p>

    <h2>{{ 'adm.recentActivity' | t }}</h2>
    <table class="table" *ngIf="file.recentActivity.length > 0">
      <thead><tr><th>{{ 'admin.when' | t }}</th><th>{{ 'adm.type' | t }}</th><th>{{ 'adm.amount' | t }}</th></tr></thead>
      <tbody>
        <tr *ngFor="let m of file.recentActivity">
          <td>{{ m.transactionDate | localDate:'datetime' }}</td>
          <td>{{ m.transactionType | label:'transactionType' }}</td>
          <td>{{ m.amount | money }}</td>
        </tr>
      </tbody>
    </table>
    <p class="muted" *ngIf="file.recentActivity.length === 0">{{ 'common.none' | t }}</p>
  </div>`,
  styles: [`
    :host { display: block; }
  `]
})
export class AdminCustomersComponent implements OnInit {
  private admin = inject(AdminService);
  private route = inject(ActivatedRoute);

  search = '';
  searched = false;
  customers: AdminCustomer[] = [];
  file: AdminCustomerFile | null = null;
  statusReason = '';
  statusDone = '';
  error = '';

  ngOnInit() {
    this.route.paramMap.subscribe(params => {
      const customerId = Number(params.get('customerId'));
      if (Number.isSafeInteger(customerId) && customerId > 0) {
        this.open(customerId);
      } else {
        this.run();
      }
    });
  }

  run() {
    this.error = '';
    this.searched = true;
    this.admin.customers(this.search, 0, 20).subscribe({
      next: page => this.customers = page.content,
      error: e => this.error = errorKey(e)
    });
  }

  open(customerId: number) {
    this.error = '';
    this.statusDone = '';
    this.file = null;
    this.admin.customerFile(customerId).subscribe({
      next: file => this.file = file,
      error: e => this.error = errorKey(e)
    });
  }

  setStatus(status: string) {
    if (!this.file) {
      return;
    }
    this.error = '';
    this.statusDone = '';
    const reason = this.statusReason.trim();
    if (!reason) {
      this.error = 'adm.reasonRequired';
      return;
    }
    this.admin.setCustomerStatus(this.file.customer.id, status, reason).subscribe({
      next: customer => {
        this.statusDone = 'adm.statusChanged';
        this.statusReason = '';
        if (this.file) {
          this.file = { ...this.file, customer };
        }
      },
      error: e => this.error = errorKey(e)
    });
  }
}
