import { test, expect } from '@playwright/test';
import { verificationCodeFromMail } from './support/verification';

const appApi = '**/user-service/api/v1/auth';

async function capture(page: import('@playwright/test').Page, testInfo: import('@playwright/test').TestInfo, name: string) {
  await page.screenshot({ path: testInfo.outputPath(`${name}.png`), fullPage: true });
}

test('forgot password is usable in English and Arabic before sign-in', async ({ page }, testInfo) => {
  await page.route(`${appApi}/forgot-password`, route => route.fulfill({
    status: 202,
    contentType: 'application/json',
    body: JSON.stringify({ success: true, code: 'OK', message: 'If an account with that email exists, a reset code has been sent.' })
  }));
  await page.route(`${appApi}/reset-password`, route => route.fulfill({
    status: 400,
    contentType: 'application/json',
    body: JSON.stringify({ success: false, code: 'PASSWORD_RESET_CODE_INVALID', message: 'That code is invalid or expired. Request a new one.' })
  }));

  await page.goto('/login');
  await expect(page.getByRole('link', { name: 'Forgot password?' })).toBeVisible();
  await page.getByRole('link', { name: 'Forgot password?' }).click();
  await expect(page).toHaveURL(/\/forgot-password$/);
  await expect(page.getByRole('heading', { name: 'Reset your password' })).toBeVisible();
  await capture(page, testInfo, 'forgot-password-request-en');

  await page.getByRole('button', { name: 'العربية' }).click();
  await expect(page.locator('html')).toHaveAttribute('lang', 'ar');
  await expect(page.locator('html')).toHaveAttribute('dir', 'rtl');
  await expect(page.getByRole('heading', { name: 'إعادة تعيين كلمة المرور' })).toBeVisible();
  await capture(page, testInfo, 'forgot-password-request-ar');

  await page.getByLabel('البريد الإلكتروني').fill('customer@example.com');
  await page.getByRole('button', { name: 'إرسال رمز إعادة التعيين' }).click();
  await expect(page.getByText(/إذا كان هناك حساب بهذا البريد/)).toBeVisible();
  await capture(page, testInfo, 'forgot-password-code-ar');
  await page.getByRole('button', { name: 'English' }).click();
  await expect(page.locator('html')).toHaveAttribute('dir', 'ltr');
  await capture(page, testInfo, 'forgot-password-code-en');
  await page.getByRole('button', { name: 'العربية' }).click();
  await expect(page.locator('html')).toHaveAttribute('dir', 'rtl');

  await page.getByLabel('رمز إعادة التعيين المكوّن من 6 أرقام').fill('123456');
  await page.getByLabel('كلمة المرور الجديدة', { exact: true }).fill('Banking!234');
  await page.getByLabel('تأكيد كلمة المرور الجديدة').fill('Banking!234');
  await page.getByRole('button', { name: 'إعادة تعيين كلمة المرور' }).click();
  await expect(page.getByText(/الرمز غير صحيح أو انتهت صلاحيته/)).toBeVisible();
  await capture(page, testInfo, 'forgot-password-invalid-code-ar');

  await page.route(`${appApi}/reset-password`, route => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: JSON.stringify({ success: true, code: 'OK', message: 'Password reset successfully.' })
  }));
  await page.getByRole('button', { name: 'إعادة تعيين كلمة المرور' }).click();
  await expect(page.getByRole('heading', { name: /تمت إعادة تعيين كلمة المرور/ })).toBeVisible();
  await capture(page, testInfo, 'forgot-password-complete-ar');

  await page.getByRole('button', { name: 'English' }).click();
  await expect(page.locator('html')).toHaveAttribute('lang', 'en');
  await expect(page.locator('html')).toHaveAttribute('dir', 'ltr');
  await capture(page, testInfo, 'forgot-password-complete-en');
});

test('an email longer than thirty characters can open an account and sign in with it', async ({ page }, testInfo) => {
  // The owner's own address is 31 characters. A length limit that survived on the email field
  // would refuse him while every short address in the suite kept passing.
  const RUN = Date.now().toString(36);
  const email = `long.address.check.${RUN}@example-bank-domain.com`;
  const password = 'LongAddress!234';
  expect(email.length).toBeGreaterThan(30);

  await page.goto('/register');
  await page.getByLabel('Full name').fill('Long Address');
  await page.getByLabel('Email').fill(email);
  await page.getByLabel('Password', { exact: true }).fill(password);
  await capture(page, testInfo, 'long-email-register');
  await page.getByRole('button', { name: 'Create account' }).click();
  // The account is created waiting for its address; the code from the email is what opens it.
  await expect(page.getByRole('heading', { name: 'Confirm your email' })).toBeVisible({ timeout: 60000 });
  await page.getByLabel('Six-digit code').fill(await verificationCodeFromMail(email));
  await page.getByRole('button', { name: 'Confirm and open my account' }).click();
  await expect(page.getByRole('heading', { name: /Good to see you/ })).toBeVisible({ timeout: 60000 });

  await page.getByRole('button', { name: 'Sign out' }).click();
  await expect(page.getByRole('heading', { name: 'Welcome back' })).toBeVisible();
  await page.getByLabel('Email').fill(email);
  await page.getByLabel('Password', { exact: true }).fill(password);
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page.getByRole('heading', { name: /Good to see you/ })).toBeVisible({ timeout: 60000 });
});
