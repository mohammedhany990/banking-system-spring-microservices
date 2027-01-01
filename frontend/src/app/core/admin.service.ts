import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { ApiService } from './api.service';

export interface AdminSummary {
  customers: number;
  pendingAccountRequests: number;
  pendingLoans: number;
  totalAccounts: number;
  totalBalance: number;
}

export interface AdminCustomer {
  id: number;
  firstName: string;
  lastName: string;
  username: string;
  email: string;
  phone: string | null;
  address: string | null;
  active: boolean;
  status: string;
  statusReason: string | null;
}

export interface AdminAccount {
  id: number;
  customerId: number;
  accountNumber: string;
  iban: string | null;
  balance: number;
  accountType: string;
  active: boolean;
  openingStatus: string;
  decisionReason: string | null;
}

export interface AdminAccountApplication {
  id: number;
  customerId: number;
  fullName: string;
  nationalId: string;
  dateOfBirth: string;
  address: string;
  city: string | null;
  contactPhone: string;
  contactEmail: string | null;
  accountType: string;
  status: string;
  submittedAt: string;
  reviewStartedAt: string | null;
  reviewedBy: string | null;
  decidedAt: string | null;
  decisionReason: string | null;
  accountId: number | null;
  accountNumber: string | null;
}

export interface AdminCard {
  id: number;
  cardNumber: string;
  cardHolderName: string;
  expiryDate: string;
  cardNetwork: string;
  cardType: string;
  status: string;
  accountId: number;
  spendingLimit: number | null;
}

export interface AdminLoan {
  id: number;
  customerId: number;
  accountId: number;
  amount: number;
  termInMonths: number;
  interestRate: number;
  status: string;
  rejectionReason: string | null;
  createdAt: string;
  dueDate: string;
}

export interface AdminLoanApplication extends AdminLoan {
  customerName: string;
}

export interface AdminMovement {
  transactionId: string;
  accountId: number;
  amount: number;
  transactionType: string;
  transactionStatus: string;
  transactionDate: string;
  referenceNumber: string;
}

export interface AdminCustomerFile {
  customer: AdminCustomer;
  accounts: AdminAccount[];
  cards: AdminCard[];
  loans: AdminLoan[];
  recentActivity: AdminMovement[];
}

export interface AdminUser {
  id: number;
  fullName: string;
  username: string;
  email: string;
  role: string;
  customerId: number | null;
  active: boolean;
  totpEnabled: boolean;
}

export interface TellerDeposit {
  transactionId: string;
  accountId: number;
  accountNumber: string | null;
  customerId: number | null;
  customerName: string | null;
  amount: number;
  source: string | null;
  reference: string | null;
  narration: string | null;
  operator: string | null;
  status: string;
  postedAt: string;
  entryNumber: string | null;
  balanceAfter: number | null;
  reversalOf: string | null;
  reversalReason: string | null;
  message: string | null;
}

export interface TellerWithdrawal {
  transactionId: string;
  accountId: number;
  accountNumber: string | null;
  customerId: number | null;
  amount: number;
  reference: string | null;
  narration: string | null;
  operator: string | null;
  status: string;
  postedAt: string;
  entryNumber: string | null;
  balanceAfter: number | null;
  message: string | null;
}

export interface TellerWithdrawalPage {
  content: TellerWithdrawal[];
  number: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface TellerPage {
  content: TellerDeposit[];
  number: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface TreasuryPosition {
  account: string;
  code: string;
  debits: number;
  credits: number;
  balance: number;
}

export interface TreasurySnapshot {
  accounts: TreasuryPosition[];
  customerLiability: number;
}

export interface AdminAuditEntry {
  id: number;
  source: string;
  occurredAt: string;
  actorUsername: string;
  actorUserId: number | null;
  subjectCustomerId: number | null;
  subjectUserId: number | null;
  action: string;
  details: string;
  /** The same sentence as a stable name and its one parameter, so it can be read in either language. */
  detailsCode: string | null;
  detailsParam: string | null;
  detailsParam2: string | null;
  reason: string | null;
  ipAddress: string | null;
}

export interface AdminPage<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
}

export interface AdminAuditPage {
  entries: AdminAuditEntry[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
}

const BASE = '/admin-service/api/v1/admin';

/**
 * Everything the admin area calls. One base path, one service: the admin backend reads and writes
 * through the services that own the data, so the screens never talk to five services each.
 */
@Injectable({ providedIn: 'root' })
export class AdminService {
  private api = inject(ApiService);

