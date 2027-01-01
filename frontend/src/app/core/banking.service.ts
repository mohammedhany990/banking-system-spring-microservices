import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, map } from 'rxjs';
import { ApiService, API } from './api.service';

export interface Account {
  id: number;
  customerId: number;
  accountNumber: string;
  iban?: string;
  balance: number;
  accountType: string;
  active: boolean;
  deactivatedBy?: string;
  openingStatus?: string;
  decisionReason?: string;
}

export interface AccountApplication {
  id: number;
  customerId: number;
  fullName: string;
  nationalId: string;
  dateOfBirth: string;
  address: string;
  city?: string;
  contactPhone: string;
  contactEmail?: string;
  accountType: string;
  status: string;
  submittedAt: string;
  reviewStartedAt?: string;
  reviewedBy?: string;
  decidedAt?: string;
  decisionReason?: string;
  accountId?: number;
  accountNumber?: string;
}

export interface AccountApplicationInput {
  fullName: string;
  nationalId: string;
  dateOfBirth: string;
  address: string;
  city?: string;
  contactPhone: string;
  contactEmail?: string;
  accountType: string;
}

export interface TransactionItem {
  transactionId: string;
  accountId: number;
  relatedAccountId: number | null;
  amount: number;
  balanceAfterTransaction: number;
  transactionType: string;
  /** IN for money that arrived, OUT for money that left: the sign of the row, whatever its type. */
  direction: string | null;
  transactionStatus: string;
  transactionDate: string;
  referenceNumber: string;
  source: string | null;
  sourceReference: string | null;
  operator: string | null;
  reversalOf: string | null;
  reversalReason: string | null;
  customerName: string;
  accountNumber: string;
  success: boolean;
  message: string;
}

export interface StatementLine {
  date: string;
  reference: string;
  type: string;
  status: string;
  direction: string;
  description: string | null;
  /** The code and values the description is written from, when the row carries them. */
  descriptionCode?: string | null;
  descriptionParam?: string | null;
  descriptionParam2?: string | null;
  source: string | null;
  sourceReference: string | null;
  operator: string | null;
  relatedAccountId: number | null;
  amount: number;
  signedAmount: number;
  balance: number;
}

export interface AccountStatement {
  accountId: number;
  accountNumber: string;
  from: string;
  to: string;
  openingBalance: number;
  closingBalance: number;
  currentBalance: number;
  totalRows: number;
  returnedRows: number;
  truncated: boolean;
  rowLimit: number;
  rows: StatementLine[];
}

export interface Page<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
}

export interface TransferLimits {
  confirmTransfers: boolean;
  dailyLimit: number | null;
  monthlyLimit: number | null;
  sentToday: number;
  sentThisMonth: number;
  dailyRemaining: number | null;
  monthlyRemaining: number | null;
}

export interface UpcomingPayment {
  dueOn: string;
  amount: number;
  kind: string;
  state: string;
  description: string | null;
  toAccountNumber: string | null;
  failureReason: string | null;
}

export interface TransferConfirmation {
  confirmationId: number;
  expiresAt: string;
}

export interface TransferRow {
  transactionId: number;
  referenceNumber: string;
  direction: string;
  amount: number;
  status: string;
  transactionDate: string;
  accountNumber: string | null;
  counterpartyAccountNumber: string | null;
  description: string | null;
}

export interface ScheduledTransfer {
  id: number;
  fromAccountId: number;
  toAccountNumber: string;
  amount: number;
  description: string | null;
  executeOn: string;
  status: string;
  failureReason: string | null;
  referenceNumber: string | null;
  createdAt: string;
  executedAt: string | null;
}

export interface Beneficiary {
  id: number;
  customerId: number;
  accountNumber: string;
  nickname: string;
  accountId: number;
  createdAt: string;
}

