import { test, expect, Page, request } from '@playwright/test';
import { verifyEmailAddress } from './support/verification';

/**
 * Stage 9 in a real browser: a customer asks for an account, an administrator decides it with a
 * reason, freezes the customer, and the audit screen shows both actions.
 *
 * The customer is created through the API so the test owns the data it approves, and the pending
 * request goes through the customer-facing request endpoint, which always waits for a decision.
 */
const RUN = Date.now().toString(36);
const CUSTOMER = {
  fullName: 'Admin Queue Tester',
  email: `adm${RUN}@example.com`,
  password: 'Admin!2345',
};
const ADMIN = { email: 'admin@admin.com', password: process.env.ADMIN_PASSWORD || '12345678' };
const APPROVAL_REASON = 'Salary certificate checked';
const LOAN_REASON = 'Income verified for the loan';
const LOAN_REJECTION_REASON = 'Debt-to-income ratio exceeds the bank limit';
const FREEZE_REASON = 'Suspected fraud reported by the customer';

async function shot(page: Page, name: string) {
  await page.screenshot({ path: `e2e/screenshots/${name}.png`, fullPage: true });
}

async function signInCustomer(page: Page, email: string, password: string) {
  await page.goto('/login');
  await page.getByLabel('Email').fill(email);
  await page.getByLabel('Password', { exact: true }).fill(password);
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page.getByRole('heading', { name: /Good to see you/ })).toBeVisible({ timeout: 60000 });
}

async function signInOperator(page: Page, email: string, password: string) {
  await page.goto('/admin/login');
  await page.getByLabel('Email').fill(email);
  await page.getByLabel('Password', { exact: true }).fill(password);
  await page.getByRole('button', { name: 'Sign in to operations' }).click();
  await expect(page.getByRole('heading', { name: 'Administration' })).toBeVisible({ timeout: 60000 });
}

