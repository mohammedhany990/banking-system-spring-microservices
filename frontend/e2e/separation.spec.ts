import { test, expect, Page, request, APIRequestContext } from '@playwright/test';

const RUN = Date.now().toString(36);
const OPERATOR = { email: 'admin@admin.com', password: process.env.ADMIN_PASSWORD || '12345678' };
const DESKTOP = { width: 1280, height: 800 };
const PHONE = { width: 390, height: 844 };
const BASE = process.env.BASE_URL || 'http://localhost:4200';

function customer(prefix: string) {
  return {
    fullName: `${prefix} Separation`,
    email: `sep${prefix.toLowerCase()}${RUN}@example.com`,
    password: 'Sep!23456',
  };
}

/** Main's sign-up rule: a new address is confirmed from the code the bank emails before it signs in. */
async function confirmAddress(api: APIRequestContext, email: string) {
  let code = '';
  for (let attempt = 0; attempt < 40 && !code; attempt++) {
    const res = await api.get('http://localhost:8025/api/v2/messages?limit=40');
    if (res.ok()) {
      const body = await res.json();
      for (const item of body.items ?? []) {
        const to = JSON.stringify(item.To ?? []) + JSON.stringify(item.Content?.Headers?.To ?? []);
        if (!to.toLowerCase().includes(email.toLowerCase())) { continue; }
        const text = String(item.Content?.Body ?? '').replace(/=\r?\n/g, '').replace(/=3D/gi, '=');
        const found = text.match(/data-email-code="1"[^>]*>\s*(\d{6})/) || text.match(/\b(\d{6})\b/);
        if (found) { code = found[1]; break; }
      }
    }
    if (!code) { await new Promise(r => setTimeout(r, 500)); }
  }
  if (!code) { throw new Error('no confirmation code arrived for ' + email); }
  const confirmed = await api.post('/user-service/api/v1/auth/verify-email', { data: { email, code } });
  if (!confirmed.ok()) { throw new Error('confirming ' + email + ' failed: ' + (await confirmed.text())); }
}

async function shot(page: Page, name: string) {
  await page.screenshot({ path: `e2e/screenshots/${name}.png`, fullPage: true });
}

async function look(page: Page, lang: 'en' | 'ar', theme: 'light' | 'dark') {
  await page.evaluate(([l, t]) => {
    localStorage.setItem('lang', l);
    localStorage.setItem('hb-theme', t);
  }, [lang, theme]);
  await page.reload();
}

test('the bank\'s own identity header cannot be borrowed from outside the gateway', async () => {
  const api = await request.newContext({ baseURL: BASE });
  const borrowed = { 'X-Internal-Service-Token': 'the-banks-own-secret' };

  const bankOnly = await api.get('/account-service/api/v1/accounts/1/internal-owner', { headers: borrowed });
  const bankOnlyBody = await bankOnly.text();
  expect([401, 403], 'an outside caller carrying the bank header is refused: ' + bankOnlyBody).toContain(bankOnly.status());
  expect(bankOnly.ok()).toBeFalsy();

  const person = customer('Edge');
  const registered = await api.post('/user-service/api/v1/auth/register', {
    data: { fullName: person.fullName, email: person.email, password: person.password },
    headers: borrowed,
  });
  expect(registered.ok(), await registered.text()).toBeTruthy();
  const customerId: number = (await registered.json()).data.customerId;
  await confirmAddress(api, person.email);

  const signedIn = await api.post('/user-service/api/v1/auth/login', {
    data: { email: person.email, password: person.password, clientTimeZone: 'Africa/Cairo' },
    headers: borrowed,
  });
  const login = await signedIn.json();
  expect(login.data.world, 'a customer who sends the header is still a customer').toBe('CUSTOMER');

  const asCustomer = await api.get('/account-service/api/v1/accounts/1/internal-owner', {
    headers: { ...borrowed, Authorization: 'Bearer ' + login.data.accessToken },
  });
  const asCustomerBody = await asCustomer.text();
  expect(asCustomer.ok(), 'a customer carrying the header does not become the bank: ' + asCustomerBody).toBeFalsy();
  expect([401, 403]).toContain(asCustomer.status());
  expect(customerId).toBeGreaterThan(0);
  await api.dispose();
});