export interface StandingOrder {
  id: number;
  customerId: number;
  fromAccountId: number;
  toAccountId: number;
  toAccountNumber: string;
  toAccountName: string;
  amount: number;
  description: string;
  frequency: string;
  nextExecutionDate: string;
  scheduledDay: number | null;
  lastExecutedDate: string | null;
  active: boolean;
  failureCount: number;
  lastFailureReason: string | null;
  lastFailureAt: string | null;
}

export interface BillerView {
  code: string;
  name: string;
  nameAr: string;
}

export interface Billers {
  billers: BillerView[];
  maxAmount: number;
}

export interface BillPayment {
  id: number;
  customerId: number;
  accountId: number;
  billerCode: string;
  billerName: string;
  billReference: string;
  amount: number;
  status: string;
  paidAt: string;
}

export interface BankCard {
  id: number;
  cardNumber: string;
  cardHolderName: string;
  expiryDate: string;
  cardNetwork: string;
  cardType: string;
  status: string;
  accountId: number;
  perTransactionLimit: number | null;
  periodLimit: number | null;
  periodType: string;
  internationalEnabled: boolean;
  pinSet: boolean;
}

export interface CardAuthorisation {
  id: number;
  merchant: string;
  amount: number;
  currency: string;
  exchangeRate: number;
  amountInEgp: number;
  outcome: string;
  declineCode: string | null;
  reference: string;
  occurredAt: string;
}

export interface Loan {
  id: number;
  customerId: number;
  accountId: number;
  amount: number;
  termInMonths: number;
  interestRate: number;
  productCode: string;
  productName: string;
  status: string;
  rejectionReason: string | null;
  createdAt: string;
  dueDate: string;
  disbursedAt: string | null;
  disbursementReference: string | null;
  monthlyPayment: number;
  totalPayable: number;
  totalInterest: number;
  amountRepaid: number;
  outstandingBalance: number;
  installmentsPaid: number;
  installmentsTotal: number;
  nextDueDate: string | null;
}

export interface LoanProduct {
  code: string;
  name: string;
  minAmount: number;
  maxAmount: number;
  minTermMonths: number;
  maxTermMonths: number;
  annualInterestRate: number;
}

export interface LoanQuote {
  monthlyPayment: number;
  totalPayment: number;
  totalInterest: number;
  remainingBalance?: number;
}

export interface RepaymentScheduleEntry {
  repaymentId: number;
  loanId: number;
  dueDate: string;
  amountDue: number;
  amountPaid: number | null;
  status: string;
  paidOn: string | null;
  createdAt: string;
}

export interface AppNotification {
  id: string;
  customerId: number;
  customerEmail: string;
  title: string;
  message: string;
  type: string;
  reasonCode: string | null;
  /** The facts behind the notice, so the sentence can be written in the reader's language. */
  params?: Record<string, string> | null;
  read: boolean;
  createdAt: string;
}

export interface AuditEvent {
  id: number;
  occurredAt: string;
  userId: number;
  username: string;
  eventType: string;
  details: string;
  ipAddress: string;
}

export interface TotpSetup {
  secret: string;
  otpAuthUrl: string;
}


export interface ChequeBookRequestItem {
  id: number;
  reference: string;
  accountId: number;
  accountNumber: string;
  leaves: number;
  status: string;
  submittedAt: string;
  decidedAt: string | null;
  decisionReason: string | null;
}

export interface SupportTicketItem {
  id: number;
  reference: string;
  subject: string;
  description: string;
  category: string;
  status: string;
  createdAt: string;
  updatedAt: string;
}

export interface TicketReplyItem {
  id: number;
  author: string;
  body: string;
  createdAt: string;
}

export interface TicketDetail {
  ticket: SupportTicketItem;
  replies: TicketReplyItem[];
}

export interface DetailsChangeItem {
  id: number;
  reference: string;
  status: string;
  currentEmail: string | null;
  currentPhone: string | null;
  currentAddress: string | null;
  requestedEmail: string | null;
  requestedPhone: string | null;
  requestedAddress: string | null;
  submittedAt: string;
  decidedAt: string | null;
  decisionReason: string | null;
}

@Injectable({ providedIn: 'root' })
export class BankingService {
  private api = inject(ApiService);
  private http = inject(HttpClient);

