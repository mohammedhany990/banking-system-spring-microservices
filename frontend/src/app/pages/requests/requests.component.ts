import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { AuthService } from '../../core/auth.service';
import {
  BankingService, Account, ChequeBookRequestItem, SupportTicketItem, TicketDetail, DetailsChangeItem
} from '../../core/banking.service';
import { TranslatePipe } from '../../core/translate.pipe';
import { LabelPipe } from '../../core/label.pipe';
import { LocalDatePipe } from '../../core/local-format.pipe';
import { errorKey } from '../../core/api-error';
import { ProblemReferenceComponent } from '../../core/problem-reference.component';
import { NoticeComponent } from '../../core/notice.component';

@Component({
  selector: 'app-requests',
  standalone: true,
  imports: [NoticeComponent, CommonModule, FormsModule, TranslatePipe, LabelPipe, LocalDatePipe, ProblemReferenceComponent],
  template: `
  <h1>{{ 'requests.title' | t }}</h1>
  <p class="muted">{{ 'requests.subtitle' | t }}</p>

  <div class="panel">
    <h2>{{ 'requests.cheque.title' | t }}</h2>
    <div class="form-row">
      <label>{{ 'common.account' | t }}
        <select [(ngModel)]="chequeAccountId" [disabled]="!chequeAccounts.length">
          <option *ngFor="let a of chequeAccounts" [ngValue]="a.id">{{ a.accountType | label:'accountType' }} · {{ a.accountNumber }}</option>
        </select>
      </label>
      <label>{{ 'requests.cheque.leaves' | t }}
        <select [(ngModel)]="chequeLeaves">
          <option [ngValue]="25">25</option>
          <option [ngValue]="50">50</option>
          <option [ngValue]="100">100</option>
        </select>
      </label>
      <button class="inline-btn" (click)="requestChequeBook()" [disabled]="!chequeAccountId">{{ 'requests.cheque.submit' | t }}</button>
    </div>
    <p class="muted small-text" *ngIf="accountsLoaded && !chequeAccounts.length">{{ 'requests.cheque.noCurrentAccount' | t }}</p>
    <app-notice kind="success" *ngIf="chequeMessage">{{ chequeMessage | t }}</app-notice>
    <app-notice kind="error" *ngIf="chequeError">{{ chequeError | t }}</app-notice>

    <table class="table" *ngIf="chequeRequests.length">
      <thead>
        <tr>
          <th>{{ 'requests.cheque.reference' | t }}</th>
          <th>{{ 'common.account' | t }}</th>
          <th>{{ 'requests.cheque.leaves' | t }}</th>
          <th>{{ 'common.status' | t }}</th>
          <th>{{ 'requests.cheque.submitted' | t }}</th>
          <th>{{ 'common.actions' | t }}</th>
        </tr>
      </thead>
      <tbody>
        <tr *ngFor="let r of chequeRequests">
          <td class="num" dir="ltr">{{ r.reference }}</td>
          <td class="num">{{ r.accountNumber }}</td>
          <td>{{ r.leaves }}</td>
          <td><span class="badge" [class.off]="r.status === 'REJECTED' || r.status === 'CANCELLED'" [class.muted]="r.status === 'PENDING'">{{ r.status | label:'chequeBookStatus' }}</span></td>
          <td class="num">{{ r.submittedAt | localDate:'datetime' }}</td>
          <td>
            <button class="link" *ngIf="r.status === 'SUBMITTED' || r.status === 'APPROVED'" (click)="cancelChequeBook(r.id)">{{ 'common.cancel' | t }}</button>
            <span class="small-text muted" *ngIf="r.decisionReason">{{ r.decisionReason | label:'requestReason' }}</span>
          </td>
        </tr>
      </tbody>
    </table>
    <p class="muted small-text" *ngIf="!chequeRequests.length">{{ 'requests.cheque.empty' | t }}</p>
  </div>

  <div class="panel">
    <h2>{{ 'requests.ticket.title' | t }}</h2>
    <div class="form-row">
      <label>{{ 'requests.ticket.category' | t }}
        <select [(ngModel)]="ticketCategory">
          <option value="ACCOUNT">{{ 'ticketCategory.account' | t }}</option>
          <option value="CARD">{{ 'ticketCategory.card' | t }}</option>
          <option value="TRANSFER">{{ 'ticketCategory.transfer' | t }}</option>
          <option value="LOAN">{{ 'ticketCategory.loan' | t }}</option>
          <option value="OTHER">{{ 'ticketCategory.other' | t }}</option>
        </select>
      </label>
      <label>{{ 'requests.ticket.subject' | t }}
        <input type="text" maxlength="200" [(ngModel)]="ticketSubject">
      </label>
    </div>
    <div class="form-row">
      <label class="wide">{{ 'requests.ticket.description' | t }}
        <textarea rows="5" maxlength="2000" [(ngModel)]="ticketDescription"></textarea>
        <span class="small-text muted">{{ ticketDescription.length }}/2000</span>
      </label>
    </div>
    <div class="row-actions">
      <button class="inline-btn" (click)="openTicket()" [disabled]="!ticketSubject || !ticketDescription">{{ 'requests.ticket.open' | t }}</button>
    </div>
    <app-notice kind="success" *ngIf="ticketMessage">{{ ticketMessage | t }}</app-notice>
    <app-notice kind="error" *ngIf="ticketError">{{ ticketError | t }}</app-notice>

    <table class="table" *ngIf="tickets.length">
      <thead>
        <tr>
          <th>{{ 'requests.ticket.reference' | t }}</th>
          <th>{{ 'requests.ticket.subject' | t }}</th>
          <th>{{ 'requests.ticket.category' | t }}</th>
          <th>{{ 'common.status' | t }}</th>
          <th>{{ 'common.actions' | t }}</th>
        </tr>
      </thead>
      <tbody>
        <tr *ngFor="let ticket of tickets">
          <td class="num" dir="ltr">{{ ticket.reference }}</td>
          <td>{{ ticket.subject }}</td>
          <td>{{ ticket.category | label:'ticketCategory' }}</td>
          <td><span class="badge" [class.off]="ticket.status === 'CLOSED'">{{ ticket.status | label:'ticketStatus' }}</span></td>
          <td><button class="link" (click)="openTicketDetail(ticket)">{{ 'requests.ticket.view' | t }}</button></td>
        </tr>
      </tbody>
    </table>
    <p class="muted small-text" *ngIf="!tickets.length">{{ 'requests.ticket.empty' | t }}</p>

    <div class="ticket-thread" *ngIf="selectedTicket">
      <div class="row-between">
        <h3>{{ selectedTicket.ticket.subject }}</h3>
        <span class="badge" [class.off]="selectedTicket.ticket.status === 'CLOSED'">{{ selectedTicket.ticket.status | label:'ticketStatus' }}</span>
      </div>
      <p class="small-text muted num" dir="ltr">{{ selectedTicket.ticket.reference }}</p>
      <p>{{ selectedTicket.ticket.description }}</p>
      <div class="reply" *ngFor="let reply of selectedTicket.replies">
        <span class="reply-author">{{ reply.author | label:'replyAuthor' }}</span>
        <span class="small-text muted num">{{ reply.createdAt | localDate:'datetime' }}</span>
        <p>{{ reply.body }}</p>
      </div>
      <p class="muted small-text" *ngIf="!selectedTicket.replies.length">{{ 'requests.ticket.noReplies' | t }}</p>
      <div class="form-row" *ngIf="selectedTicket.ticket.status !== 'CLOSED'">
        <label class="wide">{{ 'requests.ticket.reply' | t }}
          <textarea rows="4" maxlength="2000" [(ngModel)]="replyBody"></textarea>
          <span class="small-text muted">{{ replyBody.length }}/2000</span>
        </label>
        <button class="inline-btn" (click)="sendReply()" [disabled]="!replyBody">{{ 'requests.ticket.send' | t }}</button>
      </div>
      <p class="muted small-text" *ngIf="selectedTicket.ticket.status === 'CLOSED'">{{ 'requests.ticket.closedNote' | t }}</p>
    </div>
  </div>

  <div class="panel">
    <h2>{{ 'requests.details.title' | t }}</h2>
    <p class="muted small-text">{{ 'requests.details.note' | t }}</p>
    <div class="form-row">
      <label>{{ 'requests.details.email' | t }}
        <input type="email" maxlength="255" [(ngModel)]="detailsEmail">
      </label>
      <label>{{ 'requests.details.phone' | t }}
        <input type="text" maxlength="40" [(ngModel)]="detailsPhone">
      </label>
      <label>{{ 'requests.details.address' | t }}
        <input type="text" maxlength="255" [(ngModel)]="detailsAddress" dir="auto">
      </label>
      <button class="inline-btn" (click)="requestDetailsChange()">{{ 'requests.details.submit' | t }}</button>
    </div>
    <app-notice kind="success" *ngIf="detailsMessage">{{ detailsMessage | t }}</app-notice>
    <app-notice kind="error" *ngIf="detailsError">{{ detailsError | t }}</app-notice>

    <table class="table" *ngIf="detailsChanges.length">
      <thead>
        <tr>
          <th>{{ 'requests.cheque.reference' | t }}</th>
          <th>{{ 'requests.details.current' | t }}</th>
          <th>{{ 'requests.details.requested' | t }}</th>
          <th>{{ 'common.status' | t }}</th>
          <th>{{ 'common.actions' | t }}</th>
        </tr>
      </thead>
      <tbody>
        <tr *ngFor="let change of detailsChanges">
          <td class="num" dir="ltr">{{ change.reference }}</td>
          <td>
            <div *ngFor="let field of fields(change, 'current')" class="pair-line">
              <span class="small-text muted">{{ field.label | t }}</span>
              <span>{{ field.value || ('requests.details.notSet' | t) }}</span>
            </div>
          </td>
          <td>
            <div *ngFor="let field of fields(change, 'requested')" class="pair-line">
              <span class="small-text muted">{{ field.label | t }}</span>
              <span [class.changed]="field.changed">{{ field.value || ('requests.details.notSet' | t) }}</span>
            </div>
          </td>
          <td><span class="badge" [class.off]="change.status === 'REJECTED' || change.status === 'WITHDRAWN'">{{ change.status | label:'changeStatus' }}</span></td>
          <td>
            <button class="link" *ngIf="change.status === 'PENDING'" (click)="withdraw(change.id)">{{ 'requests.details.withdraw' | t }}</button>
            <span class="small-text muted" *ngIf="change.decisionReason">{{ change.decisionReason | label:'requestReason' }}</span>
          </td>
        </tr>
      </tbody>
    </table>
    <p class="muted small-text" *ngIf="!detailsChanges.length">{{ 'requests.details.empty' | t }}</p>
  </div>

  <app-problem-reference></app-problem-reference>`,
  styles: [`
    .form-row label.wide { flex: 2 1 280px; }
    .ticket-thread { margin-top: 18px; border-top: 1px solid var(--border); padding-top: 14px; }
    .ticket-thread h3 { margin: 0; font-size: 1rem; }
    .reply { border-inline-start: 3px solid var(--brand); padding: 8px 12px; margin: 10px 0; background: var(--surface-2); border-radius: 0 10px 10px 0; }
    .reply p { margin: 6px 0 0; }
    .reply-author { font-weight: 650; font-size: .85rem; margin-inline-end: 8px; }
    .pair-line { display: flex; gap: 8px; align-items: baseline; }
    .pair-line span:last-child { word-break: break-word; }
    .changed { font-weight: 700; color: var(--brand-strong); }
  `]
})
export class RequestsComponent implements OnInit {
  private auth = inject(AuthService);
  private banking = inject(BankingService);