test('the two worlds refuse each other at the API, and the login says which world a session is', async () => {
  const api = await request.newContext({ baseURL: BASE });
  const person = customer('Api');

  const registered = await api.post('/user-service/api/v1/auth/register', {
    data: { fullName: person.fullName, email: person.email, password: person.password },
  });
  expect(registered.ok(), await registered.text()).toBeTruthy();
  const customerId: number = (await registered.json()).data.customerId;
  await confirmAddress(api, person.email);

  const customerSignIn = await api.post('/user-service/api/v1/auth/login', {
    data: { email: person.email, password: person.password, clientTimeZone: 'Africa/Cairo' },
  });
  const customerLogin = await customerSignIn.json();
  expect(customerLogin.data.world, JSON.stringify(customerLogin)).toBe('CUSTOMER');
  const customerToken = customerLogin.data.accessToken;

  const operatorSignIn = await api.post('/user-service/api/v1/auth/login', {
    data: { email: OPERATOR.email, password: OPERATOR.password, clientTimeZone: 'Africa/Cairo' },
  });
  const operatorLogin = await operatorSignIn.json();
  expect(operatorLogin.data.world, JSON.stringify(operatorLogin)).toBe('OPERATOR');
  const operatorToken = operatorLogin.data.accessToken;

  const customerOnOperator = await api.get('/admin-service/api/v1/admin/summary', {
    headers: { Authorization: `Bearer ${customerToken}` },
  });
  const customerOnOperatorBody = await customerOnOperator.text();
  expect(customerOnOperator.status(), customerOnOperatorBody).toBe(403);
  expect(customerOnOperatorBody).toContain('CUSTOMER_SESSION_ON_OPERATOR_API');
  expect(customerOnOperatorBody).toContain('operations console');

  const operatorOnCustomer = await api.get(`/account-service/api/v1/accounts/customer/${customerId}`, {
    headers: { Authorization: `Bearer ${operatorToken}` },
  });
  const operatorOnCustomerBody = await operatorOnCustomer.text();
  expect(operatorOnCustomer.status(), operatorOnCustomerBody).toBe(403);
  expect(operatorOnCustomerBody).toContain('OPERATOR_SESSION_ON_CUSTOMER_API');

  const operatorQueue = await api.get('/admin-service/api/v1/admin/account-requests', {
    headers: { Authorization: `Bearer ${operatorToken}` },
  });
  expect(operatorQueue.status(), await operatorQueue.text()).toBe(200);

  const customerAccounts = await api.get(`/account-service/api/v1/accounts/customer/${customerId}`, {
    headers: { Authorization: `Bearer ${customerToken}` },
  });
  expect(customerAccounts.status(), await customerAccounts.text()).toBe(200);

  await api.dispose();
});

test('a customer never reaches an operations screen', async ({ page }) => {
  const api = await request.newContext({ baseURL: BASE });
  const person = customer('Browser');
  const registered = await api.post('/user-service/api/v1/auth/register', {
    data: { fullName: person.fullName, email: person.email, password: person.password },
  });
  expect(registered.ok(), 'registering the browser customer: ' + (await registered.text())).toBeTruthy();
  await confirmAddress(api, person.email);
  await api.dispose();

  await page.goto('/login');
  await page.getByLabel('Email').fill(person.email);
  await page.getByLabel('Password', { exact: true }).fill(person.password);
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page.getByRole('heading', { name: /Good to see you/ })).toBeVisible({ timeout: 60000 });
  await expect(page.locator('.sidebar')).toBeVisible();
  await expect(page.locator('.admin-nav')).toHaveCount(0);
  await expect(page.locator('a[href="/admin"]')).toHaveCount(0);

  await page.goto('/admin');
  await page.waitForURL(url => !url.pathname.startsWith('/admin'));
  await expect(page.locator('.admin-nav')).toHaveCount(0);
  await expect(page.locator('.sidebar')).toBeVisible();

  await page.goto('/admin/customers');
  await page.waitForURL(url => !url.pathname.startsWith('/admin'));
  await expect(page.locator('.admin-nav')).toHaveCount(0);

  for (const lang of ['en', 'ar'] as const) {
    for (const theme of ['light', 'dark'] as const) {
      for (const size of [{ name: 'desktop', viewport: DESKTOP }, { name: 'phone', viewport: PHONE }]) {
        await page.setViewportSize(size.viewport);
        await look(page, lang, theme);
        await page.goto('/accounts');
        await expect(page.locator('.topbar')).toBeVisible();
        expect(new URL(page.url()).pathname).toBe('/accounts');
        const customerOverflow = await page.evaluate(() => document.documentElement.scrollWidth - window.innerWidth);
        expect(customerOverflow, 'the customer app must not scroll sideways').toBeLessThanOrEqual(1);
        if (lang === 'ar') {
          const text = await page.locator('main').innerText();
          expect(text, 'Arabic must not switch to Eastern Arabic digits').not.toMatch(/[٠-٩]/);
        }
        await shot(page, `sep-customer-${lang}-${theme}-${size.name}`);
      }
    }
  }
});

