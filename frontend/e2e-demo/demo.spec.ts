import { test, expect, Page } from '@playwright/test';

const DEMO = {
  email: process.env.DEMO_EMAIL || 'nour.hassan@hanybank.example',
  password: process.env.DEMO_PASSWORD || 'Demo!Pass123',
};
const ADMIN = {
  email: process.env.ADMIN_EMAIL || 'admin@admin.com',
  password: process.env.ADMIN_PASSWORD || '12345678',
};

async function shot(page: Page, name: string) {
  await page.waitForLoadState('networkidle').catch(() => undefined);
  await page.waitForTimeout(900);
  await page.screenshot({ path: `e2e-demo/screenshots/${name}.png`, fullPage: true });
}

async function signInCustomer(page: Page) {
  await page.goto('/login');
  await page.getByLabel('Email').fill(DEMO.email);
  await page.getByLabel('Password', { exact: true }).fill(DEMO.password);
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page.getByRole('heading', { name: /Good to see you/ })).toBeVisible({ timeout: 60000 });
}

async function signInOperator(page: Page) {
  await page.goto('/admin/login');
  await page.getByLabel('Email').fill(ADMIN.email);
  await page.getByLabel('Password', { exact: true }).fill(ADMIN.password);
  await page.getByRole('button', { name: 'Sign in to operations' }).click();
  await expect(page.getByRole('heading', { name: 'Administration' })).toBeVisible({ timeout: 60000 });
}

test('the demo customer sees a bank that has been running for months', async ({ page }) => {
  await signInCustomer(page);
  await expect(page.getByText('Total balance')).toBeVisible();
  await shot(page, 'demo-01-dashboard');

  await page.getByRole('button', { name: 'العربية' }).click();
  await shot(page, 'demo-02-dashboard-ar');
  await page.getByRole('button', { name: 'English' }).click();

  await page.goto('/accounts');
  await expect(page.getByRole('heading', { name: /Accounts|Your accounts/ })).toBeVisible();
  await shot(page, 'demo-03-accounts');

  await page.goto('/accounts/1/statement');
  await page.waitForTimeout(1500);
  await shot(page, 'demo-04-statement');

  await page.goto('/cards');
  await page.waitForTimeout(1200);
  await shot(page, 'demo-05-cards');

  await page.goto('/loans');
  await page.waitForTimeout(1200);
  await shot(page, 'demo-06-loans');

  await page.goto('/notifications');
  await page.waitForTimeout(1200);
  await shot(page, 'demo-07-notifications');
});

test('the operations desk has work waiting', async ({ page }) => {
  await signInOperator(page);
  await shot(page, 'demo-08-operations-overview');

  await page.goto('/admin/requests');
  await page.waitForTimeout(1500);
  await shot(page, 'demo-09-operations-requests');

  await page.goto('/admin/loans');
  await page.waitForTimeout(1500);
  await shot(page, 'demo-10-operations-loans');

  await page.goto('/admin/audit');
  await page.waitForTimeout(1500);
  await shot(page, 'demo-11-operations-audit');
});
