import { test, expect, Page, request } from '@playwright/test';
import { verifyEmailAddress } from './support/verification';

/**
 * Stage 5 in a real browser: where the customer is signed in, what was attempted, and what
 * changing the password does to the other devices.
 *
 * The second device is real: it signs in through the API with its own user agent, so the session
 * list has two entries and ending one can be seen to remove it.
 */
const RUN = Date.now().toString(36);
const USER = {
  fullName: 'Security Tester',
  email: `sec${RUN}@example.com`,
  password: 'Security!234',
};
const NEW_PASSWORD = 'Security!2345';
const SECOND_DEVICE = 'Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126 Mobile Safari/537.36';

async function shot(page: Page, name: string) {
  await page.screenshot({ path: `e2e/screenshots/${name}.png`, fullPage: true });
}

test('security: devices, attempts, and a password change', async ({ page }) => {
  const base = process.env.BASE_URL || 'http://localhost:4200';
  const api = await request.newContext({ baseURL: base });

  // A customer with two sessions: this browser, and a phone that signed in through the API.
  const registered = await api.post('/user-service/api/v1/auth/register', {
    data: { fullName: USER.fullName, email: USER.email, password: USER.password },
  });
  expect(registered.ok()).toBeTruthy();
  const confirmed = await verifyEmailAddress(api, USER.email);
  // Signing out needs the token the confirmation issued: the gateway does not open logout.
  await api.post('/user-service/api/v1/auth/logout', {
    headers: { Authorization: 'Bearer ' + confirmed.accessToken },
    data: { refreshToken: confirmed.refreshToken },
  });

  const phoneSignIn = await api.post('/user-service/api/v1/auth/login', {
    data: { email: USER.email, password: USER.password, clientTimeZone: 'Africa/Cairo' },
    headers: { 'User-Agent': SECOND_DEVICE },
  });
  expect(phoneSignIn.ok()).toBeTruthy();
  const phoneTokens = await phoneSignIn.json();

  await page.goto('/login');
  await page.getByLabel('Email').fill(USER.email);
  await page.getByLabel('Password', { exact: true }).fill(USER.password);
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page.getByRole('heading', { name: /Good to see you/ })).toBeVisible({ timeout: 60000 });

  await page.goto('/settings');
  await expect(page.getByRole('heading', { name: 'Where you are signed in' })).toBeVisible();
  // Two devices: the phone that signed in through the API, and this browser.
  await expect(page.locator('table.sessions tbody tr')).toHaveCount(2);
  await expect(page.locator('table.sessions').getByText('Chrome on Android')).toBeVisible();
  await expect(page.locator('table.sessions').getByText('Cairo')).toBeVisible();
  await expect(page.locator('.badge', { hasText: 'This device' })).toHaveCount(1);
  await shot(page, 'sec-01-devices');

  // The sign-in history lists the sign-ins that just happened.
  const history = page.locator('table.attempts');
  await expect(history.locator('tbody tr').first()).toBeVisible();
  await expect(history.getByText('Signed in').first()).toBeVisible();
  await shot(page, 'sec-02-signin-history');

  // End the phone's session and watch it leave the list, and its token stop working.
  const phoneRow = page.locator('table.sessions tbody tr', { hasText: 'Chrome on Android' });
  await phoneRow.getByRole('button', { name: 'Sign out' }).click();
  await expect(page.locator('table.sessions tbody tr')).toHaveCount(1);

  const afterEnding = await api.post('/user-service/api/v1/auth/refresh', {
    data: { refreshToken: phoneTokens.data.refreshToken },
  });
  expect(afterEnding.status()).toBe(401);

  // A password change needs the confirmation field, and it takes the other sessions with it.
  const settings = page.locator('.panel', { hasText: 'Change password' });
  await settings.getByLabel('Current password').fill(USER.password);
  await settings.getByLabel('New password', { exact: true }).fill(NEW_PASSWORD);
  await settings.getByLabel('Repeat the new password').fill('SomethingElse!234');
  await settings.getByRole('button', { name: 'Submit' }).click();
  await expect(settings.getByText('The two passwords do not match.')).toBeVisible();

  await settings.getByLabel('Repeat the new password').fill(NEW_PASSWORD);
  await settings.getByRole('button', { name: 'Submit' }).click();
  await expect(settings.getByText('Password changed.')).toBeVisible({ timeout: 30000 });
  await shot(page, 'sec-03-password-changed');

  // The new password works and the old one does not.
  const oldPassword = await api.post('/user-service/api/v1/auth/login', {
    data: { email: USER.email, password: USER.password },
  });
  expect(oldPassword.status()).toBe(401);
  const newPassword = await api.post('/user-service/api/v1/auth/login', {
    data: { email: USER.email, password: NEW_PASSWORD },
  });
  expect(newPassword.ok()).toBeTruthy();
});