test('the wide operations screens render on a phone in Arabic', async ({ page }) => {
  await page.setViewportSize(PHONE);
  await page.goto('/admin/login');
  await page.getByLabel('Email').fill(OPERATOR.email);
  await page.getByLabel('Password', { exact: true }).fill(OPERATOR.password);
  await page.getByRole('button', { name: 'Sign in to operations' }).click();
  await expect(page.getByRole('heading', { name: /Administration|الإدارة/ })).toBeVisible({ timeout: 60000 });

  for (const lang of ['ar', 'en'] as const) {
    for (const theme of ['light', 'dark'] as const) {
      await look(page, lang, theme);
      for (const path of ['/admin/audit', '/admin/users']) {
        await page.goto(path);
        await expect(page.locator('h1')).toBeVisible();
        const measured = await page.evaluate(() => {
          const body = document.querySelector('.admin-body') as HTMLElement | null;
          const firstRow = document.querySelector('.admin-body table tbody tr') as HTMLElement | null;
          return {
            pageOverflow: document.documentElement.scrollWidth - window.innerWidth,
            bodyWidth: body ? Math.round(body.getBoundingClientRect().width) : -1,
            bodyLeft: body ? Math.round(body.getBoundingClientRect().left) : -1,
            rows: document.querySelectorAll('.admin-body table tbody tr').length,
            firstRowWidth: firstRow ? Math.round(firstRow.getBoundingClientRect().width) : -1,
          };
        });
        const where = lang + '/' + theme + path + ' ' + JSON.stringify(measured);
        await expect(page.locator('.admin-body .panel').first()).toBeVisible();
        if (path === '/admin/users') {
          expect(measured.rows, 'the users screen lists the console accounts: ' + where).toBeGreaterThan(0);
        }
        expect(measured.bodyWidth, 'the console body keeps its width: ' + where).toBeGreaterThan(0);
        expect(measured.bodyLeft, 'the console body starts on screen: ' + where).toBeGreaterThanOrEqual(0);
        expect(measured.pageOverflow, 'the page itself does not scroll sideways: ' + where).toBeLessThanOrEqual(1);
        await shot(page, 'sep-operator-' + lang + '-' + theme + '-phone-' + path.split('/').pop());
      }
    }
  }
});

test('an operator sees only the operations console', async ({ page }) => {
  await page.setViewportSize(DESKTOP);
  await page.goto('/admin/login');
  await page.getByLabel('Email').fill(OPERATOR.email);
  await page.getByLabel('Password', { exact: true }).fill(OPERATOR.password);
  await page.getByRole('button', { name: 'Sign in to operations' }).click();
  await expect(page.getByRole('heading', { name: 'Administration' })).toBeVisible({ timeout: 60000 });
  await expect(page.locator('.admin-nav')).toBeVisible();
  await expect(page.locator('.sidebar')).toHaveCount(0);

  await page.goto('/');
  await page.waitForURL(url => url.pathname.startsWith('/admin'));
  await expect(page.locator('.sidebar')).toHaveCount(0);

  await page.goto('/accounts');
  await page.waitForURL(url => url.pathname.startsWith('/admin'));
  await expect(page.locator('.admin-nav')).toBeVisible();

  const bar = await page.evaluate(() => {
    const header = document.querySelector('.admin-bar') as HTMLElement;
    const buttons = Array.from(header.querySelectorAll('.bar-btn')) as HTMLElement[];
    const language = buttons.find(b => /العربية|English/.test(b.textContent || ''));
    return {
      overflow: header.scrollWidth - header.clientWidth,
      height: Math.round(header.getBoundingClientRect().height),
      language: Math.round(language ? language.getBoundingClientRect().width : -1),
    };
  });
  expect(bar.overflow, 'the operations header must fit the screen').toBeLessThanOrEqual(1);
  expect(bar.language, 'the language button must not take the header').toBeLessThan(200);
  expect(bar.height, 'the operations header is one line').toBeLessThan(80);

  for (const lang of ['en', 'ar'] as const) {
    for (const theme of ['light', 'dark'] as const) {
      for (const size of [{ name: 'desktop', viewport: DESKTOP }, { name: 'phone', viewport: PHONE }]) {
        await page.setViewportSize(size.viewport);
        await look(page, lang, theme);
        await expect(page.getByRole('heading', { name: /Administration|الإدارة/ })).toBeVisible();
        const operatorOverflow = await page.evaluate(() => document.documentElement.scrollWidth - window.innerWidth);
        if (operatorOverflow > 1) {
          const widest = await page.evaluate(() => {
            const vw = window.innerWidth;
            const rows = Array.from(document.querySelectorAll('body *'))
              .map(el => {
                const box = el.getBoundingClientRect();
                return {
                  tag: el.tagName,
                  cls: String(el.className || '').slice(0, 70),
                  left: Math.round(box.left),
                  right: Math.round(box.right),
                  width: Math.round(box.width),
                  text: (el.textContent || '').trim().slice(0, 40),
                };
              })
              .filter(row => row.right > vw + 1 || row.left < -1)
              .sort((a, b) => Math.max(b.right - vw, -b.left) - Math.max(a.right - vw, -a.left))
              .slice(0, 6);
            return { vw, scroll: document.documentElement.scrollWidth, rows };
          });
          console.log('operator overflow ' + lang + '/' + theme + '/' + size.name + ': ' + JSON.stringify(widest));
        }
        expect(operatorOverflow, 'the console must not scroll sideways').toBeLessThanOrEqual(1);
        if (lang === 'ar') {
          const text = await page.locator('.admin-body').innerText();
          expect(text, 'Arabic must not switch to Eastern Arabic digits').not.toMatch(/[٠-٩]/);
        }
        await shot(page, `sep-operator-${lang}-${theme}-${size.name}`);
      }
    }
  }
});