  getMyAccounts(customerId: number): Observable<Account[]> {
    return this.api.get<Account[]>(`/account-service/api/v1/accounts/customer/${customerId}`);
  }

  getAccount(id: number): Observable<Account> {
    return this.api.get<Account>(`/account-service/api/v1/accounts/${id}`);
  }

  applyForAccount(application: AccountApplicationInput): Observable<AccountApplication> {
    return this.api.post<AccountApplication>('/account-service/api/v1/accounts/applications', application);
  }

  myApplications(): Observable<AccountApplication[]> {
    return this.api.get<AccountApplication[]>('/account-service/api/v1/accounts/applications');
  }

  setAccountActive(id: number, active: boolean): Observable<Account> {
    return this.api.patch<Account>(`/account-service/api/v1/accounts/${id}/${active ? 'activate' : 'deactivate'}`);
  }

  withdraw(accountId: number, amount: number, description: string, key: string): Observable<TransactionItem> {
    return this.api.post<TransactionItem>('/transaction-service/api/v1/transactions/withdraw',
      { accountId, amount, description }, key);
  }

  transfer(fromAccountId: number, toAccountId: number, amount: number, description: string, key: string,
           confirmation?: { id: number; code: string }): Observable<TransactionItem> {
    return this.api.post<TransactionItem>('/transaction-service/api/v1/transactions/transfer',
      { fromAccountId, toAccountId, amount, description }, key, this.codeHeaders(confirmation));
  }

  transferToAccount(fromAccountId: number, toAccountNumber: string, amount: number, description: string,
      key: string, confirmation?: { id: number; code: string }): Observable<TransactionItem> {
    return this.api.post<TransactionItem>('/transaction-service/api/v1/transactions/transfer-to-account',
      { fromAccountId, toAccountNumber, amount, description }, key, this.codeHeaders(confirmation));
  }

  private codeHeaders(confirmation?: { id: number; code: string }): Record<string, string> | undefined {
    return confirmation
      ? { 'X-Confirmation-Id': String(confirmation.id), 'X-Transfer-Code': confirmation.code }
      : undefined;
  }

  history(accountId: number, from: string | null, to: string | null, page: number, size: number,
      filters: { type?: string; minAmount?: number; maxAmount?: number; search?: string } = {}): Observable<Page<TransactionItem>> {
    const params: Record<string, string | number> = { page, size };
    if (from) { params['from'] = from; }
    if (to) { params['to'] = to; }
    if (filters.type) { params['type'] = filters.type; }
    if (filters.minAmount != null) { params['minAmount'] = filters.minAmount; }
    if (filters.maxAmount != null) { params['maxAmount'] = filters.maxAmount; }
    if (filters.search) { params['search'] = filters.search; }
    return this.api.get<Page<TransactionItem>>(`/transaction-service/api/v1/transactions/account/${accountId}`, params);
  }

  accountStatement(accountId: number, from: string | null, to: string | null,
      limit = 500): Observable<AccountStatement> {
    const params: Record<string, string | number> = { limit };
    if (from) { params['from'] = from; }
    if (to) { params['to'] = to; }
    return this.api.get<AccountStatement>(
      `/transaction-service/api/v1/transactions/account/${accountId}/statement-detail`, params);
  }

  statementCsv(accountId: number, from: string | null, to: string | null): Observable<string> {
    const params: Record<string, string> = {};
    if (from) { params['from'] = from; }
    if (to) { params['to'] = to; }
    return this.api.getText(`/transaction-service/api/v1/transactions/account/${accountId}/statement`, params);
  }

  /** The statement as the bank's own PDF, in the language the customer is reading the account in. */
  statementPdf(accountId: number, from: string | null, to: string | null, lang: string): Observable<Blob> {
    const params: Record<string, string> = { lang };
    if (from) { params['from'] = from; }
    if (to) { params['to'] = to; }
    return this.api.getBlob(`/transaction-service/api/v1/transactions/account/${accountId}/statement.pdf`, params);
  }

