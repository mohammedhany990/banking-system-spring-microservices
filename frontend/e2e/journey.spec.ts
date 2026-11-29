import { test, expect, Page, request } from '@playwright/test';
import crypto from 'crypto';

const RUN = Date.now().toString(36);
const USER = {
  fullName: 'Journey Tester',
  username: `journey${RUN}`,
  email: `journey${RUN}@example.com`,
  password: 'Journey!234',
};

function base32ToBuffer(input: string): Buffer {
  const alphabet = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ234567';
  const clean = input.replace(/=+$/, '').toUpperCase();
  let bits = 0;
  let value = 0;
  const out: number[] = [];
  for (const ch of clean) {
    value = (value << 5) | alphabet.indexOf(ch);
    bits += 5;
    if (bits >= 8) {
      out.push((value >>> (bits - 8)) & 0xff);
      bits -= 8;
    }
  }
  return Buffer.from(out);
}

function totpCode(secret: string): string {
  const key = base32ToBuffer(secret);
  const counter = Math.floor(Date.now() / 1000 / 30);
  const buf = Buffer.alloc(8);
  buf.writeBigUInt64BE(BigInt(counter));
  const hmac = crypto.createHmac('sha1', key).update(buf).digest();
  const offset = hmac[hmac.length - 1] & 0x0f;
  const code = ((hmac[offset] & 0x7f) << 24 | hmac[offset + 1] << 16 | hmac[offset + 2] << 8 | hmac[offset + 3]) % 1000000;
  return code.toString().padStart(6, '0');
}

async function shot(page: Page, name: string) {
  await page.screenshot({ path: `e2e/screenshots/${name}.png`, fullPage: true });
}

async function expectNoHorizontalScroll(page: Page) {
  const overflow = await page.evaluate(() =>
    document.documentElement.scrollWidth - document.documentElement.clientWidth);
  expect(overflow).toBeLessThanOrEqual(1);
}

test.beforeAll(async () => {
  const ctx = await request.newContext();
  const base = process.env.BASE_URL || 'http://localhost:4200';
  let up = false;
  for (let i = 0; i < 60; i++) {
    try {
      const res = await ctx.post(`${base}/user-service/api/v1/auth/register`, {
        data: { fullName: 'Probe', username: `probe${RUN}`, email: `probe${RUN}@example.com`, password: 'Probe!2345' },
        timeout: 10000,
      });
      if ([200, 201, 400, 409].includes(res.status())) { up = true; break; }
    } catch { /* stack still starting */ }
    await new Promise(r => setTimeout(r, 10000));
  }
  if (!up) { throw new Error('Stack did not come up in time'); }
});

