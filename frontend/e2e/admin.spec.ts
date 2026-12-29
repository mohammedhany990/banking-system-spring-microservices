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

  const requested = await api.post('/account-service/api/v1/accounts/requests', {
    data: { customerId, accountType: 'SAVINGS', balance: 0, active: true },
    headers: { Authorization: `Bearer ${customerToken}` },
  });
  expect(requested.ok()).toBeTruthy();
  const pendingAccount = (await requested.json()).data;
  expect(pendingAccount.openingStatus).toBe('PENDING_REVIEW');
  expect(pendingAccount.active).toBe(false);

  // Ask the queue directly first: if the admin API itself refuses or fails, the message below
  // carries the status and the body, so a red run names the cause instead of showing an empty page.
  const adminSignIn = await api.post('/user-service/api/v1/auth/login', {
    data: { email: ADMIN.email, password: ADMIN.password, clientTimeZone: 'Africa/Cairo' },
  });
  expect(adminSignIn.ok(), 'admin sign-in: ' + (await adminSignIn.text())).toBeTruthy();
  const adminToken = (await adminSignIn.json()).data.accessToken;
  // And what the account service holds at that moment: if the request is not waiting for review
  // there, an empty queue is the truth and the fault is upstream of the admin area.
  const beforeQueue = await api.get(`/account-service/api/v1/accounts/customer/${customerId}`, {
    headers: { Authorization: `Bearer ${customerToken}` },
  });
  const beforeQueueBody = await beforeQueue.text();
  expect(beforeQueue.status(), 'account before the queue: ' + beforeQueueBody).toBe(200);
  expect(beforeQueueBody, 'account before the queue: ' + beforeQueueBody).toContain('PENDING_REVIEW');

  const queue = await api.get('/admin-service/api/v1/admin/account-requests', {
    headers: { Authorization: `Bearer ${adminToken}` },
  });
  const queueBody = await queue.text();
  expect(queue.status(), 'admin queue answered ' + queue.status() + ': ' + queueBody).toBe(200);
  expect(queueBody, 'admin queue body: ' + queueBody).toContain('PENDING_REVIEW');

  await signInOperator(page, ADMIN.email, ADMIN.password);

  // The admin area has its own frame and its own navigation.
  await page.goto('/admin');
  await expect(page.getByRole('heading', { name: 'Administration' })).toBeVisible();
  await expect(page.locator('.admin-nav a', { hasText: 'Customers' })).toBeVisible();
  await shot(page, 'adm-01-overview');

  // The queue, and a decision with a reason the customer is told.
  await page.locator('.admin-nav a', { hasText: 'Account requests' }).click();
  await expect(page.getByRole('heading', { name: 'Account opening requests' })).toBeVisible();
  // The CI stack is fresh, so this request is the only one in the queue.
  const queueRow = page.locator('.request').first();
  await expect(queueRow).toBeVisible();
  await expect(queueRow).toContainText(/savings/i);
  await queueRow.getByPlaceholder('Say why, in a sentence').fill(APPROVAL_REASON);
  await queueRow.getByRole('button', { name: 'Approve' }).click();
  await expect(page.getByText('Approved.')).toBeVisible({ timeout: 30000 });
  await expect(page.getByText('No requests waiting.')).toBeVisible();
  await shot(page, 'adm-02-requests-approved');

  // The account the customer asked for is now open and usable.
  const accounts = await api.get(`/account-service/api/v1/accounts/customer/${customerId}`, {
    headers: { Authorization: `Bearer ${customerToken}` },
  });
  const approved = (await accounts.json()).data.find((a: { id: number }) => a.id === pendingAccount.id);
  expect(approved.openingStatus).toBe('OPEN');
  expect(approved.active).toBe(true);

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

  // The audit screen has both actions, with who did it and why.
  await page.locator('.admin-nav a', { hasText: 'Audit log' }).click();
  await expect(page.getByRole('heading', { name: 'Audit log' })).toBeVisible();
  // One entry per action, and the reason sits on the entry the action produced. Freezing also
  // freezes the accounts, which is its own recorded action, so the reason appears on both.
  const approvedEntry = page.locator('tbody tr', { hasText: 'Account opening approved' });
  await expect(approvedEntry).toHaveCount(1);
  await expect(approvedEntry).toContainText(APPROVAL_REASON);
  const frozenEntry = page.locator('tbody tr', { hasText: 'Customer frozen' });
  await expect(frozenEntry).toHaveCount(1);
  await expect(frozenEntry).toContainText(FREEZE_REASON);
  await expect(page.locator('tbody tr', { hasText: 'Accounts frozen' }).first()).toBeVisible();
  await shot(page, 'adm-05-audit');

  // The same rows in Arabic. The sentence is composed where it is read, so the audit trail is not
  // the one screen that stays English in an Arabic session.
  await page.getByRole('button', { name: 'العربية' }).click();
  await expect(page.locator('html')).toHaveAttribute('dir', 'rtl');
  await page.goto('/admin/audit');
  await expect(page.getByRole('heading', { name: 'سجل التدقيق' })).toBeVisible({ timeout: 30000 });
  await expect(page.locator('tbody tr').filter({ hasText: 'تسجيل الدخول من' }).first()).toBeVisible();
  await expect(page.getByText('Signed in from')).toHaveCount(0);
  await shot(page, 'adm-06-audit-arabic');
  await page.getByRole('button', { name: 'English' }).click();

  // A customer cannot reach the admin area at all.
  await page.getByRole('button', { name: 'Sign out' }).click();
  await signInCustomer(page, CUSTOMER.email, CUSTOMER.password);
  await page.goto('/admin');
  await expect(page).toHaveURL(/\/$/);
});
