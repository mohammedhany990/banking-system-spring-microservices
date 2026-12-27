import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { forkJoin, of } from 'rxjs';
import { AuthService } from '../../core/auth.service';
import { BankingService, Account, BankCard } from '../../core/banking.service';
import { TranslatePipe } from '../../core/translate.pipe';
import { LabelPipe } from '../../core/label.pipe';
import { LocalDatePipe } from '../../core/local-format.pipe';
import { errorKey } from '../../core/api-error';
import { ProblemReferenceComponent } from '../../core/problem-reference.component';

@Component({
  selector: 'app-cards',
  standalone: true,
  imports: [CommonModule, FormsModule, TranslatePipe, LabelPipe, LocalDatePipe, ProblemReferenceComponent],
  template: `
  <h1>{{ 'cards.title' | t }}</h1>

  <div class="panel">
    <h2>{{ 'cards.new' | t }}</h2>
    <div class="form-row">
      <label>{{ 'common.account' | t }}
        <select [(ngModel)]="newAccountId">
          <option *ngFor="let a of activeAccounts" [ngValue]="a.id">{{ a.accountType | label:'accountType' }} · {{ a.accountNumber }}</option>
        </select>
      </label>
      <label>{{ 'cards.network' | t }}
        <select [(ngModel)]="newNetwork">
          <option value="VISA">Visa</option>
          <option value="MASTERCARD">Mastercard</option>
          <option value="MEEZA">Meeza</option>
        </select>
      </label>
      <label>{{ 'cards.type' | t }}
        <select [(ngModel)]="newType">
          <option value="DEBIT">{{ 'cardType.debit' | t }}</option>
          <option value="CREDIT">{{ 'cardType.credit' | t }}</option>
          <option value="PAYROLL">{{ 'cardType.payroll' | t }}</option>
        </select>
      </label>
      <button class="inline-btn" (click)="issue()" [disabled]="!newAccountId">{{ 'common.submit' | t }}</button>
    </div>
    <div class="success" *ngIf="issued">{{ 'cards.issued' | t }}</div>
    <div class="error" *ngIf="error">{{ error | t }}</div>
    <app-problem-reference></app-problem-reference>
  </div>

  <div class="card-grid">
    <div class="bank-card" *ngFor="let c of cards" [class.frozen]="c.status !== 'ACTIVE'">
      <div class="bc-top">
        <span class="bc-brand">Hany Bank</span>
        <span class="bc-network">{{ c.cardNetwork | label:'cardNetwork' }}</span>
        <span class="badge" [class.off]="c.status !== 'ACTIVE'">{{ c.status | label:'cardStatus' }}</span>
      </div>
      <div class="bc-chip" aria-hidden="true"></div>
      <div class="bc-number" dir="ltr">{{ c.cardNumber }}</div>
      <div class="bc-demo">{{ 'cards.demo' | t }}</div>
      <div class="bc-meta">
        <span>{{ c.cardHolderName }}</span>
        <span>{{ c.expiryDate | localDate:'monthYear' }}</span>
      </div>
      <div class="bc-meta muted">
        {{ 'cards.limit' | t }}: {{ c.spendingLimit ? (c.spendingLimit | number:'1.0-0') : ('cards.noLimit' | t) }}
      </div>
      <div class="bc-actions">
        <button class="link" *ngIf="c.status === 'ACTIVE'" (click)="freeze(c.id)">{{ 'cards.freeze' | t }}</button>
        <button class="link" *ngIf="c.status === 'FROZEN'" (click)="unfreeze(c.id)">{{ 'cards.unfreeze' | t }}</button>
        <button class="link" (click)="editLimit(c)">{{ 'cards.setLimit' | t }}</button>
        <button class="link danger" *ngIf="c.status !== 'BLOCKED'" (click)="block(c.id)">{{ 'cards.block' | t }}</button>
      </div>
      <div class="form-row" *ngIf="limitEditId === c.id">
        <label>{{ 'cards.limit' | t }}<input type="number" min="0" [(ngModel)]="limitValue"></label>
        <button class="inline-btn" (click)="saveLimit(c.id)">{{ 'common.save' | t }}</button>
        <button class="link" (click)="limitEditId = null">{{ 'common.cancel' | t }}</button>
      </div>
    </div>
  </div>
  <p class="muted" *ngIf="cards.length === 0">{{ 'common.none' | t }}</p>`
})
export class CardsComponent implements OnInit {
  private auth = inject(AuthService);
  private banking = inject(BankingService);

  accounts: Account[] = [];
  cards: BankCard[] = [];
  newAccountId: number | null = null;
  newNetwork = 'VISA';
  newType = 'DEBIT';
  issued = false;
  error = '';
  limitEditId: number | null = null;
  limitValue: number | null = null;

  get activeAccounts(): Account[] {
    return this.accounts.filter(a => a.active);
  }

  ngOnInit() {
    const cid = this.auth.customerId;
    if (!cid) { return; }
    this.banking.getMyAccounts(cid).subscribe(accounts => {
      this.accounts = accounts;
      const firstActive = accounts.find(x => x.active);
      if (firstActive && !this.newAccountId) { this.newAccountId = firstActive.id; }
      if (accounts.length === 0) { return; }
      forkJoin(accounts.map(a => this.banking.getCardsByAccount(a.id)))
        .subscribe(lists => this.cards = lists.flat());
    });
  }

  reload() {
    this.ngOnInit();
  }

  issue() {
    this.error = '';
    this.issued = false;
    this.banking.createCard(this.newAccountId!, this.newNetwork, this.newType).subscribe({
      next: () => { this.issued = true; this.reload(); },
      error: e => this.error = errorKey(e)
    });
  }

  freeze(id: number) {
    this.banking.freezeCard(id).subscribe(() => this.reload());
  }

  unfreeze(id: number) {
    this.banking.unfreezeCard(id).subscribe(() => this.reload());
  }

  block(id: number) {
    this.banking.blockCard(id).subscribe(() => this.reload());
  }

  editLimit(c: BankCard) {
    this.limitEditId = c.id;
    this.limitValue = c.spendingLimit;
  }

  saveLimit(id: number) {
    if (this.limitValue == null) { return; }
    this.banking.setCardLimit(id, Number(this.limitValue)).subscribe(() => {
      this.limitEditId = null;
      this.reload();
    });
  }
}
