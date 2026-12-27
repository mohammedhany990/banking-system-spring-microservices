import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterModule } from '@angular/router';
import { BankingService, Account, Page, TransactionItem } from '../../core/banking.service';
import { TranslatePipe } from '../../core/translate.pipe';
import { LabelPipe } from '../../core/label.pipe';
import { LocalDatePipe, MoneyPipe, AccountNumberPipe } from '../../core/local-format.pipe';

interface StatementRow {
  date: string;
  type: string;
  reference: string;
  amount: number;
  signed: number;
  status: string;
  runningBalance: number;
}

interface StatementPage {
  number: number;
  rows: StatementRow[];
}

/**
 * A statement laid out for paper, built from the same data the account page shows.
 *
 * The PDF comes from the browser's own print engine, which is the only thing here that shapes
 * Arabic correctly: a server-side PDF library renders Arabic letters unjoined and in the wrong
 * order. The page is paginated here rather than left to the browser, so every page carries its
 * own number and its own header, and the running balance is computed from the opening balance
 * of the period rather than only showing what happens to be on screen.
 */
@Component({
  selector: 'app-statement',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterModule, TranslatePipe, LabelPipe, LocalDatePipe, MoneyPipe, AccountNumberPipe],
  template: `
  <div class="print-bar no-print">
    <a routerLink="/accounts" class="muted">← {{ 'common.back' | t }}</a>
    <span class="spacer"></span>
    <button class="inline-btn" (click)="print()">{{ 'statements.printSave' | t }}</button>
  </div>

  <div class="statement-page" *ngFor="let sheet of pages; let last = last" [class.page-break]="!last">
    <header class="statement-head">
      <div>
        <h1>{{ 'statements.heading' | t }}</h1>
        <p class="muted">{{ 'statements.issuedBy' | t }}</p>
      </div>
      <div class="statement-account" *ngIf="account">
        <div><strong>{{ account.accountType | label:'accountType' }}</strong></div>
        <div class="num">{{ account.accountNumber | acctNo }}</div>
        <div class="num" *ngIf="account.iban">{{ 'accounts.iban' | t }}: {{ account.iban | acctNo:true }}</div>
      </div>
    </header>

    <div class="statement-period">
      <span>{{ 'statements.period' | t }}:</span>
      <span *ngIf="from || to">{{ (from || '…') | localDate }} — {{ (to || '…') | localDate }}</span>
      <span *ngIf="!from && !to">{{ 'statements.allTime' | t }}</span>
      <span class="spacer"></span>
      <span *ngIf="account">{{ 'statements.closingBalance' | t }}: {{ account.balance | money }}</span>
    </div>

    <table class="table statement-table">
      <thead><tr>
        <th>{{ 'common.date' | t }}</th>
        <th>{{ 'common.description' | t }}</th>
        <th>{{ 'common.reference' | t }}</th>
        <th>{{ 'common.amount' | t }}</th>
        <th>{{ 'statements.runningBalance' | t }}</th>
        <th>{{ 'common.status' | t }}</th>
      </tr></thead>
      <tbody>
        <tr *ngFor="let row of sheet.rows">
          <td>{{ row.date | localDate:'datetime' }}</td>
          <td>{{ row.type | label:'txnType' }}</td>
          <td class="num">{{ row.reference | acctNo }}</td>
          <td class="num">{{ row.amount | money:(row.signed > 0 ? '+' : '-') }}</td>
          <td class="num">{{ row.runningBalance | money }}</td>
          <td>{{ row.status | label:'txnStatus' }}</td>
        </tr>
      </tbody>
    </table>

    <p class="muted" *ngIf="rows.length === 0">{{ 'common.none' | t }}</p>

    <footer class="statement-foot">
      <span>{{ 'statements.footNote' | t }}</span>
      <span class="page-number">{{ 'statements.page' | t }} {{ sheet.number }} / {{ pages.length }}</span>
    </footer>
  </div>`
})
export class StatementComponent implements OnInit {
  private static readonly ROWS_PER_PAGE = 24;

  private route = inject(ActivatedRoute);
  private banking = inject(BankingService);

  account: Account | null = null;
  rows: StatementRow[] = [];
  pages: StatementPage[] = [];
  from = '';
  to = '';

  ngOnInit() {
    const id = Number(this.route.snapshot.paramMap.get('id'));
    const query = this.route.snapshot.queryParamMap;
    this.from = query.get('from') || '';
    this.to = query.get('to') || '';
    this.banking.getAccount(id).subscribe(a => {
      this.account = a;
      this.loadRows(id);
    });
  }

  print() {
    window.print();
  }

  private loadRows(id: number) {
    this.banking.history(id, this.asIso(this.from), this.asIso(this.to, true), 0, 200)
      .subscribe((page: Page<TransactionItem>) => {
        this.rows = this.withRunningBalance(page.content);
        this.pages = this.paginate(this.rows);
      });
  }

  /**
   * The opening balance is what the account holds now minus everything this statement lists,
   * so the balance column starts where the period started instead of where the screen happens
   * to be.
   */
  private withRunningBalance(transactions: TransactionItem[]): StatementRow[] {
    const ordered = [...transactions].sort((a, b) => a.transactionDate.localeCompare(b.transactionDate));
    const net = ordered.reduce((sum, tx) => sum + this.signedAmount(tx), 0);
    let balance = (this.account ? this.account.balance : 0) - net;
    return ordered.map(tx => {
      const signed = this.signedAmount(tx);
      balance += signed;
      return {
        date: tx.transactionDate,
        type: tx.transactionType,
        reference: tx.referenceNumber,
        amount: tx.amount,
        signed,
        status: tx.transactionStatus,
        runningBalance: balance
      };
    });
  }

  private paginate(rows: StatementRow[]): StatementPage[] {
    if (rows.length === 0) {
      return [{ number: 1, rows: [] }];
    }
    const pages: StatementPage[] = [];
    for (let i = 0; i < rows.length; i += StatementComponent.ROWS_PER_PAGE) {
      pages.push({ number: pages.length + 1, rows: rows.slice(i, i + StatementComponent.ROWS_PER_PAGE) });
    }
    return pages;
  }

  private signedAmount(tx: TransactionItem): number {
    return tx.transactionType === 'DEPOSIT' ? tx.amount : -tx.amount;
  }

  private asIso(date: string, endOfDay = false): string | null {
    if (!date) { return null; }
    return `${date}T${endOfDay ? '23:59:59' : '00:00:00'}`;
  }
}
