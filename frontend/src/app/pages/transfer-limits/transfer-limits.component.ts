import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { BankingService, TransferLimits } from '../../core/banking.service';
import { TranslatePipe } from '../../core/translate.pipe';
import { MoneyPipe } from '../../core/local-format.pipe';
import { errorKey } from '../../core/api-error';
import { ProblemReferenceComponent } from '../../core/problem-reference.component';
import { NoticeComponent } from '../../core/notice.component';

/**
 * The customer's own ceilings on what they send, and how much of them is left. A ceiling that
 * was never set says so instead of showing a number nobody chose.
 */
@Component({
  selector: 'app-transfer-limits',
  standalone: true,
  imports: [NoticeComponent, CommonModule, FormsModule, TranslatePipe, MoneyPipe, ProblemReferenceComponent],
  template: `
  <h1>{{ 'limits.title' | t }}</h1>

  <div class="panel">
    <p class="muted">{{ 'limits.explain' | t }}</p>
    <app-notice kind="error" *ngIf="error">{{ error | t }}</app-notice>
    <!-- The form only exists once the saved ceilings have arrived. A form that is filled in
         before the answer lands would overwrite what the customer typed with the old numbers. -->
    <ng-container *ngIf="limits; else loading">
      <div class="form-row">
        <label>{{ 'limits.daily' | t }}<input type="number" min="0.01" step="0.01" [(ngModel)]="dailyLimit"></label>
        <label>{{ 'limits.monthly' | t }}<input type="number" min="0.01" step="0.01" [(ngModel)]="monthlyLimit"></label>
        <button class="inline-btn" (click)="save()" [disabled]="busy">{{ 'limits.save' | t }}</button>
      </div>
      <label class="check-row">
        <input type="checkbox" [(ngModel)]="confirmTransfers"> {{ 'limits.confirmTransfers' | t }}
      </label>
      <app-notice kind="success" *ngIf="saved">{{ 'limits.saved' | t }}</app-notice>
      <app-problem-reference></app-problem-reference>
    </ng-container>
    <ng-template #loading><p class="muted" *ngIf="!error">{{ 'common.loading' | t }}</p></ng-template>
  </div>

  <div class="panel" *ngIf="limits">
    <div class="row-between">
      <span>{{ 'limits.sentToday' | t }}</span>
      <span class="num">{{ limits.sentToday | money }}</span>
    </div>
    <div class="row-between">
      <span>{{ 'limits.leftToday' | t }}</span>
      <span class="num" *ngIf="limits.dailyRemaining !== null; else noDaily">{{ limits.dailyRemaining | money }}</span>
      <ng-template #noDaily><span class="muted">{{ 'limits.notSet' | t }}</span></ng-template>
    </div>
    <div class="row-between">
      <span>{{ 'limits.sentThisMonth' | t }}</span>
      <span class="num">{{ limits.sentThisMonth | money }}</span>
    </div>
    <div class="row-between">
      <span>{{ 'limits.leftThisMonth' | t }}</span>
      <span class="num" *ngIf="limits.monthlyRemaining !== null; else noMonthly">{{ limits.monthlyRemaining | money }}</span>
      <ng-template #noMonthly><span class="muted">{{ 'limits.notSet' | t }}</span></ng-template>
    </div>
  </div>`
})
export class TransferLimitsComponent implements OnInit {
  private banking = inject(BankingService);

  limits: TransferLimits | null = null;
  dailyLimit: number | null = null;
  monthlyLimit: number | null = null;
  confirmTransfers = false;
  busy = false;
  saved = false;
  error = '';

  ngOnInit() {
    this.load();
  }

  private load() {
    this.banking.transferLimits().subscribe({
      next: limits => {
        this.limits = limits;
        this.dailyLimit = limits.dailyLimit;
        this.monthlyLimit = limits.monthlyLimit;
        this.confirmTransfers = limits.confirmTransfers;
      },
      error: e => this.error = errorKey(e)
    });
  }

  save() {
    this.busy = true;
    this.saved = false;
    this.error = '';
    this.banking.setTransferLimits(this.dailyLimit, this.monthlyLimit, this.confirmTransfers).subscribe({
      next: limits => {
        this.limits = limits;
        this.dailyLimit = limits.dailyLimit;
        this.monthlyLimit = limits.monthlyLimit;
        this.confirmTransfers = limits.confirmTransfers;
        this.saved = true;
        this.busy = false;
      },
      error: e => {
        this.error = errorKey(e);
        this.busy = false;
      }
    });
  }
}
