import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterModule } from '@angular/router';
import { BankingService, BankAccount, Page, TransactionItem } from '../../core/banking.service';
import { TranslatePipe } from '../../core/translate.pipe';

@Component({
  selector: 'app-account-detail',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterModule, TranslatePipe],
  template: `
  <a routerLink="/accounts" class="muted">← {{ 'common.back' | t }}</a>
  <div *ngIf="account">
    <h1>{{ account.accountType }} · {{ account.accountNumber }}</h1>
    <div class="stat-card total">
      <div class="stat-label">{{ 'accounts.balance' | t }}</div>
      <div class="stat-value">{{ account.balance | number:'1.2-2' }} <span>{{ 'common.egp' | t }}</span></div>
    </div>

    <h2>{{ 'accountDetail.history' | t }}</h2>
    <div class="panel">
      <div class="form-row">
        <label>{{ 'statements.start' | t }}<input type="date" [(ngModel)]="from" (change)="loadPage(0)"></label>
        <label>{{ 'statements.end' | t }}<input type="date" [(ngModel)]="to" (change)="loadPage(0)"></label>
        <button class="inline-btn" (click)="downloadCsv()">{{ 'statements.downloadCsv' | t }}</button>
      </div>
      <table class="table" *ngIf="page && page.content.length > 0">
        <thead><tr>
          <th>{{ 'common.date' | t }}</th><th>{{ 'common.description' | t }}</th>
          <th>{{ 'common.amount' | t }}</th><th>{{ 'accountDetail.balanceAfter' | t }}</th><th>{{ 'common.status' | t }}</th>
        </tr></thead>
        <tbody>
          <tr *ngFor="let tx of page.content">
            <td>{{ tx.transactionDate | date:'yyyy-MM-dd HH:mm' }}</td>
            <td>{{ tx.transactionType }} · {{ tx.referenceNumber }}</td>
            <td [class.neg]="tx.transactionType !== 'DEPOSIT'">
              {{ tx.transactionType === 'DEPOSIT' ? '+' : '-' }}{{ tx.amount | number:'1.2-2' }}
            </td>
            <td>{{ tx.balanceAfterTransaction | number:'1.2-2' }}</td>
            <td><span class="badge" [class.off]="tx.transactionStatus !== 'SUCCESS'">{{ tx.transactionStatus }}</span></td>
          </tr>
        </tbody>
      </table>
      <p class="muted" *ngIf="page && page.content.length === 0">{{ 'common.none' | t }}</p>
      <div class="pager" *ngIf="page && page.totalPages > 1">
        <button class="link" (click)="loadPage(page.number - 1)" [disabled]="page.number === 0">‹</button>
        <span>{{ page.number + 1 }} / {{ page.totalPages }}</span>
        <button class="link" (click)="loadPage(page.number + 1)" [disabled]="page.number + 1 >= page.totalPages">›</button>
      </div>
    </div>
  </div>
  <p class="muted" *ngIf="!account">{{ 'common.loading' | t }}</p>`
})
export class AccountDetailComponent implements OnInit {
  private route = inject(ActivatedRoute);
  private banking = inject(BankingService);

  account: BankAccount | null = null;
  page: Page<TransactionItem> | null = null;
  from = '';
  to = '';
  private id = 0;

  ngOnInit() {
    this.id = Number(this.route.snapshot.paramMap.get('id'));
    this.banking.getAccount(this.id).subscribe(a => this.account = a);
    this.loadPage(0);
  }

  loadPage(n: number) {
    this.banking.history(this.id, this.asIso(this.from), this.asIso(this.to, true), n, 20)
      .subscribe(p => this.page = p);
  }

  downloadCsv() {
    this.banking.statementCsv(this.id, this.asIso(this.from), this.asIso(this.to, true)).subscribe(csv => {
      const blob = new Blob([csv], { type: 'text/csv' });
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `statement-${this.id}.csv`;
      a.click();
      URL.revokeObjectURL(url);
    });
  }

  private asIso(date: string, endOfDay = false): string | null {
    if (!date) { return null; }
    return `${date}T${endOfDay ? '23:59:59' : '00:00:00'}`;
  }
}
