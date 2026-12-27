import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { BankingService, Account } from '../../core/banking.service';
import { TranslatePipe } from '../../core/translate.pipe';
import { TranslateService } from '../../core/translate.service';
import { LabelPipe } from '../../core/label.pipe';
import { AccountNumberPipe } from '../../core/local-format.pipe';
import { errorKey } from '../../core/api-error';
import { ProblemReferenceComponent } from '../../core/problem-reference.component';
import { NoticeComponent } from '../../core/notice.component';

@Component({
  selector: 'app-statements',
  standalone: true,
  imports: [NoticeComponent, CommonModule, FormsModule, RouterModule, TranslatePipe, LabelPipe, AccountNumberPipe, ProblemReferenceComponent],
  template: `
  <h1>{{ 'statements.title' | t }}</h1>
  <div class="panel">
    <div class="form-row">
      <label>{{ 'statements.pick' | t }}
        <select [(ngModel)]="accountId">
          <option *ngFor="let a of accounts" [ngValue]="a.id">{{ a.accountType | label:'accountType' }} · <span class="num">{{ a.accountNumber | acctNo }}</span></option>
        </select>
      </label>
      <label>{{ 'statements.start' | t }}<input type="date" [(ngModel)]="from"></label>
      <label>{{ 'statements.end' | t }}<input type="date" [(ngModel)]="to"></label>
      <button class="inline-btn" (click)="download()" [disabled]="!accountId">{{ 'statements.downloadCsv' | t }}</button>
      <button class="inline-btn" (click)="downloadPdf()" [disabled]="!accountId || downloading">
        {{ (downloading ? 'statements.preparingPdf' : 'statements.downloadPdf') | t }}
      </button>
    </div>
    <p class="muted">{{ 'accountDetail.history' | t }}: <a *ngIf="accountId" [routerLink]="['/accounts', accountId]">{{ 'accountDetail.statement' | t }} →</a></p>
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