  accounts: Account[] = [];
  accountsLoaded = false;
  chequeRequests: ChequeBookRequestItem[] = [];
  chequeAccountId: number | null = null;
  chequeLeaves = 25;
  chequeMessage = '';
  chequeError = '';

  tickets: SupportTicketItem[] = [];
  selectedTicket: TicketDetail | null = null;
  ticketCategory = 'ACCOUNT';
  ticketSubject = '';
  ticketDescription = '';
  replyBody = '';
  ticketMessage = '';
  ticketError = '';

  detailsChanges: DetailsChangeItem[] = [];
  detailsEmail = '';
  detailsPhone = '';
  detailsAddress = '';
  detailsMessage = '';
  detailsError = '';

  get activeAccounts(): Account[] {
    return this.accounts.filter(a => a.active);
  }

  /**
   * A cheque book is issued on a current account only, so the list offers the accounts that can
   * carry one instead of letting the customer pick an account the bank will refuse.
   */
  get chequeAccounts(): Account[] {
    return this.accounts.filter(a => a.active && a.accountType === 'CURRENT');
  }

  ngOnInit() {
    const customerId = this.auth.customerId;
    if (!customerId) { return; }
    this.banking.getMyAccounts(customerId).subscribe(accounts => {
      this.accounts = accounts;
      this.accountsLoaded = true;
      const first = this.chequeAccounts[0];
      if (first && !this.chequeAccountId) { this.chequeAccountId = first.id; }
    });
    this.loadChequeRequests();
    this.loadTickets();
    this.loadDetailsChanges();
  }

