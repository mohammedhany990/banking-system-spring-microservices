import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { forkJoin, Observable } from 'rxjs';
import { AuthService } from '../../core/auth.service';
import { BankingService, Account, BankCard, CardAuthorisation } from '../../core/banking.service';
import { TranslatePipe } from '../../core/translate.pipe';
import { LabelPipe } from '../../core/label.pipe';
import { LocalDatePipe, MoneyPipe } from '../../core/local-format.pipe';
import { errorKey } from '../../core/api-error';
import { ProblemReferenceComponent } from '../../core/problem-reference.component';
import { NoticeComponent } from '../../core/notice.component';

type PendingAction = 'block' | 'cancel' | 'replace';

@Component({
  selector: 'app-cards',
  standalone: true,
  imports: [NoticeComponent, CommonModule, FormsModule, TranslatePipe, LabelPipe, LocalDatePipe, MoneyPipe, ProblemReferenceComponent],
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
    <app-notice kind="success" *ngIf="issued">{{ 'cards.issued' | t }}</app-notice>
    <app-notice kind="error" *ngIf="error">{{ error | t }}</app-notice>
    <app-problem-reference></app-problem-reference>
  </div>

  <div class="card-grid">
    <div class="bank-card" *ngFor="let c of cards" [attr.data-card-id]="c.id" [class.frozen]="c.status !== 'ACTIVE'">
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
    </div>
  </div>
  <p class="muted" *ngIf="cards.length === 0">{{ 'common.none' | t }}</p>

  <div class="panel card-panel" *ngFor="let c of cards">
    <div class="row-between">
      <h2>{{ 'cards.controls' | t }} · <span dir="ltr">{{ c.cardNumber.slice(-4) }}</span></h2>
      <span class="badge" [class.off]="c.status !== 'ACTIVE'">{{ c.status | label:'cardStatus' }}</span>
    </div>

    <div class="control-grid">
      <div class="control">
        <span class="control-label">{{ 'cards.international' | t }}</span>
        <span class="control-value">{{ (c.internationalEnabled ? 'cards.internationalOn' : 'cards.internationalOff') | t }}</span>
        <span class="small-text muted">{{ 'cards.internationalHint' | t }}</span>
        <button class="link" (click)="toggleInternational(c)" [disabled]="c.status === 'CANCELLED'">
          {{ (c.internationalEnabled ? 'cards.turnOff' : 'cards.turnOn') | t }}
        </button>
      </div>
      <div class="control">
        <span class="control-label">{{ 'cards.limits' | t }}</span>
        <span class="control-value">
          {{ 'cards.perTransaction' | t }}: {{ c.perTransactionLimit ? (c.perTransactionLimit | money) : ('cards.noLimit' | t) }}
        </span>
        <span class="control-value">
          {{ 'cards.perPeriod' | t }}: {{ c.periodLimit ? (c.periodLimit | money) : ('cards.noLimit' | t) }}
          <span class="small-text muted">({{ ('cards.period.' + (c.periodType || 'MONTHLY').toLowerCase()) | t }})</span>
        </span>
        <button class="link" (click)="startLimits(c)" [disabled]="c.status === 'CANCELLED'">{{ 'cards.editLimits' | t }}</button>
      </div>
      <div class="control">
        <span class="control-label">{{ 'cards.pin' | t }}</span>
        <span class="control-value">{{ (c.pinSet ? 'cards.pinSet' : 'cards.pinNotSet') | t }}</span>
        <button class="link" (click)="startPin(c)" [disabled]="c.status === 'CANCELLED'">{{ 'cards.changePin' | t }}</button>
      </div>
    </div>

    <div class="form-row" *ngIf="limitsCardId === c.id">
      <label>{{ 'cards.perTransaction' | t }}
        <input type="number" min="1" step="0.01" [(ngModel)]="limitsPerTransaction">
      </label>
      <label>{{ 'cards.perPeriod' | t }}
        <input type="number" min="1" step="0.01" [(ngModel)]="limitsPerPeriod">
      </label>
      <label>{{ 'cards.period' | t }}
        <select [(ngModel)]="limitsPeriod">
          <option value="DAILY">{{ 'cards.period.daily' | t }}</option>
          <option value="WEEKLY">{{ 'cards.period.weekly' | t }}</option>
          <option value="MONTHLY">{{ 'cards.period.monthly' | t }}</option>
        </select>
      </label>
      <button class="inline-btn" (click)="saveLimits(c)">{{ 'cards.saveLimits' | t }}</button>
      <button class="link" (click)="limitsCardId = null">{{ 'common.cancel' | t }}</button>
    </div>

    <div class="form-row" *ngIf="pinCardId === c.id">
      <label *ngIf="c.pinSet">{{ 'cards.currentPin' | t }}
        <input type="password" inputmode="numeric" maxlength="6" [(ngModel)]="currentPin" autocomplete="off">
      </label>
      <label>{{ 'cards.newPin' | t }}
        <input type="password" inputmode="numeric" maxlength="6" [(ngModel)]="newPin" autocomplete="off">
      </label>
      <label>{{ 'cards.confirmPin' | t }}
        <input type="password" inputmode="numeric" maxlength="6" [(ngModel)]="confirmPin" autocomplete="off">
      </label>
      <button class="inline-btn" (click)="savePin(c)">{{ 'cards.savePin' | t }}</button>
      <button class="link" (click)="pinCardId = null">{{ 'common.cancel' | t }}</button>
    </div>
    <app-notice kind="success" *ngIf="pinChangedCardId === c.id">{{ 'cards.pinChanged' | t }}</app-notice>
    <app-notice kind="error" *ngIf="actionError && actionCardId === c.id">{{ actionError | t }}</app-notice>

    <div class="row-actions card-actions">
      <button class="link" *ngIf="c.status === 'ACTIVE'" (click)="freeze(c.id)">{{ 'cards.freeze' | t }}</button>
      <button class="link" *ngIf="c.status === 'FROZEN'" (click)="unfreeze(c.id)">{{ 'cards.unfreeze' | t }}</button>
      <button class="link" *ngIf="c.status !== 'CANCELLED'" (click)="ask(c, 'replace')">{{ 'cards.replace' | t }}</button>
      <button class="link danger" *ngIf="c.status !== 'CANCELLED' && c.status !== 'BLOCKED'" (click)="ask(c, 'block')">{{ 'cards.reportLost' | t }}</button>
      <button class="link danger" *ngIf="c.status !== 'CANCELLED'" (click)="ask(c, 'cancel')">{{ 'cards.cancel' | t }}</button>
    </div>
    <div class="confirm-row" *ngIf="pendingCardId === c.id">
      <span class="small-text">{{ confirmText(pendingAction) | t }}</span>
      <button class="inline-btn danger" (click)="confirm(c)">{{ 'common.confirm' | t }}</button>
      <button class="link" (click)="pendingCardId = null">{{ 'common.cancel' | t }}</button>
    </div>

    <h3>{{ 'cards.activity' | t }}</h3>
    <table class="table" *ngIf="activity[c.id]?.length">
      <thead>
        <tr>
          <th>{{ 'cards.date' | t }}</th>
          <th>{{ 'cards.merchant' | t }}</th>
          <th>{{ 'cards.amount' | t }}</th>
          <th>{{ 'cards.status' | t }}</th>
        </tr>
      </thead>
      <tbody>
        <tr *ngFor="let a of activity[c.id]">
          <td class="num">{{ a.occurredAt | localDate:'datetime' }}</td>
          <td>{{ a.merchant }}</td>
          <td class="amount-cell">
            <span *ngIf="a.currency !== 'EGP'" class="small-text muted">{{ a.amount | number:'1.2-2' }} {{ a.currency }} · </span>
            {{ a.amountInEgp | money }}
          </td>
          <td>
            <span class="badge" [class.off]="a.outcome === 'DECLINED'" [class.muted]="a.outcome === 'PENDING'">
              {{ (a.outcome === 'APPROVED' ? 'cards.approved'
                  : a.outcome === 'PENDING' ? 'cards.pending' : 'cards.declined') | t }}
            </span>
          </td>
        </tr>
      </tbody>
    </table>
    <p class="muted small-text" *ngIf="!activity[c.id]?.length">{{ 'cards.noActivity' | t }}</p>

    <div class="demo-panel">
      <div class="demo-head">
        <span class="demo-tag">{{ 'cards.demoTag' | t }}</span>
        <h3>{{ 'cards.demoTitle' | t }}</h3>
      </div>
      <p class="small-text muted">{{ 'cards.demoNote' | t }}</p>
      <div class="form-row">
        <label>{{ 'common.amount' | t }}
          <input type="number" min="0.01" step="0.01" [(ngModel)]="demoAmount">
        </label>
        <label>{{ 'cards.demoCurrency' | t }}
          <select [(ngModel)]="demoCurrency">
            <option *ngFor="let code of demoCurrencies" [value]="code">{{ code }}</option>
          </select>
        </label>
        <label>{{ 'cards.merchant' | t }}
          <input type="text" maxlength="60" [(ngModel)]="demoMerchant">
        </label>
        <button class="inline-btn" (click)="tryPayment(c)">{{ 'cards.demoTry' | t }}</button>
      </div>
      <app-notice kind="success" *ngIf="demoResult && demoResult.cardId === c.id && demoResult.kind === 'approved'">
        {{ 'cards.demoApproved' | t }} {{ demoResult.amountInEgp | money }}
      </app-notice>
      <app-notice kind="error" *ngIf="demoResult && demoResult.cardId === c.id && demoResult.kind === 'declined'">
        {{ demoResult.key | t }}
      </app-notice>
    </div>
  </div>`,
  styles: [`
    .card-panel { margin-top: 18px; }
    .card-panel h3 { margin: 22px 0 0; font-size: 1rem; }
    .control-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(230px, 1fr)); gap: 14px; margin: 14px 0 4px; }
    .control { display: flex; flex-direction: column; gap: 6px; align-items: flex-start;
      border: 1px solid var(--border); border-radius: 12px; padding: 14px; background: var(--surface-2); }
    .control-label { font-size: .78rem; font-weight: 650; letter-spacing: .02em; color: var(--muted); }
    .control-value { font-weight: 650; }
    .card-actions { margin-top: 16px; }
    .confirm-row { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; margin-top: 12px;
      border: 1px solid var(--border); border-radius: 10px; padding: 10px 14px; }
    .confirm-row .inline-btn { flex: 0 0 auto; width: auto; }
    .inline-btn.danger { background: var(--danger); border-color: var(--danger); color: #fff; }
    .demo-panel { margin-top: 22px; padding: 16px; border: 1px dashed var(--muted); border-radius: 12px;
      background: var(--surface-2); }
    .demo-head { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
    .demo-head h3 { margin: 0; font-size: .98rem; }
    .demo-tag { font-size: .68rem; font-weight: 700; letter-spacing: .08em; text-transform: uppercase;
      padding: 3px 8px; border-radius: 999px; border: 1px solid var(--muted); color: var(--muted); }
  `]
})
export class CardsComponent implements OnInit {
  private auth = inject(AuthService);
  private banking = inject(BankingService);

  accounts: Account[] = [];
  cards: BankCard[] = [];
  activity: Record<number, CardAuthorisation[]> = {};
  newAccountId: number | null = null;
  newNetwork = 'VISA';
  newType = 'DEBIT';
  issued = false;
  error = '';
  actionError = '';
  actionCardId: number | null = null;
  limitsCardId: number | null = null;
  limitsPerTransaction: number | null = null;
  limitsPerPeriod: number | null = null;
  limitsPeriod = 'MONTHLY';
  pinCardId: number | null = null;
  pinChangedCardId: number | null = null;
  currentPin = '';
  newPin = '';
  confirmPin = '';
  pendingCardId: number | null = null;
  pendingAction: PendingAction = 'cancel';
  demoCurrencies = ['EGP', 'USD', 'EUR', 'GBP', 'SAR', 'AED'];
  demoAmount = 100;
  demoCurrency = 'EGP';
  demoMerchant = 'Demo store';
  demoResult: { cardId: number; kind: 'approved' | 'declined'; key?: string; amountInEgp?: number } | null = null;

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
        .subscribe(lists => {
          this.cards = lists.flat();
          this.loadActivity();
        });
    });
  }

  reload() {
    this.ngOnInit();
  }

  private loadActivity() {
    for (const card of this.cards) {
      this.banking.cardAuthorisations(card.id).subscribe({
        next: list => this.activity[card.id] = list,
        error: () => this.activity[card.id] = []
      });
    }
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
    this.clearActionError();
    this.banking.freezeCard(id).subscribe({
      next: () => this.reload(),
      error: e => this.fail(id, e)
    });
  }

  unfreeze(id: number) {
    this.clearActionError();
    this.banking.unfreezeCard(id).subscribe({
      next: () => this.reload(),
      error: e => this.fail(id, e)
    });
  }

  toggleInternational(card: BankCard) {
    this.clearActionError();
    this.banking.setCardInternational(card.id, !card.internationalEnabled).subscribe({
      next: () => this.reload(),
      error: e => this.fail(card.id, e)
    });
  }

  startLimits(card: BankCard) {
    this.clearActionError();
    this.limitsCardId = card.id;
    this.limitsPerTransaction = card.perTransactionLimit;
    this.limitsPerPeriod = card.periodLimit;
    this.limitsPeriod = card.periodType || 'MONTHLY';
    this.pinCardId = null;
  }

  saveLimits(card: BankCard) {
    this.clearActionError();
    this.banking.setCardLimits(card.id,
      this.limitsPerTransaction == null ? null : Number(this.limitsPerTransaction),
      this.limitsPerPeriod == null ? null : Number(this.limitsPerPeriod),
      this.limitsPeriod).subscribe({
        next: () => { this.limitsCardId = null; this.reload(); },
        error: e => this.fail(card.id, e)
      });
  }

  startPin(card: BankCard) {
    this.clearActionError();
    this.pinCardId = card.id;
    this.pinChangedCardId = null;
    this.currentPin = '';
    this.newPin = '';
    this.confirmPin = '';
    this.limitsCardId = null;
  }

  savePin(card: BankCard) {
    this.clearActionError();
    if (this.newPin !== this.confirmPin) {
      this.fail(card.id, { error: { code: 'CARD_PIN_MISMATCH' } });
      return;
    }
    this.banking.changeCardPin(card.id, this.currentPin || null, this.newPin).subscribe({
      next: () => {
        this.pinCardId = null;
        this.pinChangedCardId = card.id;
        this.currentPin = '';
        this.newPin = '';
        this.confirmPin = '';
        this.reload();
      },
      error: e => this.fail(card.id, e)
    });
  }

  tryPayment(card: BankCard) {
    this.clearActionError();
    this.demoResult = null;
    this.banking.authoriseCardPayment(card.id, Number(this.demoAmount), this.demoCurrency,
      this.demoMerchant || 'Demo store').subscribe({
        next: authorisation => {
          this.demoResult = { cardId: card.id, kind: 'approved', amountInEgp: authorisation.amountInEgp };
          this.loadActivity();
        },
        error: e => this.demoResult = { cardId: card.id, kind: 'declined', key: errorKey(e) }
      });
  }

  ask(card: BankCard, action: PendingAction) {
    this.clearActionError();
    this.pendingCardId = card.id;
    this.pendingAction = action;
  }

  confirmText(action: PendingAction): string {
    if (action === 'block') { return 'cards.confirmBlock'; }
    if (action === 'replace') { return 'cards.confirmReplace'; }
    return 'cards.confirmCancel';
  }

  confirm(card: BankCard) {
    const action = this.pendingAction;
    this.pendingCardId = null;
    const call: Observable<unknown> = action === 'block' ? this.banking.blockCard(card.id)
      : action === 'replace' ? this.banking.replaceCard(card.id)
      : this.banking.cancelCard(card.id);
    call.subscribe({ next: () => this.reload(), error: e => this.fail(card.id, e) });
  }

  private fail(cardId: number, error: unknown) {
    this.actionCardId = cardId;
    this.actionError = errorKey(error);
  }

  private clearActionError() {
    this.actionError = '';
    this.actionCardId = null;
  }
}