  listBeneficiaries(): Observable<Beneficiary[]> {
    return this.api.get<Beneficiary[]>('/transaction-service/api/v1/beneficiaries');
  }

  upcomingPayments(): Observable<UpcomingPayment[]> {
    return this.api.get<UpcomingPayment[]>('/transaction-service/api/v1/transactions/upcoming-payments');
  }

  transfers(page = 0, size = 10): Observable<Page<TransferRow>> {
    return this.api.get<Page<TransferRow>>('/transaction-service/api/v1/transactions/transfers', { page, size });
  }

  scheduledTransfers(): Observable<ScheduledTransfer[]> {
    return this.api.get<ScheduledTransfer[]>('/transaction-service/api/v1/scheduled-transfers');
  }

  scheduleTransfer(fromAccountId: number, toAccountNumber: string, amount: number,
                   description: string, executeOn: string): Observable<ScheduledTransfer> {
    return this.api.post<ScheduledTransfer>('/transaction-service/api/v1/scheduled-transfers',
      { fromAccountId, toAccountNumber, amount, description, executeOn });
  }

  cancelScheduledTransfer(id: number): Observable<void> {
    return this.api.delete<void>(`/transaction-service/api/v1/scheduled-transfers/${id}`);
  }

  transferLimits(): Observable<TransferLimits> {
    return this.api.get<TransferLimits>('/transaction-service/api/v1/transfer-limits');
  }

  setTransferLimits(dailyLimit: number | null, monthlyLimit: number | null,
                    confirmTransfers: boolean): Observable<TransferLimits> {
    return this.api.put<TransferLimits>('/transaction-service/api/v1/transfer-limits',
      { dailyLimit, monthlyLimit, confirmTransfers });
  }

  requestTransferConfirmation(fromAccountId: number, toAccountNumber: string, amount: number,
                              description: string): Observable<TransferConfirmation> {
    return this.api.post<TransferConfirmation>(
      '/transaction-service/api/v1/transactions/transfer-confirmations',
      { fromAccountId, toAccountNumber, amount, description });
  }

  addBeneficiary(accountNumber: string, nickname: string): Observable<Beneficiary> {
    return this.api.post<Beneficiary>('/transaction-service/api/v1/beneficiaries', { accountNumber, nickname });
  }

  deleteBeneficiary(id: number): Observable<void> {
    return this.api.delete<void>(`/transaction-service/api/v1/beneficiaries/${id}`);
  }

  listStandingOrders(): Observable<StandingOrder[]> {
    return this.api.get<StandingOrder[]>('/transaction-service/api/v1/standing-orders');
  }

  createStandingOrder(fromAccountId: number, toAccountId: number | null, toAccountNumber: string,
      amount: number, description: string, frequency: string, firstExecutionDate: string): Observable<StandingOrder> {
    return this.api.post<StandingOrder>('/transaction-service/api/v1/standing-orders',
      { fromAccountId, toAccountId, toAccountNumber, amount, description, frequency, firstExecutionDate });
  }

  cancelStandingOrder(id: number): Observable<void> {
    return this.api.delete<void>(`/transaction-service/api/v1/standing-orders/${id}`);
  }

  listBillers(): Observable<Billers> {
    return this.api.get<Billers>('/transaction-service/api/v1/billers');
  }

  payBill(accountId: number, billerCode: string, billReference: string, amount: number, key: string): Observable<BillPayment> {
    return this.api.post<BillPayment>('/transaction-service/api/v1/bill-payments',
      { accountId, billerCode, billReference, amount }, key);
  }

  listBillPayments(): Observable<BillPayment[]> {
    return this.api.get<BillPayment[]>('/transaction-service/api/v1/bill-payments');
  }

  getCardsByAccount(accountId: number): Observable<BankCard[]> {
    return this.api.get<BankCard[]>(`/card-service/api/v1/cards/account/${accountId}`);
  }

