import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { AuthService, UserProfile } from '../../core/auth.service';
import { ApiService } from '../../core/api.service';

interface BankAccount {
  id: number;
  customerId: number;
  accountNumber: string;
  balance: number;
  accountType: string;
  active: boolean;
}

@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [CommonModule],
  template: `
  <div class="shell">
    <header class="topbar">
      <span class="brand">🏦 Nile Bank</span>
      <span class="spacer"></span>
      <span class="muted">{{ profile?.fullName }}</span>
      <button class="link" (click)="auth.logout()">Sign out</button>
    </header>
    <main class="content">
      <h1>Good to see you, {{ firstName }}</h1>
      <p class="muted">Here is your money at a glance.</p>
      <div class="cards">
        <div class="account-card" *ngFor="let a of accounts">
          <div class="account-type">{{ a.accountType }}</div>
          <div class="balance">{{ a.balance | number:'1.2-2' }} <span>EGP</span></div>
          <div class="account-number">{{ a.accountNumber }}</div>
        </div>
      </div>
      <p class="muted" *ngIf="accounts.length === 0">No accounts yet.</p>
    </main>
  </div>`
})
export class DashboardComponent implements OnInit {
  auth = inject(AuthService);
  private api = inject(ApiService);

  profile: UserProfile | null = null;
  accounts: BankAccount[] = [];

  get firstName(): string {
    return this.profile?.fullName?.split(' ')[0] || '';
  }

  ngOnInit() {
    this.auth.loadProfile().subscribe(p => {
      this.profile = p;
      if (p.customerId) {
        this.api.get<BankAccount[]>(`/bank-account-service/api/v1/bank-accounts/customer/${p.customerId}`)
          .subscribe(a => this.accounts = a);
      }
    });
  }
}