  tellerAccount(accountNumber: string): Observable<AdminAccount> {
    return this.api.get<AdminAccount>(`${BASE}/teller/accounts`, { accountNumber });
  }

  postTellerDeposit(deposit: { accountId: number; amount: number; source: string; reference: string; narration: string },
                    idempotencyKey: string): Observable<TellerDeposit> {
    return this.api.post<TellerDeposit>(`${BASE}/teller/deposits`, deposit, idempotencyKey);
  }

  tellerWithdrawals(accountId: number, page = 0, size = 20): Observable<TellerWithdrawalPage> {
    return this.api.get<TellerWithdrawalPage>(`${BASE}/teller/withdrawals`, { accountId, page, size });
  }

  postTellerWithdrawal(withdrawal: { accountId: number; amount: number; reference: string; narration: string },
                       idempotencyKey: string): Observable<TellerWithdrawal> {
    return this.api.post<TellerWithdrawal>(`${BASE}/teller/withdrawals`, withdrawal, idempotencyKey);
  }

  reverseTellerDeposit(transactionId: string, reason: string): Observable<TellerDeposit> {
    return this.api.post<TellerDeposit>(`${BASE}/teller/deposits/${transactionId}/reversal`, { reason });
  }

  tellerDeposits(accountId: number | null, page = 0, size = 20): Observable<TellerPage> {
    const params: Record<string, string | number> = { page, size };
    if (accountId !== null) {
      params['accountId'] = accountId;
    }
    return this.api.get<TellerPage>(`${BASE}/teller/deposits`, params);
  }

  treasury(): Observable<TreasurySnapshot> {
    return this.api.get<TreasurySnapshot>(`${BASE}/teller/treasury`);
  }

  summary(): Observable<AdminSummary> {
    return this.api.get<AdminSummary>(`${BASE}/summary`);
  }

  customers(search: string, page = 0, size = 20): Observable<AdminPage<AdminCustomer>> {
    return this.api.get<AdminPage<AdminCustomer>>(`${BASE}/customers`, { search, page, size });
  }

  customerFile(customerId: number): Observable<AdminCustomerFile> {
    return this.api.get<AdminCustomerFile>(`${BASE}/customers/${customerId}/file`);
  }

  setCustomerStatus(customerId: number, status: string, reason: string): Observable<AdminCustomer> {
    return this.api.post<AdminCustomer>(`${BASE}/customers/${customerId}/status`, { status, reason });
  }

  accountApplications(status = ''): Observable<AdminAccountApplication[]> {
    return this.api.get<AdminAccountApplication[]>(`${BASE}/account-applications`, status ? { status } : undefined);
  }

  startApplicationReview(applicationId: number): Observable<AdminAccountApplication> {
    return this.api.post<AdminAccountApplication>(`${BASE}/account-applications/${applicationId}/review`, {});
  }

  decideAccountApplication(applicationId: number, approved: boolean, reason: string): Observable<AdminAccountApplication> {
    return this.api.post<AdminAccountApplication>(`${BASE}/account-applications/${applicationId}/decision`,
      { approved, reason });
  }

  loans(status = 'PENDING'): Observable<AdminLoanApplication[]> {
    return this.api.get<AdminLoanApplication[]>(`${BASE}/loans`, { status });
  }

  decideLoan(loanId: number, approved: boolean, reason: string): Observable<AdminLoan> {
    return this.api.post<AdminLoan>(`${BASE}/loans/${loanId}/decision`, { approved, reason });
  }

  audit(filters: { eventType?: string; actor?: string; page?: number; size?: number }): Observable<AdminAuditPage> {
    const params: Record<string, string | number> = {
      page: filters.page ?? 0,
      size: filters.size ?? 25,
    };
    if (filters.eventType) { params['eventType'] = filters.eventType; }
    if (filters.actor) { params['actor'] = filters.actor; }
    return this.api.get<AdminAuditPage>(`${BASE}/audit`, params);
  }

  users(search: string, page = 0, size = 20): Observable<AdminPage<AdminUser>> {
    return this.api.get<AdminPage<AdminUser>>(`${BASE}/users`, { search, page, size });
  }

  changeRole(userId: number, role: string, reason: string): Observable<AdminUser> {
    return this.api.patch<AdminUser>(`${BASE}/users/${userId}/role`, { role, reason });
  }

  setUserActive(userId: number, active: boolean, reason: string): Observable<AdminUser> {
    return this.api.patch<AdminUser>(`${BASE}/users/${userId}/status`, { active, reason });
  }
}
