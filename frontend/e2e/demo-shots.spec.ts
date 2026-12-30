import { test, expect, Page, APIRequestContext, request } from '@playwright/test';

const DEMO = { email: 'ahmed.hassan@example.com', password: 'Passw0rd!123' };
const OPERATOR = { email: 'admin@admin.com', password: process.env.ADMIN_PASSWORD || '12345678' };

async function signInCustomer(page: Page) {
  await page.goto('/login');
  await page.getByLabel('Email').fill(DEMO.email);
  await page.getByLabel('Password', { exact: true }).fill(DEMO.password);
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page.getByRole('heading', { name: /Good to see you/ })).toBeVisible({ timeout: 60000 });
}

async function apiAs(page: Page): Promise<APIRequestContext> {
  const base = process.env.BASE_URL || 'http://localhost:4200';
  const token = await page.evaluate(() => localStorage.getItem('accessToken'));
  return request.newContext({ baseURL: base, extraHTTPHeaders: { Authorization: 'Bearer ' + token } });
}

async function signInOperator(page: Page) {
  await page.goto('/admin/login');
  await page.getByLabel('Email').fill(OPERATOR.email);
  await page.getByLabel('Password', { exact: true }).fill(OPERATOR.password);
  await page.getByRole('button', { name: 'Sign in to operations' }).click();
  await expect(page.getByRole('heading', { name: 'Administration' })).toBeVisible({ timeout: 60000 });
}

async function settle(page: Page) {
  await page.waitForLoadState('networkidle');
  await expect(page.locator('h1').first()).toBeVisible();
}

test.describe('the demo bank on screen', () => {
  test.skip(!process.env.DEMO_SHOTS, 'the demo screenshots are taken only when the demo data is in place');

  test('the screens a recruiter opens first', async ({ page }) => {
    await signInCustomer(page);
    await settle(page);
    await page.screenshot({ path: 'e2e/screenshots/demo-1-dashboard.png', fullPage: true });

    const api = await apiAs(page);
    const customerId = await page.evaluate(() => localStorage.getItem('customerId'));
    const accounts = (await (await api.get('/account-service/api/v1/accounts/customer/' + customerId)).json()).data;
    const salary = accounts.find((account: { accountType: string }) => account.accountType === 'CURRENT');
    await api.dispose();
    expect(salary, 'the demo customer has no salary account').toBeTruthy();

    await page.goto('/accounts/' + salary.id + '/statement');
    await settle(page);
    await expect(page.locator('.table tbody tr').first()).toBeVisible({ timeout: 30000 });
    await page.screenshot({ path: 'e2e/screenshots/demo-2-statement.png', fullPage: true });

    await page.goto('/cards');
    await settle(page);
    await page.screenshot({ path: 'e2e/screenshots/demo-3-cards.png', fullPage: true });

    await page.goto('/');
    await settle(page);
    await page.getByRole('button', { name: 'Sign out' }).click();
    await signInOperator(page);
    await settle(page);
    await page.screenshot({ path: 'e2e/screenshots/demo-4-operations.png', fullPage: true });

    await page.goto('/admin/loans');
    await settle(page);
    await page.screenshot({ path: 'e2e/screenshots/demo-5-loans.png', fullPage: true });

    await page.goto('/admin/customers');
    await settle(page);
    await page.screenshot({ path: 'e2e/screenshots/demo-6-customers.png', fullPage: true });
  });
});
