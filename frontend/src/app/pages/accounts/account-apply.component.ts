import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router, RouterModule } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { BankingService, Account, AccountApplicationInput } from '../../core/banking.service';
import { TranslatePipe } from '../../core/translate.pipe';
import { LabelPipe } from '../../core/label.pipe';
import { errorKey } from '../../core/api-error';
import { ProblemReferenceComponent } from '../../core/problem-reference.component';
import { NoticeComponent } from '../../core/notice.component';

@Component({
  selector: 'app-account-apply',
  standalone: true,
  imports: [NoticeComponent, CommonModule, FormsModule, RouterModule, TranslatePipe, LabelPipe, ProblemReferenceComponent],
  template: `
  <h1>{{ 'accounts.apply.title' | t }}</h1>
  <p class="muted">{{ 'accounts.apply.hint' | t }}</p>

  <div class="panel">
    <form (ngSubmit)="send()" #form="ngForm">
      <div class="form-grid">
        <label>{{ 'accounts.apply.fullName' | t }}
          <input name="fullName" [(ngModel)]="application.fullName" required maxlength="160" autocomplete="name" dir="auto">
        </label>
        <label>{{ 'accounts.apply.nationalId' | t }}
          <input name="nationalId" [(ngModel)]="application.nationalId" required inputmode="numeric"
                 maxlength="14" pattern="[0-9]{14}" dir="ltr" class="num">
          <span class="muted small-text">{{ 'accounts.apply.nationalIdHint' | t }}</span>
        </label>
        <label>{{ 'accounts.apply.dateOfBirth' | t }}
          <input name="dateOfBirth" type="date" [(ngModel)]="application.dateOfBirth" required dir="ltr">
        </label>
        <label>{{ 'accounts.apply.type' | t }}
          <select name="accountType" [(ngModel)]="application.accountType" [disabled]="availableTypes.length === 0">
            <option *ngFor="let type of availableTypes" [value]="type">{{ typeKey(type) | t }}</option>
          </select>
        </label>
        <label>{{ 'accounts.apply.phone' | t }}
          <input name="contactPhone" [(ngModel)]="application.contactPhone" required maxlength="40"
                 inputmode="tel" dir="ltr" class="num" autocomplete="tel">
        </label>
        <label>{{ 'accounts.apply.email' | t }}
          <input name="contactEmail" type="email" [(ngModel)]="application.contactEmail" maxlength="160"
                 dir="ltr" autocomplete="email">
        </label>
        <label class="wide">{{ 'accounts.apply.address' | t }}
          <input name="address" [(ngModel)]="application.address" required maxlength="300" autocomplete="street-address" dir="auto">
        </label>
        <label>{{ 'accounts.apply.city' | t }}
          <input name="city" [(ngModel)]="application.city" maxlength="120" autocomplete="address-level2" dir="auto">
        </label>
      </div>

      <p class="muted small-text" *ngIf="availableTypes.length === 0">{{ 'accounts.apply.noTypes' | t }}</p>
      <app-notice kind="error" *ngIf="error">{{ error | t }}</app-notice>
      <app-notice kind="error" *ngIf="incomplete">{{ 'accounts.apply.required' | t }}</app-notice>
      <div class="form-row">
        <button class="inline-btn" type="submit" [disabled]="sending || availableTypes.length === 0">
          {{ 'accounts.apply.submit' | t }}
        </button>
        <a class="inline-btn ghost" routerLink="/accounts">{{ 'accounts.apply.cancel' | t }}</a>
      </div>
      <app-problem-reference></app-problem-reference>
    </form>
  </div>`,
  styles: [`
    .form-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(220px, 1fr)); gap: 14px; }
    .form-grid .wide { grid-column: 1 / -1; }
    .inline-btn.ghost { background: transparent; color: var(--muted); border: 1px solid var(--border); }
  `]
})
export class AccountApplyComponent implements OnInit {
  private auth = inject(AuthService);
  private banking = inject(BankingService);
  private router = inject(Router);

  application: AccountApplicationInput = {
    fullName: '',
    nationalId: '',
    dateOfBirth: '',
    address: '',
    city: '',
    contactPhone: '',
    contactEmail: '',
    accountType: 'SAVINGS'
  };
  accounts: Account[] = [];
  sending = false;
  incomplete = false;
  error = '';

  private static readonly OPENABLE = ['SAVINGS', 'CURRENT'];

  get availableTypes(): string[] {
    const held = new Set(this.accounts.map(a => a.accountType));
    return AccountApplyComponent.OPENABLE.filter(type => !held.has(type));
  }

  typeKey(type: string): string {
    return `accounts.${type.toLowerCase()}`;
  }

  ngOnInit() {
    const cid = this.auth.customerId;
    if (cid) {
      this.banking.getMyAccounts(cid).subscribe(a => {
        this.accounts = a;
        if (!this.availableTypes.includes(this.application.accountType)) {
          this.application.accountType = this.availableTypes[0] ?? '';
        }
      });
    }
  }

  send() {
    this.error = '';
    this.incomplete = false;
    if (!this.application.fullName.trim() || !this.application.nationalId.trim()
        || !this.application.dateOfBirth || !this.application.address.trim()
        || !this.application.contactPhone.trim() || !this.application.accountType) {
      this.incomplete = true;
      return;
    }
    this.sending = true;
    this.banking.applyForAccount({
      ...this.application,
      fullName: this.application.fullName.trim(),
      nationalId: this.application.nationalId.trim(),
      address: this.application.address.trim(),
      city: this.application.city?.trim() || undefined,
      contactPhone: this.application.contactPhone.trim(),
      contactEmail: this.application.contactEmail?.trim() || undefined
    }).subscribe({
      next: () => {
        this.sending = false;
        this.router.navigate(['/accounts'], { queryParams: { applied: 1 } });
      },
      error: e => {
        this.sending = false;
        this.error = errorKey(e);
      }
    });
  }
}
