import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterModule } from '@angular/router';
import { BankingService, Account, AccountStatement, StatementLine, BillerView } from '../../core/banking.service';
import { TranslatePipe } from '../../core/translate.pipe';
import { TranslateService } from '../../core/translate.service';
import { LabelPipe } from '../../core/label.pipe';
import { LocalDatePipe, MoneyPipe, AccountNumberPipe } from '../../core/local-format.pipe';
import { NoticeComponent } from '../../core/notice.component';
import { SectionState, SectionStateComponent } from '../../core/section-state.component';

interface StatementPage {
  number: number;
  rows: StatementLine[];
}

/**
 * A statement laid out for paper, built from the server's own statement figures.
 *
 * The page is paginated here rather than left to the browser, so every page carries its own
 * number and its own header. A customer who wants a file rather than paper takes the bank's own
 * PDF, which the transaction service builds with the Arabic shaped and ordered server-side; this
 * page keeps the print layout it always had.
 *
 * The opening balance, the running balance and the closing balance all come from the server,
 * which reads them from the account's whole ledger. The page never works them out from the rows
 * it happens to hold: a statement that silently starts its balance column from the wrong figure
 * is worse than no statement, because the numbers look right.
 */
@Component({
  selector: 'app-statement',
  standalone: true,
  imports: [NoticeComponent, SectionStateComponent, CommonModule, FormsModule, RouterModule, TranslatePipe, LabelPipe, LocalDatePipe, MoneyPipe, AccountNumberPipe],
  template: `
  <div class="print-bar no-print">
    <a routerLink="/accounts" class="muted">← {{ 'common.back' | t }}</a>
    <span class="spacer"></span>
    <button class="inline-btn" (click)="downloadPdf()" [disabled]="downloading">
      {{ (downloading ? 'statements.preparingPdf' : 'statements.downloadPdf') | t }}
    </button>
    <button class="ghost" (click)="print()">{{ 'statements.printSave' | t }}</button>
  </div>

  <app-section-state class="no-print" [state]="loadState" message="statement.loadFailed"
                     (retry)="reload()"></app-section-state>

  <ng-container *ngIf="loadState === 'ready'">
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
    </div>

    <div class="statement-summary" *ngIf="statement">
      <span>{{ 'statements.openingBalance' | t }}: <strong class="num">{{ statement.openingBalance | money }}</strong></span>
      <span>{{ 'statements.closingBalance' | t }}: <strong class="num">{{ statement.closingBalance | money }}</strong></span>
    </div>

    <p class="statement-notice" *ngIf="statement && statement.truncated">{{ truncatedNotice() }}</p>
    <app-notice class="no-print" kind="error" *ngIf="pdfError">{{ pdfError | t }}</app-notice>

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
          <td>{{ described(row) }}
            <div class="muted" *ngIf="row.source">{{ row.source | label:'txnSource' }} · {{ row.sourceReference }}</div>
          </td>
          <td class="num">{{ row.reference | acctNo }}</td>
          <td class="num" [class.neg]="row.signedAmount < 0">{{ row.amount | money:(row.signedAmount < 0 ? '-' : '+') }}</td>
          <td class="num balance-cell"><span class="cell-label">{{ 'statements.runningBalance' | t }}</span>{{ row.balance | money }}</td>
          <td class="status-cell">{{ row.status | label:'txnStatus' }}</td>
        </tr>
      </tbody>
    </table>

    <p class="muted" *ngIf="statement && statement.rows.length === 0">{{ 'common.none' | t }}</p>

    <footer class="statement-foot">
      <span>{{ 'statements.footNote' | t }}</span>
      <span class="page-number">{{ 'statements.page' | t }} {{ sheet.number }} / {{ pages.length }}</span>
    </footer>
  </div>
  </ng-container>`
})
export class StatementComponent implements OnInit {
  private static readonly ROWS_PER_PAGE = 24;

  private route = inject(ActivatedRoute);
  private banking = inject(BankingService);
  private translate = inject(TranslateService);
  private billers: BillerView[] = [];

  account: Account | null = null;
  statement: AccountStatement | null = null;
  pages: StatementPage[] = [];
  from = '';
  to = '';
  loadState: SectionState = 'loading';
  pdfError = '';
  downloading = false;

