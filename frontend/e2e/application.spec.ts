import { test, expect, request } from '@playwright/test';
import { verifyEmailAddress } from './support/verification';

const RUN = Date.now().toString(36);
const ADMIN = { email: 'admin@admin.com', password: process.env.ADMIN_PASSWORD || '12345678' };
const PASSWORD = 'Apply!2345';
const BIRTH_DATE = '1992-03-14';

const COMBOS = [
  { name: 'en-light-desktop', lang: 'en', theme: 'light', width: 1280, height: 900 },
  { name: 'en-dark-desktop', lang: 'en', theme: 'dark', width: 1280, height: 900 },
  { name: 'ar-light-phone', lang: 'ar', theme: 'light', width: 390, height: 844 },
  { name: 'ar-dark-phone', lang: 'ar', theme: 'dark', width: 390, height: 844 },
];

function nationalId(serial: number): string {
  const four = String(serial).padStart(4, '0').slice(-4);
  return `2${BIRTH_DATE.slice(2, 4)}${BIRTH_DATE.slice(5, 7)}${BIRTH_DATE.slice(8, 10)}01${four}${serial % 10}`;
}

test('an application from the form to the opened account, in both languages and both themes', async ({ browser }) => {
  test.setTimeout(420000);
  const api = await request.newContext({ baseURL: process.env.BASE_URL || 'http://localhost:4200' });

  const adminSignIn = await api.post('/user-service/api/v1/auth/login', { data: ADMIN });
  expect(adminSignIn.ok(), 'administrator sign-in: ' + (await adminSignIn.text())).toBeTruthy();
  const adminSession = (await adminSignIn.json()).data;
  const adminToken: string = adminSession.accessToken;
  const operatorSession = {
    accessToken: adminSession.accessToken,
    refreshToken: adminSession.refreshToken,
    username: adminSession.username,
  };

  for (const combo of COMBOS) {
    const email = `apply${RUN}${combo.lang}${combo.theme}@example.com`;
    const registered = await api.post('/user-service/api/v1/auth/register',
      { data: { fullName: 'Mona Adel', email, password: PASSWORD } });
    expect(registered.ok(), 'registration: ' + (await registered.text())).toBeTruthy();

    const session = await verifyEmailAddress(api, email);
    const customerId = (await registered.json()).data.customerId as number;

    const apply = async (accountType: string, serial: number) => {
      const response = await api.post('/account-service/api/v1/accounts/applications', {
        headers: { Authorization: `Bearer ${session.accessToken}` },
        data: {
          fullName: 'Mona Adel', nationalId: nationalId(serial), dateOfBirth: BIRTH_DATE,
          address: '14 Nile Street, Zamalek', city: 'Cairo', contactPhone: '01001234567',
          contactEmail: email, accountType,
        },
      });
      const body = await response.text();
      expect(response.status(), 'application: ' + body).toBe(201);
      return JSON.parse(body).data;
    };

    const refused = await apply('SAVINGS', combo.width + 1);
    const granted = await apply('CURRENT', combo.width + 2);

    const customerContext = await browser.newContext({ viewport: { width: combo.width, height: combo.height } });
    await customerContext.addInitScript(([access, refresh, customerId, lang, theme]) => {
      localStorage.setItem('accessToken', access);
      localStorage.setItem('refreshToken', refresh || '');
      localStorage.setItem('role', 'CUSTOMER');
      localStorage.setItem('customerId', String(customerId));
      localStorage.setItem('lang', lang);
      localStorage.setItem('hb-theme', theme);
    }, [session.accessToken, session.refreshToken, customerId, combo.lang, combo.theme]);
    const customerPage = await customerContext.newPage();

    await customerPage.goto('/accounts/apply');
    await customerPage.waitForSelector('form');
    await customerPage.fill('input[name="fullName"]', 'Mona Adel');
    await customerPage.fill('input[name="nationalId"]', nationalId(combo.width + 1));
    await customerPage.fill('input[name="dateOfBirth"]', BIRTH_DATE);
    await customerPage.fill('input[name="contactPhone"]', '01001234567');
    await customerPage.fill('input[name="address"]', '14 Nile Street, Zamalek');
    await customerPage.fill('input[name="city"]', 'Cairo');
    await customerPage.fill('input[name="contactEmail"]', email);
    await customerPage.evaluate(() => window.scrollTo(0, 0));
    await customerPage.waitForTimeout(500);
    await customerPage.screenshot({ path: `e2e/screenshots/appl-01-form-${combo.name}.png`, fullPage: true });

    const adminContext = await browser.newContext({ viewport: { width: combo.width, height: combo.height } });
    await adminContext.addInitScript(([session, lang, theme]) => {
      localStorage.setItem('hb.operator.session', JSON.stringify(session));
      localStorage.setItem('lang', lang);
      localStorage.setItem('hb-theme', theme);
    }, [operatorSession, combo.lang, combo.theme]);
    const adminPage = await adminContext.newPage();
    await adminPage.goto('/admin/requests');
    await expect(adminPage.locator('.application', { hasText: 'Mona Adel' }).first()).toBeVisible();
    await adminPage.waitForTimeout(500);
    await adminPage.screenshot({ path: `e2e/screenshots/appl-02-review-${combo.name}.png`, fullPage: true });

    const stamp = adminPage.locator('.application .stamp').first();
    // The stamp is wrapped in bidi isolates so it keeps date-then-time inside a right-to-left line;
    // the marks are not visible, so they come out before the pattern is checked.
    const stampText = (await stamp.innerText()).replace(/[\u2066-\u2069\u200e\u200f]/g, '').trim();
    expect(stampText, 'the submitted stamp reads date then time').toMatch(/^\d{2}\/\d{2}\/\d{4} \d{2}:\d{2}$/);
    expect(await stamp.evaluate((el) => getComputedStyle(el).direction), 'the stamp keeps its own order in Arabic').toBe('ltr');

    const customerIdShown = (await adminPage.locator('.application .num').first().innerText()).trim();
    expect(customerIdShown, 'the operator can see which customer the request belongs to').toMatch(/^\d+$/);

    const reviewed = await api.post(
      `/account-service/api/v1/admin/accounts/applications/${refused.id}/review`, { headers: { Authorization: `Bearer ${adminToken}` } });
    expect(reviewed.ok(), 'review: ' + (await reviewed.text())).toBeTruthy();

    const rejection = await api.post(
      `/account-service/api/v1/admin/accounts/applications/${refused.id}/decision`,
      { headers: { Authorization: `Bearer ${adminToken}` },
        data: { approved: false, reason: 'The national ID copy is not legible. Bring the original to a branch.' } });
    expect(rejection.ok(), 'rejection: ' + (await rejection.text())).toBeTruthy();

    await customerPage.goto('/accounts');
    await expect(customerPage.getByText('The national ID copy is not legible')).toBeVisible();
    await customerPage.waitForTimeout(500);
    await customerPage.screenshot({ path: `e2e/screenshots/appl-03-rejection-${combo.name}.png`, fullPage: true });

    const approval = await api.post(
      `/account-service/api/v1/admin/accounts/applications/${granted.id}/decision`,
      { headers: { Authorization: `Bearer ${adminToken}` },
        data: { approved: true, reason: 'Documents checked at the branch' } });
    const approvalBody = await approval.text();
    expect(approval.ok(), 'approval: ' + approvalBody).toBeTruthy();
    const accountNumber = JSON.parse(approvalBody).data.accountNumber as string;

    await customerPage.goto('/accounts');
    await expect(customerPage.getByText(accountNumber, { exact: false }).first()).toBeVisible();
    await customerPage.waitForTimeout(500);
    await customerPage.screenshot({ path: `e2e/screenshots/appl-04-opened-${combo.name}.png`, fullPage: true });

    await customerContext.close();
    await adminContext.close();
  }

  await api.dispose();
});