  createCard(accountId: number, cardNetwork: string, cardType: string): Observable<BankCard> {
    return this.api.post<BankCard>('/card-service/api/v1/cards', { accountId, cardNetwork, cardType });
  }

  freezeCard(id: number): Observable<BankCard> {
    return this.api.put<BankCard>(`/card-service/api/v1/cards/${id}/freeze`, {});
  }

  unfreezeCard(id: number): Observable<BankCard> {
    return this.api.put<BankCard>(`/card-service/api/v1/cards/${id}/unfreeze`, {});
  }

  blockCard(id: number): Observable<void> {
    return this.api.put<void>(`/card-service/api/v1/cards/${id}/block`, {});
  }

  setCardInternational(id: number, enabled: boolean): Observable<BankCard> {
    return this.api.put<BankCard>(`/card-service/api/v1/cards/${id}/international`, { enabled });
  }

  setCardLimits(id: number, perTransactionLimit: number | null, periodLimit: number | null,
      periodType: string): Observable<BankCard> {
    return this.api.put<BankCard>(`/card-service/api/v1/cards/${id}/limits`,
      { perTransactionLimit, periodLimit, periodType });
  }

  changeCardPin(id: number, currentPin: string | null, newPin: string): Observable<BankCard> {
    return this.api.put<BankCard>(`/card-service/api/v1/cards/${id}/pin`, { currentPin, newPin });
  }

  replaceCard(id: number): Observable<BankCard> {
    return this.api.put<BankCard>(`/card-service/api/v1/cards/${id}/replace`, {});
  }

  cancelCard(id: number): Observable<BankCard> {
    return this.api.put<BankCard>(`/card-service/api/v1/cards/${id}/cancel`, {});
  }

  authoriseCardPayment(id: number, amount: number, currency: string, merchant: string): Observable<CardAuthorisation> {
    return this.api.post<CardAuthorisation>(`/card-service/api/v1/cards/${id}/authorisations`,
      { amount, currency, merchant });
  }

  cardAuthorisations(id: number): Observable<CardAuthorisation[]> {
    return this.api.get<CardAuthorisation[]>(`/card-service/api/v1/cards/${id}/authorisations`);
  }

  getMyLoans(customerId: number): Observable<Loan[]> {
    return this.http.get<Loan[]>(`${API}/loan-service/api/v1/loans/customer/${customerId}`);
  }

  loanProducts(): Observable<LoanProduct[]> {
    return this.http.get<LoanProduct[]>(`${API}/loan-service/api/v1/loans/products`);
  }

  applyLoan(customerId: number, accountId: number, amount: number, termInMonths: number, productCode: string): Observable<Loan> {
    return this.http.post<Loan>(`${API}/loan-service/api/v1/loans/apply`,
      { customerId, accountId, amount, termInMonths, productCode });
  }

  loanQuote(amount: number, termInMonths: number, productCode?: string): Observable<LoanQuote> {
    const params: Record<string, string | number> = { amount, termInMonths };
    if (productCode) {
      params['productCode'] = productCode;
    }
    return this.api.get<LoanQuote>('/loan-service/api/v1/loans/calculator', params);
  }

  getRepaymentSchedule(loanId: number): Observable<RepaymentScheduleEntry[]> {
    return this.http.get<RepaymentScheduleEntry[]>(`${API}/loan-service/api/v1/loans/${loanId}/repayment-schedule`);
  }

  payLoanInstallment(loanId: number, repaymentId: number, accountId: number): Observable<Loan> {
    return this.http.post<Loan>(`${API}/loan-service/api/v1/loans/${loanId}/repayments/${repaymentId}/pay`,
      { accountId });
  }

  cancelLoan(loanId: number): Observable<Loan> {
    return this.http.put<Loan>(`${API}/loan-service/api/v1/loans/${loanId}/cancel`, {});
  }

  adminGetLoansByStatus(status: string): Observable<Loan[]> {
    return this.http.get<Loan[]>(`${API}/loan-service/api/v1/loans/status/${status}`);
  }