  ngOnInit() {
    this.loadBillerNames();
    const id = Number(this.route.snapshot.paramMap.get('id'));
    const query = this.route.snapshot.queryParamMap;
    this.from = query.get('from') || '';
    this.to = query.get('to') || '';
    this.banking.getAccount(id).subscribe(a => this.account = a);
    this.loadRows(id);
  }

  print() {
    window.print();
  }

  /** The bank's own statement file, for the same period and in the language on screen. */
  downloadPdf() {
    const id = Number(this.route.snapshot.paramMap.get('id'));
    this.pdfError = '';
    this.downloading = true;
    this.banking.statementPdf(id, this.asIso(this.from), this.asIso(this.to, true), this.translate.lang)
      .subscribe({
        next: blob => {
          this.downloading = false;
          const url = URL.createObjectURL(blob);
          const link = document.createElement('a');
          link.href = url;
          link.download = `statement-${this.account ? this.account.accountNumber : id}.pdf`;
          link.click();
          URL.revokeObjectURL(url);
        },
        error: () => {
          this.downloading = false;
          this.pdfError = 'error.generic';
        }
      });
  }

  /** The server caps the rows it sends; a statement that hides that would look complete and not be. */
  truncatedNotice(): string {
    const statement = this.statement;
    if (!statement || !statement.truncated) {
      return '';
    }
    return this.translate.t('statements.truncated')
      .replace('{shown}', String(statement.returnedRows))
      .replace('{total}', String(statement.totalRows));
  }

  reload() {
    this.loadRows(Number(this.route.snapshot.paramMap.get('id')));
  }

  /**
   * The rows are the statement: when they cannot be read the sheet says so in its own place and
   * offers to ask again, instead of printing a statement with no rows in it or a banner over one.
   */
  private loadRows(id: number) {
    this.loadState = 'loading';
    this.banking.accountStatement(id, this.asIso(this.from), this.asIso(this.to, true))
      .subscribe({
        next: statement => {
          this.statement = statement;
          this.pages = this.paginate(statement.rows);
          this.loadState = 'ready';
        },
        error: () => {
          this.statement = null;
          this.pages = [];
          this.loadState = 'failed';
        }
      });
  }

  private paginate(rows: StatementLine[]): StatementPage[] {
    if (rows.length === 0) {
      return [{ number: 1, rows: [] }];
    }
    const pages: StatementPage[] = [];
    for (let i = 0; i < rows.length; i += StatementComponent.ROWS_PER_PAGE) {
      pages.push({ number: pages.length + 1, rows: rows.slice(i, i + StatementComponent.ROWS_PER_PAGE) });
    }
    return pages;
  }

  /**
   * A bill payment's row keeps the biller's code, so the statement writes the biller's name in the
   * language it is being read in. The catalogue is the server's, the same one the bill pay screen
   * uses; if it cannot be read the row falls back to the code it stored rather than inventing a name.
   */
  private loadBillerNames() {
    this.banking.listBillers().subscribe({
      next: catalogue => this.billers = catalogue.billers ?? [],
      error: () => this.billers = []
    });
  }

  private billerName(code: string): string {
    const biller = this.billers.find(b => b.code === code);
    if (!biller) {
      return code;
    }
    return this.translate.lang === 'ar' && biller.nameAr ? biller.nameAr : biller.name;
  }

  private asIso(date: string, endOfDay = false): string | null {
    if (!date) { return null; }
    return `${date}T${endOfDay ? '23:59:59' : '00:00:00'}`;
  }
  /**
   * What the row says it was. The bank's own rows carry the code and the values behind the
   * sentence, so it is written here in the language the customer is reading; a row written before
   * that, or a teller's own words, print as they were stored.
   */
  described(row: StatementLine): string {
    const fallback = row.description || this.translate.t(`txnType.${(row.type || '').toLowerCase()}`);
    if (!row.descriptionCode) {
      return fallback;
    }
    const key = `txn.${row.descriptionCode}`;
    const sentence = this.translate.t(key);
    if (sentence === key) {
      return fallback;
    }
    const first = row.descriptionCode === 'bill_payment'
      ? this.billerName(row.descriptionParam ?? '')
      : (row.descriptionParam ?? '');
    return sentence
      .replace('{0}', first)
      .replace('{1}', row.descriptionParam2 ?? '');
  }

}