  loadChequeRequests() {
    this.banking.listChequeBookRequests().subscribe({
      next: list => this.chequeRequests = list,
      error: e => this.chequeError = errorKey(e)
    });
  }

  requestChequeBook() {
    this.chequeMessage = '';
    this.chequeError = '';
    this.banking.requestChequeBook(this.chequeAccountId!, Number(this.chequeLeaves)).subscribe({
      next: () => { this.chequeMessage = 'requests.cheque.requested'; this.loadChequeRequests(); },
      error: e => this.chequeError = errorKey(e)
    });
  }

  cancelChequeBook(id: number) {
    this.banking.cancelChequeBookRequest(id).subscribe({
      next: () => this.loadChequeRequests(),
      error: e => this.chequeError = errorKey(e)
    });
  }

  loadTickets() {
    this.banking.listTickets().subscribe({
      next: list => this.tickets = list,
      error: e => this.ticketError = errorKey(e)
    });
  }

  openTicket() {
    this.ticketMessage = '';
    this.ticketError = '';
    this.banking.openTicket(this.ticketSubject, this.ticketDescription, this.ticketCategory).subscribe({
      next: ticket => {
        this.ticketMessage = 'requests.ticket.opened';
        this.ticketSubject = '';
        this.ticketDescription = '';
        this.loadTickets();
        this.openTicketDetail(ticket);
      },
      error: e => this.ticketError = errorKey(e)
    });
  }