test('admin: approve an account request, freeze the customer, see the audit', async ({ page }) => {
  const base = process.env.BASE_URL || 'http://localhost:4200';
  const api = await request.newContext({ baseURL: base });

  const registered = await api.post('/user-service/api/v1/auth/register', {
    data: { fullName: CUSTOMER.fullName, email: CUSTOMER.email, password: CUSTOMER.password },
  });
  expect(registered.ok()).toBeTruthy();
  const customerId: number = (await registered.json()).data.customerId;
  await verifyEmailAddress(api, CUSTOMER.email);

  const signInAsCustomer = await api.post('/user-service/api/v1/auth/login', {
    data: { email: CUSTOMER.email, password: CUSTOMER.password, clientTimeZone: 'Africa/Cairo' },
  });
  const customerToken = (await signInAsCustomer.json()).data.accessToken;

  const requested = await api.post('/account-service/api/v1/accounts/applications', {
    data: {
      fullName: CUSTOMER.fullName, nationalId: '29001011234567', dateOfBirth: '1990-01-01',
      address: '9 Queue Street', city: 'Cairo', contactPhone: '01000000000',
      contactEmail: CUSTOMER.email, accountType: 'SAVINGS',
    },
    headers: { Authorization: `Bearer ${customerToken}` },
  });
  const requestedBody = await requested.text();
  expect(requested.status(), 'application: ' + requestedBody).toBe(201);
  const application = JSON.parse(requestedBody).data;
  expect(application.status).toBe('SUBMITTED');
  expect(application.accountNumber).toBeFalsy();

  const adminSignIn = await api.post('/user-service/api/v1/auth/login', {
    data: { email: ADMIN.email, password: ADMIN.password, clientTimeZone: 'Africa/Cairo' },
  });
  expect(adminSignIn.ok(), 'admin sign-in: ' + (await adminSignIn.text())).toBeTruthy();
  const adminToken = (await adminSignIn.json()).data.accessToken;

  // An account exists for nobody before the bank approves the application.
  const beforeApproval = await api.get(`/account-service/api/v1/accounts/customer/${customerId}`, {
    headers: { Authorization: `Bearer ${customerToken}` },
  });
  expect((await beforeApproval.json()).data).toHaveLength(0);

  const queue = await api.get('/admin-service/api/v1/admin/account-applications', {
    headers: { Authorization: `Bearer ${adminToken}` },
  });
  const queueBody = await queue.text();
  expect(queue.status(), 'admin queue answered ' + queue.status() + ': ' + queueBody).toBe(200);
  expect(queueBody, 'admin queue body: ' + queueBody).toContain('SUBMITTED');

  await signInOperator(page, ADMIN.email, ADMIN.password);

  // The admin area has its own frame and its own navigation.
  await page.goto('/admin');
  await expect(page.getByRole('heading', { name: 'Administration' })).toBeVisible();
  await expect(page.locator('.admin-nav a', { hasText: 'Customers' })).toBeVisible();
  await shot(page, 'adm-01-overview');

  // The queue, and a decision with a reason the customer is told.
  await page.locator('.admin-nav a', { hasText: 'Account applications' }).click();
  await expect(page.getByRole('heading', { name: 'Account applications' })).toBeVisible();
  const queueRow = page.locator('.application', { hasText: CUSTOMER.fullName }).first();
  await expect(page.getByRole('combobox')).toHaveCount(0);
  await expect(queueRow).toBeVisible();
  await expect(queueRow.getByRole('button', { name: 'Reject' })).toBeVisible();
  await expect(queueRow).toContainText(/savings/i);
  await queueRow.getByRole('button', { name: 'Start review' }).click();
  await expect(queueRow.locator('.badge')).toContainText('In review');
  await queueRow.getByPlaceholder('Required to reject; the customer reads it').fill(APPROVAL_REASON);
  await queueRow.getByRole('button', { name: 'Approve and open the account' }).click();
  await expect(page.getByText('Approved. The account is open.')).toBeVisible({ timeout: 30000 });
  await expect(page.locator('.application', { hasText: CUSTOMER.fullName })).toHaveCount(0);
  await shot(page, 'adm-02-requests-approved');

  // The account the customer asked for is now open and usable.
  const accounts = await api.get(`/account-service/api/v1/accounts/customer/${customerId}`, {
    headers: { Authorization: `Bearer ${customerToken}` },
  });
  const approved = (await accounts.json()).data.find((a: { accountNumber: string }) => a.accountNumber);
  expect(approved.openingStatus).toBe('OPEN');
  expect(approved.active).toBe(true);
  expect(approved.balance).toBe(0);

  const initialLoanQueue = page.waitForResponse(response => {
    const url = new URL(response.url());
    return response.request().method() === 'GET' && url.pathname.endsWith('/admin/loans')
      && url.searchParams.get('status') === 'PENDING' && response.status() === 200;
  });
  await page.goto('/admin/loans');
  await initialLoanQueue;
  await expect(page.locator('.request', { hasText: CUSTOMER.fullName })).toHaveCount(0);

  const loanApplied = await api.post('/loan-service/api/v1/loans/apply', {
    data: {
      customerId, accountId: approved.id, amount: 40000, termInMonths: 12,
      productCode: 'PERSONAL_STARTER',
    },
    headers: { Authorization: `Bearer ${customerToken}` },
  });
  const loanAppliedBody = await loanApplied.text();
  expect(loanApplied.status(), 'loan application: ' + loanAppliedBody).toBe(201);
  const loanId: number = JSON.parse(loanAppliedBody).id;
  const blankRejection = await api.post(`/loan-service/api/v1/admin/loans/${loanId}/decision`, {
    data: { approved: false, reason: '   ' },
    headers: { Authorization: `Bearer ${adminToken}` },
  });
  expect(blankRejection.status()).toBe(400);
  await expect(page.locator('.request', { hasText: CUSTOMER.fullName })).toHaveCount(1, { timeout: 30000 });

  await page.goto('/admin');
  const overviewLoanRow = page.locator('.loan-request', { hasText: CUSTOMER.fullName });
  await expect(overviewLoanRow).toHaveCount(1);
  await expect(overviewLoanRow).toContainText('40,000.00');
  await expect(overviewLoanRow).toContainText('12m');
  await expect(overviewLoanRow).toContainText('Interest rate: 21.75%');
  await expect(overviewLoanRow.locator('.stamp')).toHaveText(/\d/);
  await expect(overviewLoanRow.getByRole('button', { name: 'Approve' })).toHaveCount(0);
  await expect(overviewLoanRow.getByRole('link', { name: 'Review' })).toHaveAttribute('href', '/admin/loans');
  const overviewFileLink = overviewLoanRow.getByRole('link', { name: 'Open file' });
  await expect(overviewFileLink).toHaveAttribute('href', `/admin/customers/${customerId}`);
  await overviewFileLink.click();
  await expect(page).toHaveURL(new RegExp(`/admin/customers/${customerId}$`));
  await expect(page.getByRole('heading', { name: CUSTOMER.fullName })).toBeVisible();

  await page.goto('/admin/loans');
  await expect(page.getByRole('heading', { name: 'Loan applications' })).toBeVisible();
  let loanRow = page.locator('.request', { hasText: CUSTOMER.fullName });
  await expect(loanRow).toHaveCount(1);
  await expect(loanRow).toContainText('40,000.00');
  await expect(loanRow).toContainText('12m');
  await expect(loanRow).toContainText('Interest rate: 21.75%');
  await expect(loanRow.locator('.loan-date')).toHaveText(/\d/);
  const loanFileLink = loanRow.getByRole('link', { name: 'Open file' });
  await expect(loanFileLink).toHaveAttribute('href', `/admin/customers/${customerId}`);
  const loanFilters = page.getByRole('group', { name: 'Show applications' });
  await expect(loanFilters).toBeVisible();
  await expect(page.getByRole('combobox')).toHaveCount(0);
  await expect(loanFilters.getByRole('button', { name: 'Waiting for review' })).toHaveAttribute('aria-pressed', 'true');
  const approvedList = page.waitForRequest(request => {
    const url = new URL(request.url());
    return request.method() === 'GET' && url.pathname.endsWith('/admin/loans')
      && url.searchParams.get('status') === 'ACTIVE';
  });
  await loanFilters.getByRole('button', { name: 'Approved' }).click();
  await approvedList;
  await expect(loanFilters.getByRole('button', { name: 'Approved' })).toHaveAttribute('aria-pressed', 'true');
  await expect(page.locator('.request', { hasText: CUSTOMER.fullName })).toHaveCount(0);
  const pendingList = page.waitForRequest(request => {
    const url = new URL(request.url());
    return request.method() === 'GET' && url.pathname.endsWith('/admin/loans')
      && url.searchParams.get('status') === 'PENDING';
  });
  await loanFilters.getByRole('button', { name: 'Waiting for review' }).click();
  await pendingList;
  loanRow = page.locator('.request', { hasText: CUSTOMER.fullName });
  await expect(loanRow).toHaveCount(1);
  await page.getByRole('button', { name: 'العربية' }).click();
  await page.goto('/admin/loans');
  await expect(page.getByRole('heading', { name: 'طلبات القروض' })).toBeVisible();
  const arabicFilters = page.getByRole('group', { name: 'عرض الطلبات' });
  await expect(arabicFilters).toBeVisible();
  await expect(page.getByRole('combobox')).toHaveCount(0);
  await expect(arabicFilters.getByRole('button', { name: 'بانتظار المراجعة' })).toHaveAttribute('aria-pressed', 'true');
  const arabicLoanRow = page.locator('.request', { hasText: CUSTOMER.fullName });
  await expect(arabicLoanRow).toHaveCount(1);
  await expect(arabicLoanRow).toContainText('معدل الفائدة');
  const arabicFileLink = arabicLoanRow.getByRole('link', { name: 'فتح الملف' });
  await expect(arabicFileLink).toHaveAttribute('href', `/admin/customers/${customerId}`);
  await arabicFileLink.click();
  await expect(page).toHaveURL(new RegExp(`/admin/customers/${customerId}$`));
  await expect(page.getByRole('heading', { name: CUSTOMER.fullName })).toBeVisible();
  await page.getByRole('button', { name: 'English' }).click();
  await page.goto('/admin/loans');
  loanRow = page.locator('.request', { hasText: CUSTOMER.fullName });
  await loanRow.getByRole('button', { name: 'Reject' }).click();
  await expect(page.getByText('A reason is required.')).toBeVisible();
  await loanRow.getByPlaceholder('Say why, in a sentence').fill(LOAN_REASON);
  await loanRow.getByRole('button', { name: 'Approve' }).click();
  await expect(loanRow).toHaveCount(0);
  await shot(page, 'adm-02b-loan-approved');

  const rejectedLoanResponse = await api.post('/loan-service/api/v1/loans/apply', {
    data: { customerId, accountId: approved.id, amount: 12000, termInMonths: 12, productCode: 'PERSONAL_STARTER' },
    headers: { Authorization: `Bearer ${customerToken}` },
  });
  const rejectedLoanBody = await rejectedLoanResponse.text();
  expect(rejectedLoanResponse.status(), 'second loan application: ' + rejectedLoanBody).toBe(201);
  const rejectedLoanId: number = JSON.parse(rejectedLoanBody).id;
  const rejection = await api.post(`/loan-service/api/v1/admin/loans/${rejectedLoanId}/decision`, {
    data: { approved: false, reason: LOAN_REJECTION_REASON },
    headers: { Authorization: `Bearer ${adminToken}` },
  });
  expect(rejection.status(), 'loan rejection: ' + (await rejection.text())).toBe(200);
  await page.goto('/admin/loans');
  const rejectedFilter = page.getByRole('group', { name: 'Show applications' });
  const rejectedList = page.waitForRequest(request => {
    const url = new URL(request.url());
    return request.method() === 'GET' && url.pathname.endsWith('/admin/loans')
      && url.searchParams.get('status') === 'REJECTED';
  });
  await rejectedFilter.getByRole('button', { name: 'Rejected' }).click();
  await rejectedList;
  const rejectedRow = page.locator('.request', { hasText: CUSTOMER.fullName });
  await expect(rejectedRow).toContainText(LOAN_REJECTION_REASON);
  await shot(page, 'adm-02c-loan-rejected');

  // The customer file, and freezing them with a reason.
  await page.locator('.admin-nav a', { hasText: 'Customers' }).click();
  await page.getByPlaceholder('Name or email').fill(CUSTOMER.email);
  await page.getByRole('button', { name: 'Search' }).click();
  // The stack also holds the smoke registration, so open the row for this customer rather than
  // whichever row happens to be first.
  const fileRow = page.locator('tbody tr', { hasText: CUSTOMER.email });
  await expect(fileRow).toHaveCount(1);
  await fileRow.getByRole('button', { name: 'Open file' }).click();
  await expect(page.getByRole('heading', { name: new RegExp(CUSTOMER.fullName) })).toBeVisible();
  await expect(page.locator('.badge', { hasText: 'Active' }).first()).toBeVisible();
  await shot(page, 'adm-03-customer-file');

  await page.getByPlaceholder('Say why, in a sentence').fill(FREEZE_REASON);
  await page.getByRole('button', { name: 'Freeze' }).click();
  await expect(page.getByText('Status changed and recorded.')).toBeVisible({ timeout: 30000 });
  await expect(page.locator('.badge', { hasText: 'Frozen' }).first()).toBeVisible();
  await shot(page, 'adm-04-customer-frozen');

  // A frozen customer cannot move money: the accounts are inactive.
  const frozenAccounts = await api.get(`/account-service/api/v1/accounts/customer/${customerId}`, {
    headers: { Authorization: `Bearer ${customerToken}` },
  });
  const frozen = (await frozenAccounts.json()).data.every((a: { active: boolean }) => a.active === false);
  expect(frozen).toBeTruthy();

  // Suspending a sign-in uses the typed reason in the actual PATCH body, in both UI languages.
  await page.locator('.admin-nav a', { hasText: 'Users and roles' }).click();
  await expect(page.getByRole('heading', { name: 'Users and roles' })).toBeVisible();
  await page.locator('input[name="search"]').fill(CUSTOMER.email);
  await page.getByRole('button', { name: 'Search' }).click();
  const userRow = page.locator('tbody tr', { hasText: CUSTOMER.email });
  await expect(userRow).toHaveCount(1);
  await page.locator('input[name="reason"]').fill(FREEZE_REASON);
  const suspendRequest = page.waitForRequest(request => request.url().includes('/admin-service/api/v1/admin/users/')
    && request.url().endsWith('/status') && request.method() === 'PATCH');
  await userRow.getByRole('button', { name: 'Suspend' }).click();
  expect((await suspendRequest).postDataJSON()).toEqual({ active: false, reason: FREEZE_REASON });
  await expect(userRow.getByRole('button', { name: 'Reactivate' })).toBeVisible();

  await page.getByRole('button', { name: 'العربية' }).click();
  await expect(page.getByRole('heading', { name: 'المستخدمون والصلاحيات' })).toBeVisible();
  await page.locator('input[name="reason"]').fill('تم التحقق من السبب');
  const reactivateRequest = page.waitForRequest(request => request.url().includes('/admin-service/api/v1/admin/users/')
    && request.url().endsWith('/status') && request.method() === 'PATCH');
  await userRow.getByRole('button', { name: 'إعادة التنشيط' }).click();
  expect((await reactivateRequest).postDataJSON()).toEqual({ active: true, reason: 'تم التحقق من السبب' });
  await expect(userRow.getByRole('button', { name: 'إيقاف' })).toBeVisible();
  await page.getByRole('button', { name: 'English' }).click();

  // The audit screen has both actions, with who did it and why.
  await page.locator('.admin-nav a', { hasText: 'Audit log' }).click();
  await expect(page.getByRole('heading', { name: 'Audit log' })).toBeVisible();
  // One entry per action, and the reason sits on the entry the action produced. Freezing also
  // freezes the accounts, which is its own recorded action, so the reason appears on both.
  const approvedEntry = page.locator('tbody tr', { hasText: 'Account application approved' })
    .filter({ hasText: APPROVAL_REASON });
  await expect(approvedEntry.first()).toBeVisible();
  const frozenEntry = page.locator('tbody tr', { hasText: 'Customer frozen' });
  await expect(frozenEntry).toHaveCount(1);
  await expect(frozenEntry).toContainText(FREEZE_REASON);
  await expect(page.locator('tbody tr', { hasText: 'Accounts frozen' }).first()).toBeVisible();
  const loanEntry = page.locator('tbody tr', { hasText: new RegExp('Approved loan ' + loanId + ' for \\d') });
  await expect(loanEntry).toHaveCount(1);
  await expect(loanEntry).toContainText('Loan approved');
  await expect(loanEntry).toContainText(LOAN_REASON);
  await shot(page, 'adm-05-audit');

  // The same rows in Arabic. The sentence is composed where it is read, so the audit trail is not
  // the one screen that stays English in an Arabic session.
  await page.getByRole('button', { name: 'العربية' }).click();
  await expect(page.locator('html')).toHaveAttribute('dir', 'rtl');
  await page.goto('/admin/audit');
  await expect(page.getByRole('heading', { name: 'سجل التدقيق' })).toBeVisible({ timeout: 30000 });
  await expect(page.locator('tbody tr').filter({ hasText: 'تسجيل الدخول من' }).first()).toBeVisible();
  await expect(page.getByText('Signed in from')).toHaveCount(0);
  const loanEntryArabic = page.locator('tbody tr',
    { hasText: new RegExp('الموافقة على القرض ' + loanId + ' بمبلغ \\d') });
  await expect(loanEntryArabic).toHaveCount(1);
  await expect(loanEntryArabic).toContainText('الموافقة على قرض');
  await expect(loanEntryArabic).toContainText(LOAN_REASON);
  await expect(page.locator('tbody tr', { hasText: /Approved loan \d+ for \d/ })).toHaveCount(0);
  await shot(page, 'adm-06-audit-arabic');
  await page.getByRole('button', { name: 'English' }).click();

  // A customer cannot reach the admin area at all.
  await page.getByRole('button', { name: 'Sign out' }).click();
  await signInCustomer(page, CUSTOMER.email, CUSTOMER.password);
  await page.goto('/loans');
  await expect(page.getByRole('heading', { name: 'Loans', exact: true })).toBeVisible();
  await expect(page.locator('.layout')).toHaveClass(/customer-loans/);
  const loanContent = page.locator('.content');
  await loanContent.evaluate(element => {
    const content = element as HTMLElement;
    const calculator = content.querySelectorAll('.panel')[1] as HTMLElement;
    content.scrollTop += calculator.getBoundingClientRect().top - content.getBoundingClientRect().top;
  });
  const loanHeaderBox = await page.locator('.topbar').boundingBox();
  const calculatorPanel = page.locator('.content .panel').nth(1);
  const amountLabel = calculatorPanel.locator('label').nth(0);
  const termLabel = calculatorPanel.locator('label').nth(1);
  await expect(amountLabel).toContainText('Loan amount');
  await expect(termLabel).toContainText('Term (months)');
  const amountLabelBox = await amountLabel.boundingBox();
  const termLabelBox = await termLabel.boundingBox();
  expect(amountLabelBox?.y).toBeGreaterThan(loanHeaderBox!.y + loanHeaderBox!.height);
  expect(termLabelBox?.y).toBeGreaterThan(loanHeaderBox!.y + loanHeaderBox!.height);
  await page.screenshot({ path: 'e2e/screenshots/customer-loan-calculator-scroll.png' });
  const customerLoanViews = page.getByRole('group', { name: 'Loan view' });
  await expect(customerLoanViews.getByRole('button', { name: 'My loans' })).toHaveAttribute('aria-pressed', 'true');
  await expect(page.locator('.panel').filter({ hasText: '12,000.00' })).toHaveCount(0);
  await customerLoanViews.getByRole('button', { name: 'Rejected applications' }).click();
  const customerRejectedLoan = page.locator('.panel').filter({ hasText: '12,000.00' });
  await expect(customerRejectedLoan).toContainText(LOAN_REJECTION_REASON);
  await customerRejectedLoan.scrollIntoViewIfNeeded();
  await page.screenshot({ path: 'e2e/screenshots/customer-rejected-loans.png' });
  await page.getByRole('button', { name: 'العربية' }).click();
  await expect(page.getByRole('heading', { name: 'القروض', exact: true })).toBeVisible();
  const arabicLoanViews = page.getByRole('group', { name: 'عرض القروض' });
  await arabicLoanViews.getByRole('button', { name: 'قروضي' }).click();
  const arabicContent = page.locator('.content');
  await arabicContent.evaluate(element => {
    const content = element as HTMLElement;
    const calculator = content.querySelectorAll('.panel')[1] as HTMLElement;
    content.scrollTop += calculator.getBoundingClientRect().top - content.getBoundingClientRect().top;
  });
  const arabicHeaderBox = await page.locator('.topbar').boundingBox();
  const arabicCalculatorPanel = page.locator('.content .panel').nth(1);
  const arabicAmountLabel = arabicCalculatorPanel.locator('label').nth(0);
  const arabicTermLabel = arabicCalculatorPanel.locator('label').nth(1);
  await expect(arabicAmountLabel).toContainText('مبلغ القرض');
  await expect(arabicTermLabel).toContainText('المدة (بالشهور)');
  const arabicAmountBox = await arabicAmountLabel.boundingBox();
  const arabicTermBox = await arabicTermLabel.boundingBox();
  expect(arabicAmountBox?.y).toBeGreaterThan(arabicHeaderBox!.y + arabicHeaderBox!.height);
  expect(arabicTermBox?.y).toBeGreaterThan(arabicHeaderBox!.y + arabicHeaderBox!.height);
  await page.screenshot({ path: 'e2e/screenshots/customer-loan-calculator-scroll-ar.png' });
  await arabicLoanViews.getByRole('button', { name: 'الطلبات المرفوضة' }).click();
  const arabicRejectedLoan = page.locator('.panel').filter({ hasText: '12,000.00' });
  await expect(arabicRejectedLoan).toContainText('سبب الرفض');
  await arabicRejectedLoan.scrollIntoViewIfNeeded();
  await page.screenshot({ path: 'e2e/screenshots/customer-rejected-loans-ar.png' });
  await page.goto('/admin');
  await expect(page).toHaveURL(/\/$/);
});