  adminApproveLoan(loanId: number): Observable<Loan> {
    return this.http.put<Loan>(`${API}/loan-service/api/v1/loans/${loanId}/approve`, {});
  }

  adminRejectLoan(loanId: number, reason: string): Observable<Loan> {
    return this.http.put<Loan>(`${API}/loan-service/api/v1/loans/${loanId}/reject`, { reason });
  }

  notifications(): Observable<AppNotification[]> {
    return this.api.get<AppNotification[]>('/notification-service/api/v1/notifications/inbox');
  }

  unreadNotificationCount(): Observable<number> {
    return this.api.get<number>('/notification-service/api/v1/notifications/inbox/unread-count');
  }

  markAllNotificationsRead(): Observable<number> {
    return this.api.put<number>('/notification-service/api/v1/notifications/inbox/read-all', {});
  }

  markNotificationRead(id: string): Observable<AppNotification> {
    return this.api.put<AppNotification>(
      `/notification-service/api/v1/notifications/${id}/read?isRead=true`, {});
  }

  myAuditEvents(): Observable<AuditEvent[]> {
    return this.api.get<AuditEvent[]>('/user-service/api/v1/audit/me');
  }

  adminAuditEvents(page: number, size: number): Observable<Page<AuditEvent>> {
    return this.api.get<Page<AuditEvent>>('/user-service/api/v1/audit', { page, size });
  }

  totpSetup(password: string): Observable<TotpSetup> {
    return this.api.post<TotpSetup>('/user-service/api/v1/auth/totp/setup', { password });
  }

  totpEnable(code: string, password: string): Observable<void> {
    return this.api.post<void>('/user-service/api/v1/auth/totp/enable', { code, password });
  }

  totpDisable(code: string, password: string): Observable<void> {
    return this.api.post<void>('/user-service/api/v1/auth/totp/disable', { code, password });
  }


  listChequeBookRequests(): Observable<ChequeBookRequestItem[]> {
    return this.api.get<ChequeBookRequestItem[]>('/customer-service/api/v1/cheque-book-requests');
  }

  requestChequeBook(accountId: number, leaves: number): Observable<ChequeBookRequestItem> {
    return this.api.post<ChequeBookRequestItem>('/customer-service/api/v1/cheque-book-requests',
      { accountId, leaves });
  }

  cancelChequeBookRequest(id: number): Observable<ChequeBookRequestItem> {
    return this.api.put<ChequeBookRequestItem>(`/customer-service/api/v1/cheque-book-requests/${id}/cancel`, {});
  }

  listTickets(): Observable<SupportTicketItem[]> {
    return this.api.get<SupportTicketItem[]>('/customer-service/api/v1/tickets');
  }

  openTicket(subject: string, description: string, category: string): Observable<SupportTicketItem> {
    return this.api.post<SupportTicketItem>('/customer-service/api/v1/tickets',
      { subject, description, category });
  }

  ticketDetail(id: number): Observable<TicketDetail> {
    return this.api.get<TicketDetail>(`/customer-service/api/v1/tickets/${id}`);
  }

  replyToTicket(id: number, body: string): Observable<TicketDetail> {
    return this.api.post<TicketDetail>(`/customer-service/api/v1/tickets/${id}/replies`, { body });
  }

  listDetailsChanges(): Observable<DetailsChangeItem[]> {
    return this.api.get<DetailsChangeItem[]>('/customer-service/api/v1/details-changes');
  }

  requestDetailsChange(email: string, phone: string, address: string): Observable<DetailsChangeItem> {
    return this.api.post<DetailsChangeItem>('/customer-service/api/v1/details-changes',
      { email: email || null, phone: phone || null, address: address || null });
  }

  withdrawDetailsChange(id: number): Observable<DetailsChangeItem> {
    return this.api.put<DetailsChangeItem>(`/customer-service/api/v1/details-changes/${id}/withdraw`, {});
  }

  changePassword(currentPassword: string, newPassword: string): Observable<void> {
    return this.api.post<void>('/user-service/api/v1/auth/change-password', { currentPassword, newPassword });
  }
}