  openTicketDetail(ticket: SupportTicketItem) {
    this.banking.ticketDetail(ticket.id).subscribe({
      next: detail => { this.selectedTicket = detail; this.replyBody = ''; },
      error: e => this.ticketError = errorKey(e)
    });
  }

  sendReply() {
    if (!this.selectedTicket) { return; }
    this.banking.replyToTicket(this.selectedTicket.ticket.id, this.replyBody).subscribe({
      next: detail => { this.selectedTicket = detail; this.replyBody = ''; this.loadTickets(); },
      error: e => this.ticketError = errorKey(e)
    });
  }

  loadDetailsChanges() {
    this.banking.listDetailsChanges().subscribe({
      next: list => this.detailsChanges = list,
      error: e => this.detailsError = errorKey(e)
    });
  }

  requestDetailsChange() {
    this.detailsMessage = '';
    this.detailsError = '';
    this.banking.requestDetailsChange(this.detailsEmail, this.detailsPhone, this.detailsAddress).subscribe({
      next: () => {
        this.detailsMessage = 'requests.details.submitted';
        this.detailsEmail = '';
        this.detailsPhone = '';
        this.detailsAddress = '';
        this.loadDetailsChanges();
      },
      error: e => this.detailsError = errorKey(e)
    });
  }

  withdraw(id: number) {
    this.banking.withdrawDetailsChange(id).subscribe({
      next: () => this.loadDetailsChanges(),
      error: e => this.detailsError = errorKey(e)
    });
  }

  fields(change: DetailsChangeItem, side: 'current' | 'requested'):
      { label: string; value: string; changed: boolean }[] {
    const pairs = [
      { label: 'requests.details.email', current: change.currentEmail, requested: change.requestedEmail },
      { label: 'requests.details.phone', current: change.currentPhone, requested: change.requestedPhone },
      { label: 'requests.details.address', current: change.currentAddress, requested: change.requestedAddress },
    ];
    const rows: { label: string; value: string; changed: boolean }[] = [];
    for (const pair of pairs) {
      const wanted = pair.requested;
      if (!wanted) { continue; }
      const shown = side === 'current' ? (pair.current || '') : wanted;
      rows.push({ label: pair.label, value: shown, changed: side === 'requested' && pair.current !== wanted });
    }
    return rows;
  }
}
