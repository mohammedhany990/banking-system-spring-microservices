import { Routes } from '@angular/router';
import { LoginComponent } from './pages/login/login.component';
import { RegisterComponent } from './pages/register/register.component';
import { ForgotPasswordComponent } from './pages/forgot-password/forgot-password.component';
import { DashboardComponent } from './pages/dashboard/dashboard.component';
import { AccountsComponent } from './pages/accounts/accounts.component';
import { AccountDetailComponent } from './pages/account-detail/account-detail.component';
import { StatementComponent } from './pages/statement/statement.component';
import { TransferComponent } from './pages/transfer/transfer.component';
import { StandingOrdersComponent } from './pages/standing-orders/standing-orders.component';
import { CardsComponent } from './pages/cards/cards.component';
import { RequestsComponent } from './pages/requests/requests.component';
import { LoansComponent } from './pages/loans/loans.component';
import { BillsComponent } from './pages/bills/bills.component';
import { StatementsComponent } from './pages/statements/statements.component';
import { NotificationsComponent } from './pages/notifications/notifications.component';
import { SettingsComponent } from './pages/settings/settings.component';
import { AdminComponent } from './pages/admin/admin.component';
import { ShellComponent } from './shell/shell.component';
import { authGuard } from './core/auth.guard';
import { adminGuard } from './core/admin.guard';
// --- Stage 3: transfer limits (agent one) ---
import { TransferLimitsComponent } from './pages/transfer-limits/transfer-limits.component';
// --- end Stage 3: transfer limits ---

export const routes: Routes = [
  { path: 'login', component: LoginComponent },
  { path: 'register', component: RegisterComponent },
  { path: 'forgot-password', component: ForgotPasswordComponent },
  {
    path: '',
    component: ShellComponent,
    canActivate: [authGuard],
    children: [
      { path: '', component: DashboardComponent },
      { path: 'accounts', component: AccountsComponent },
      { path: 'accounts/:id', component: AccountDetailComponent },
      { path: 'accounts/:id/statement', component: StatementComponent },
      { path: 'transfer', component: TransferComponent },
      { path: 'standing-orders', component: StandingOrdersComponent },
      // --- Stage 3: transfer limits (agent one) ---
      { path: 'transfer-limits', component: TransferLimitsComponent },
      // --- end Stage 3: transfer limits ---
      { path: 'cards', component: CardsComponent },
      { path: 'requests', component: RequestsComponent },
      { path: 'loans', component: LoansComponent },
      { path: 'bills', component: BillsComponent },
      { path: 'statements', component: StatementsComponent },
      { path: 'notifications', component: NotificationsComponent },
      { path: 'settings', component: SettingsComponent },
      { path: 'admin', component: AdminComponent, canActivate: [adminGuard] },
    ]
  },
  { path: '**', redirectTo: '' }
];
