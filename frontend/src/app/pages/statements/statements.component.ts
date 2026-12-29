import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { BankingService, Account } from '../../core/banking.service';
import { TranslatePipe } from '../../core/translate.pipe';
import { TranslateService } from '../../core/translate.service';
import { LabelPipe } from '../../core/label.pipe';
import { AccountNumberPipe, LocalDatePipe, MoneyPipe } from '../../core/local-format.pipe';
import { DateFieldComponent } from '../../core/date-field.component';
import { errorKey } from '../../core/api-error';
import { ProblemReferenceComponent } from '../../core/problem-reference.component';
import { NoticeComponent } from '../../core/notice.component';

@Component({
  selector: 'app-statements',
  standalone: true,
  imports: [NoticeComponent, CommonModule, FormsModule, RouterModule, TranslatePipe, LabelPipe, AccountNumberPipe, LocalDatePipe, MoneyPipe, DateFieldComponent, ProblemReferenceComponent],
  template: `
  <h1>{{ 'statements.title' | t }}</h1>
  <div class="panel">
    <div class="form-row">
      <label>{{ 'statements.pick' | t }}
        <select [(ngModel)]="accountId">
          <option *ngFor="let a of accounts" [ngValue]="a.id">{{ a.accountType | label:'accountType' }} · <span class="num">{{ a.accountNumber | acctNo }}</span></option>
        </select>
      </label>
      <label>{{ 'statements.start' | t }}<app-date-field [value]="from" (valueChange)="from = $event"
        [placeholder]="'common.dateFormat' | t"></app-date-field></label>
      <label>{{ 'statements.end' | t }}<app-date-field [value]="to" (valueChange)="to = $event"
        [placeholder]="'common.dateFormat' | t"></app-date-field></label>
    </div>
    <div class="row-actions">
      <button class="inline-btn" (click)="downloadPdf()" [disabled]="!accountId || downloading">
        {{ (downloading ? 'statements.preparingPdf' : 'statements.downloadPdf') | t }}
      </button>
      <button class="ghost" (click)="download()" [disabled]="!accountId">{{ 'statements.downloadCsv' | t }}</button>
      <span class="spacer"></span>
      <a class="link" *ngIf="accountId" [routerLink]="['/accounts', accountId, 'statement']">{{ 'statements.openSheet' | t }} →</a>
    </div>
    <div class="preview" *ngIf="selected">
      <div>
        <div class="stat-label">{{ 'accounts.balance' | t }}</div>
        <div class="stat-value small">{{ selected.balance | money }}</div>
      </div>
      <div class="small-text muted">
        <div>{{ selected.accountType | label:'accountType' }} · <span class="num">{{ selected.accountNumber | acctNo }}</span></div>
        <div *ngIf="selected.iban">IBAN: <span class="num">{{ selected.iban | acctNo:true }}</span></div>
        <div *ngIf="from || to">{{ 'statements.period' | t }}: {{ (from || '…') | localDate }} — {{ (to || '…') | localDate }}</div>
      </div>
    </div>
    <app-notice kind="error" *ngIf="error">{{ error | t }}</app-notice>
    <app-notice kind="error" *ngIf="pdfError">{{ pdfError | t }}</app-notice>
    <app-problem-reference></app-problem-reference>
  </div>`
})
export class StatementsComponent implements OnInit {
  private auth = inject(AuthService);
  private banking = inject(BankingService);
  private translate = inject(TranslateService);

  accounts: Account[] = [];
  accountId: number | null = null;

  /** The account the page is about, so the sheet it is about to download is not a guess. */
  get selected(): Account | null {
    return this.accounts.find(a => a.id === this.accountId) ?? null;
  }
  from = '';
  to = '';
  error = '';
  pdfError = '';
  downloading = false;

  ngOnInit() {
    const cid = this.auth.customerId;
    if (cid) {
      this.banking.getMyAccounts(cid).subscribe(a => { this.accounts = a; const first = a.find(x => x.active); if (first && !this.accountId) { this.accountId = first.id; } });
    }
  }

  download() {
    this.error = '';
    const from = this.from ? `${this.from}T00:00:00` : null;
    const to = this.to ? `${this.to}T23:59:59` : null;
    this.banking.statementCsv(this.accountId!, from, to).subscribe({
      next: csv => {
        const blob = new Blob([csv], { type: 'text/csv' });
        const url = URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        const account = this.accounts.find(x => x.id === this.accountId);
        a.download = `statement-${account ? account.accountNumber : 'account'}.csv`;
        a.click();
        URL.revokeObjectURL(url);
      },
      error: e => this.error = errorKey(e)
    });
  }

  /** The bank's own statement file, beside the CSV and for the same period and language. */
  downloadPdf() {
    this.pdfError = '';
    this.downloading = true;
    const from = this.from ? `${this.from}T00:00:00` : null;
    const to = this.to ? `${this.to}T23:59:59` : null;
    this.banking.statementPdf(this.accountId!, from, to, this.translate.lang).subscribe({
      next: blob => {
        this.downloading = false;
        const url = URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        const account = this.accounts.find(x => x.id === this.accountId);
        a.download = `statement-${account ? account.accountNumber : this.accountId}.pdf`;
        a.click();
        URL.revokeObjectURL(url);
      },
      error: () => {
        this.downloading = false;
        this.pdfError = 'error.generic';
      }
    });
  }
}
