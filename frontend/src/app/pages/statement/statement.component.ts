import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterModule } from '@angular/router';
import { BankingService, Account, Page, TransactionItem } from '../../core/banking.service';
import { TranslatePipe } from '../../core/translate.pipe';
import { TranslateService } from '../../core/translate.service';
import { LabelPipe } from '../../core/label.pipe';
import { LocalDatePipe, MoneyPipe, AccountNumberPipe } from '../../core/local-format.pipe';

/**
 * A statement laid out for paper, built from the same data the account page shows.
 *
 * The PDF is made by the browser's own print engine, which is the only thing here that shapes
 * Arabic correctly. A server-side PDF library renders Arabic letters unjoined and in the wrong
 * order, and a statement in broken Arabic would be worse than none.
 */
@Component({
  selector: 'app-statement',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterModule, TranslatePipe, LabelPipe, LocalDatePipe, MoneyPipe, AccountNumberPipe],
  template: `
  <div class="print-bar no-print">
    <a routerLink="/accounts" class="muted">← {{ 'common.back' | t }}</a>
    <span class="spacer"></span>
    <button class="inline-btn" (click)="print()">{{ 'statements.savePdf' | t }}</button>
  </div>

  <div class="statement-sheet" *ngIf="account">
    <header class="statement-head">
      <div>
        <h1>{{ 'statements.heading' | t }}</h1>
        <p class="muted">{{ 'statements.issuedBy' | t }}</p>
      </div>
      <div class="statement-account">
        <div><strong>{{ account.accountType | label:'accountType' }}</strong></div>
        <div class="num">{{ account.accountNumber | acctNo }}</div>
        <div class="num" *ngIf="account.iban">{{ account.iban | acctNo:true }}</div>
      </div>
    </header>

    <div class="statement-period">
      <span>{{ 'statements.period' | t }}:</span>
      <span *ngIf="from || to">{{ (from || '…') | localDate }} — {{ (to || '…') | localDate }}</span>
      <span *ngIf="!from && !to">{{ 'statements.allTime' | t }}</span>
      <span class="spacer"></span>
      <span>{{ 'statements.generatedOn' | t }} {{ today | localDate }}</span>
    </div>

    <table class="table statement-table" *ngIf="rows.length > 0">
      <thead><tr>
        <th>{{ 'common.date' | t }}</th>
        <th>{{ 'common.description' | t }}</th>
        <th>{{ 'common.reference' | t }}</th>
        <th>{{ 'common.amount' | t }}</th>
        <th>{{ 'common.status' | t }}</th>
      </tr></thead>
      <tbody>
        <tr *ngFor="let tx of rows">
          <td>{{ tx.transactionDate | localDate:'datetime' }}</td>
          <td>{{ tx.transactionType | label:'txnType' }}</td>
          <td class="num">{{ tx.referenceNumber | acctNo }}</td>
          <td class="num">{{ tx.amount | money:(tx.transactionType === 'DEPOSIT' ? '+' : '-') }}</td>
          <td>{{ tx.transactionStatus | label:'txnStatus' }}</td>
        </tr>
      </tbody>
    </table>
    <p class="muted" *ngIf="rows.length === 0">{{ 'common.none' | t }}</p>

    <footer class="statement-foot">
      <span>{{ 'statements.footNote' | t }}</span>
    </footer>
  </div>`
})
export class StatementComponent implements OnInit {
  private route = inject(ActivatedRoute);
  private banking = inject(BankingService);
  private translate = inject(TranslateService);

  account: Account | null = null;
  rows: TransactionItem[] = [];
  from = '';
  to = '';
  today = new Date();

  ngOnInit() {
    const id = Number(this.route.snapshot.paramMap.get('id'));
    const query = this.route.snapshot.queryParamMap;
    this.from = query.get('from') || '';
    this.to = query.get('to') || '';
    this.banking.getAccount(id).subscribe(a => this.account = a);
    this.banking.history(id, this.asIso(this.from), this.asIso(this.to, true), 0, 100)
      .subscribe((page: Page<TransactionItem>) => this.rows = page.content);
  }

  print() {
    window.print();
  }

  private asIso(date: string, endOfDay = false): string | null {
    if (!date) { return null; }
    return `${date}T${endOfDay ? '23:59:59' : '00:00:00'}`;
  }
}
