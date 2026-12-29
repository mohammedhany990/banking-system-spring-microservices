import { test, expect, Page, request } from '@playwright/test';
import { registerAccount, verificationCodeFromMail } from './support/verification';

const RUN = Date.now().toString(36);
const BASE = process.env.BASE_URL || 'http://localhost:4200';
const PASSWORD = 'Verify!2345';

function newCustomer(prefix: string) {
  return { fullName: 'Verify Tester', email: `${prefix}${RUN}@example.com`, password: PASSWORD };
}

async function registerThroughThePage(page: Page, customer: { fullName: string; email: string; password: string }) {
  await page.goto('/register');
  await page.getByLabel('Full name').fill(customer.fullName);
  await page.getByLabel('Email').fill(customer.email);
  await page.getByLabel('Password', { exact: true }).fill(customer.password);
  await page.getByRole('button', { name: 'Create account' }).click();
  await expect(page.getByRole('heading', { name: 'Confirm your email' })).toBeVisible({ timeout: 60000 });
}

async function sessionToken(page: Page): Promise<string | null> {
  return page.evaluate(() => localStorage.getItem('accessToken'));
}

/** The mailbox still holds the first email, so a new code is the one that differs from it. */
async function codeDifferentFrom(email: string, previous: string, timeoutMs = 120000): Promise<string> {
  const deadline = Date.now() + timeoutMs;
  while (Date.now() < deadline) {
    const code = await verificationCodeFromMail(email, 10000);
    if (code !== previous) {
      return code;
    }
    await new Promise(r => setTimeout(r, 2000));
  }
  throw new Error('a second code never arrived for ' + email);
}

test('registration alone opens no session, and the emailed code is what opens one', async ({ page }) => {
  test.setTimeout(300000);
  const customer = newCustomer('otpflow');

  await registerThroughThePage(page, customer);
  const verifyUrl = page.url();

  expect(new URL(page.url()).pathname, 'the page after registering').toBe('/verify-email');
  expect(await sessionToken(page), 'a token issued by registering alone').toBeNull();

  await page.goto('/');
  await expect(page.getByRole('heading', { name: 'Welcome back' })).toBeVisible({ timeout: 30000 });
  expect(new URL(page.url()).pathname, 'the dashboard let an unconfirmed account in').toBe('/login');
  expect(await sessionToken(page), 'a token after asking for the dashboard').toBeNull();

  await page.goto(verifyUrl);
  await expect(page.getByRole('heading', { name: 'Confirm your email' })).toBeVisible();

  await page.getByLabel('Six-digit code').fill('000000');
  await page.getByRole('button', { name: 'Confirm and open my account' }).click();
  await expect(page.locator('app-notice .notice.error'))
    .toContainText('That code is not correct', { timeout: 30000 });
  expect(await sessionToken(page), 'a token after a wrong code').toBeNull();

  const firstCode = await verificationCodeFromMail(customer.email);

  const resend = page.locator('#resend-code');
  await expect(resend).toBeEnabled({ timeout: 180000 });
  await resend.click();
  await expect(page.locator('app-notice .notice.success')).toContainText('A new code is on its way');

  await page.getByLabel('Six-digit code').fill(firstCode);
  await page.getByRole('button', { name: 'Confirm and open my account' }).click();
  await expect(page.locator('app-notice .notice.error'))
    .toContainText('That code is not correct', { timeout: 30000 });
  expect(await sessionToken(page), 'a token after the replaced code').toBeNull();

  const secondCode = await codeDifferentFrom(customer.email, firstCode);
  expect(secondCode, 'the new code is a different code').not.toBe(firstCode);
  await page.getByLabel('Six-digit code').fill(secondCode);
  await page.getByRole('button', { name: 'Confirm and open my account' }).click();

  await expect(page.locator('.layout')).toBeVisible({ timeout: 60000 });
  expect(new URL(page.url()).pathname, 'where a confirmed account lands').toBe('/');
  expect(await sessionToken(page), 'the token the confirmed code issued').toBeTruthy();
});

const VIEWPORTS = {
  desktop: { width: 1280, height: 800 },
  phone: { width: 390, height: 844 },
};

const COMBINATIONS = [
  { language: 'en', theme: 'light', device: 'desktop' },
  { language: 'en', theme: 'dark', device: 'desktop' },
  { language: 'ar', theme: 'light', device: 'desktop' },
  { language: 'ar', theme: 'dark', device: 'desktop' },
  { language: 'en', theme: 'light', device: 'phone' },
  { language: 'en', theme: 'dark', device: 'phone' },
  { language: 'ar', theme: 'light', device: 'phone' },
  { language: 'ar', theme: 'dark', device: 'phone' },
] as const;

for (const combination of COMBINATIONS) {
  test(`the code step, a wrong code and the session it opens: ${combination.language} ${combination.theme} ${combination.device}`,
    async ({ page }) => {
      test.setTimeout(180000);
      const customer = newCustomer(`otp${combination.language}${combination.theme}${combination.device}`);
      const api = await request.newContext({ baseURL: BASE });
      let code: string;
      try {
        await registerAccount(api, customer, combination.language);
        code = await verificationCodeFromMail(customer.email, 60000);
      } finally {
        await api.dispose();
      }

      await page.addInitScript(([theme, language]) => {
        localStorage.setItem('hb-theme', theme);
        localStorage.setItem('lang', language);
      }, [combination.theme, combination.language]);
      await page.setViewportSize(VIEWPORTS[combination.device]);
      await page.goto('/verify-email?email=' + encodeURIComponent(customer.email) + '&wait=0');
      await expect(page.locator('input[name="code"]')).toBeVisible({ timeout: 30000 });
      await expect(page.locator('html')).toHaveAttribute('data-theme', combination.theme);
      await expect(page.locator('html')).toHaveAttribute('lang', combination.language);

      const suffix = `${combination.language}-${combination.theme}-${combination.device}`;
      await page.screenshot({ path: `e2e/screenshots/otp-01-code-${suffix}.png`, fullPage: true });

      await page.locator('input[name="code"]').fill('111111');
      await page.locator('form button[type="submit"]').click();
      await expect(page.locator('app-notice .notice.error')).toBeVisible({ timeout: 30000 });
      await page.screenshot({ path: `e2e/screenshots/otp-02-wrong-code-${suffix}.png`, fullPage: true });

      await page.locator('input[name="code"]').fill(code);
      await page.locator('form button[type="submit"]').click();
      await expect(page.locator('.layout')).toBeVisible({ timeout: 60000 });
      expect(await sessionToken(page), 'the token the confirmed code issued').toBeTruthy();
      // The session's own page, once it has read the account: a picture of a skeleton proves nothing.
      await expect(page.locator('.stat-value').first()).toBeVisible({ timeout: 60000 });
      await page.screenshot({ path: `e2e/screenshots/otp-03-session-${suffix}.png`, fullPage: true });
    });
}