test('complete banking journey', async ({ page }) => {
  // 1. Register and land on the dashboard
  await page.goto('/register');
  await page.getByLabel('Full name').fill(USER.fullName);
  await page.getByLabel('Username').fill(USER.username);
  await page.getByLabel('Email').fill(USER.email);
  await page.getByLabel('Password', { exact: true }).fill(USER.password);
  await shot(page, '01-register');
  await page.getByRole('button', { name: 'Create account' }).click();
  await expect(page.getByRole('heading', { name: /Good to see you/ })).toBeVisible({ timeout: 60000 });
  await shot(page, '02-dashboard');

  // 2. Open two accounts
  await page.goto('/accounts');
  await page.getByRole('button', { name: 'Submit' }).click();
  await expect(page.getByText('Account opened successfully.')).toBeVisible();
  await page.getByLabel('Type').selectOption('CURRENT');
  await page.getByRole('button', { name: 'Submit' }).click();
  await expect(page.locator('.acct-link')).toHaveCount(2);
  const secondAcctText = await page.locator('.acct-link').nth(1).innerText();
  const secondAcctNumber = secondAcctText.split('·')[1].trim();
  await shot(page, '03-accounts');

  // 3. Deposit into the first account
  await page.goto('/transfer');
  await page.getByRole('button', { name: 'Deposit' }).click();
  await page.getByLabel('Amount').fill('500');
  await page.getByLabel('Description').fill('Initial deposit');
  await page.getByRole('button', { name: 'Submit' }).click();
  await expect(page.getByText('Done.')).toBeVisible();
  await shot(page, '04-deposit');

  // 4. Save a beneficiary and transfer to it
  await page.getByLabel('Nickname').fill('My current account');
  await page.getByLabel('Account number').fill(secondAcctNumber);
  await page.getByRole('button', { name: 'Save beneficiary' }).click();
  await expect(page.getByText('Beneficiary saved.')).toBeVisible();
  await page.getByRole('button', { name: 'Send money' }).click();
  await page.getByLabel('To').selectOption({ label: `My current account · ${secondAcctNumber}` });
  await page.getByLabel('Amount').fill('100');
  await page.getByLabel('Description').fill('Move to current');
  await page.getByRole('button', { name: 'Submit' }).click();
  await expect(page.getByText('Transfer completed.')).toBeVisible();
  await shot(page, '05-transfer');

  // 5. Statement: history visible and CSV downloads
  await page.goto('/accounts');
  await page.locator('.acct-link').first().click();
  await expect(page.getByRole('heading', { name: /SAVINGS/ })).toBeVisible();
  await expect(page.locator('.table tbody tr').first()).toBeVisible();
  await shot(page, '06-account-history');
  const [download] = await Promise.all([
    page.waitForEvent('download'),
    page.getByRole('button', { name: 'Download CSV' }).click(),
  ]);
  expect(download.suggestedFilename()).toContain('statement-');

  // 6. Cards: issue and freeze
  await page.goto('/cards');
  await page.getByRole('button', { name: 'Submit' }).click();
  await expect(page.getByText('Card issued.')).toBeVisible();
  await expect(page.locator('.bank-card').first()).toBeVisible();
  await page.getByRole('button', { name: 'Freeze' }).first().click();
  await expect(page.locator('.bank-card .badge', { hasText: 'FROZEN' }).first()).toBeVisible();
  await shot(page, '07-cards-frozen');

  // 7. Loans: calculator and application
  await page.goto('/loans');
  await page.getByRole('button', { name: 'Calculate' }).click();
  await expect(page.getByText('Monthly payment')).toBeVisible();
  const applyPanel = page.locator('.panel', { hasText: 'Apply for a loan' });
  await applyPanel.getByLabel('Loan amount').fill('5000');
  await applyPanel.getByLabel('Term (months)').fill('12');
  await applyPanel.getByLabel(/Interest rate/).fill('12');
  await applyPanel.getByRole('button', { name: 'Submit' }).click();
  await expect(page.getByText('Application submitted. The bank will review it.')).toBeVisible();
  await shot(page, '08-loans');

  // 8. Notifications
  await page.goto('/notifications');
  await expect(page.getByRole('heading', { name: 'Notifications' })).toBeVisible();
  for (let i = 0; i < 12 && (await page.locator('.panel.notif').count()) === 0; i++) {
    await page.waitForTimeout(5000);
    await page.reload();
  }
  await expect(page.locator('.panel.notif').first()).toBeVisible();
  await shot(page, '09-notifications');

  // 9. Two-factor setup with a real TOTP code
  await page.goto('/settings');
  await page.getByRole('button', { name: 'Set up 2FA' }).click();
  await expect(page.locator('img.qr')).toBeVisible();
  const secret = (await page.locator('.small-text').first().innerText()).trim();
  expect(secret.length).toBeGreaterThan(10);
  await shot(page, '10-2fa-setup');
  await page.getByLabel('6-digit code').fill(totpCode(secret));
  await page.getByRole('button', { name: 'Enable' }).click();
  await expect(page.getByText('Two-factor authentication enabled.')).toBeVisible();

  // 10. Logout and log back in through the TOTP challenge
  await page.getByRole('button', { name: 'Sign out' }).click();
  await expect(page.getByRole('heading', { name: 'Welcome back' })).toBeVisible();
  await page.getByLabel('Username').fill(USER.username);
  await page.getByLabel('Password', { exact: true }).fill(USER.password);
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page.getByLabel('Authenticator code')).toBeVisible();
  await shot(page, '11-login-totp');
  await page.getByLabel('Authenticator code').fill(totpCode(secret));
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page.getByRole('heading', { name: /Good to see you/ })).toBeVisible({ timeout: 60000 });

  // 11. Arabic / RTL
  await page.getByRole('button', { name: 'العربية' }).click();
  await expect(page.locator('html')).toHaveAttribute('dir', 'rtl');
  await shot(page, '12-arabic-rtl');
  await expectNoHorizontalScroll(page);
  await page.getByRole('button', { name: 'English' }).click();
  await expect(page.locator('html')).toHaveAttribute('dir', 'ltr');

  // 12. Viewport sweep: tablet and phone must not scroll horizontally
  for (const vp of [{ width: 768, height: 1024 }, { width: 375, height: 667 }]) {
    await page.setViewportSize(vp);
    await page.goto('/');
    await expect(page.getByRole('heading', { name: /Good to see you/ })).toBeVisible();
    await expectNoHorizontalScroll(page);
    await page.goto('/transfer');
    await expectNoHorizontalScroll(page);
  }
  await page.setViewportSize({ width: 375, height: 667 });
  await page.goto('/');
  await shot(page, '13-mobile-dashboard');
});