const ADMIN_SURFACES = [
  { path: '/admin', name: 'overview' },
  { path: '/admin/customers', name: 'customers' },
  { path: '/admin/loans', name: 'loans' },
  { path: '/admin/audit', name: 'audit' },
  { path: '/admin/users', name: 'users' },
];

const ADMIN_VIEWS = [
  { name: 'en-light-desktop', lang: 'en', theme: 'light', width: 1280, height: 900 },
  { name: 'en-dark-desktop', lang: 'en', theme: 'dark', width: 1280, height: 900 },
  { name: 'ar-dark-desktop', lang: 'ar', theme: 'dark', width: 1280, height: 900 },
  { name: 'ar-dark-phone', lang: 'ar', theme: 'dark', width: 390, height: 844 },
];

test('every admin surface, in both languages and both themes', async ({ browser }) => {
  test.setTimeout(240000);
  const api = await request.newContext({ baseURL: process.env.BASE_URL || 'http://localhost:4200' });

  const adminSignIn = await api.post('/user-service/api/v1/auth/login', { data: ADMIN });
  expect(adminSignIn.ok(), 'administrator sign-in: ' + (await adminSignIn.text())).toBeTruthy();
  const adminSession = (await adminSignIn.json()).data;
  const adminToken: string = adminSession.accessToken;
  const operatorSession = {
    accessToken: adminSession.accessToken,
    refreshToken: adminSession.refreshToken,
    username: adminSession.username,
  };

  const email = `adminwalk${RUN}@example.com`;
  const registered = await api.post('/user-service/api/v1/auth/register',
    { data: { fullName: 'Yara Samir', email, password: PASSWORD } });
  expect(registered.ok(), 'registration: ' + (await registered.text())).toBeTruthy();

  for (const view of ADMIN_VIEWS) {
    const context = await browser.newContext({ viewport: { width: view.width, height: view.height } });
    await context.addInitScript(([session, lang, theme]) => {
      localStorage.setItem('hb.operator.session', JSON.stringify(session));
      localStorage.setItem('lang', lang);
      localStorage.setItem('hb-theme', theme);
    }, [operatorSession, view.lang, view.theme]);
    const page = await context.newPage();
    for (const surface of ADMIN_SURFACES) {
      await page.goto(surface.path);
      await page.waitForSelector('.admin-nav');
      await page.waitForLoadState('networkidle').catch(() => undefined);
      await page.waitForTimeout(400);
      await page.screenshot({ path: `e2e/screenshots/admwalk-${surface.name}-${view.name}.png`, fullPage: true });
    }
    await context.close();
  }

  await api.dispose();
});
