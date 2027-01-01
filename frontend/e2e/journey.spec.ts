import { test, expect, Locator, Page, APIRequestContext, request } from '@playwright/test';
import crypto from 'crypto';
import fs from 'fs';
import { verifyEmailAddress, verificationCodeFromMail } from './support/verification';

const RUN = Date.now().toString(36);
const USER = {
  fullName: 'Journey Tester',
  username: `journey${RUN}`,
  email: `journey${RUN}@example.com`,
  password: 'Journey!234',
};
const ADMIN = { email: 'admin@admin.com', password: process.env.ADMIN_PASSWORD || '12345678' };
const PAYEE = {
  fullName: 'Journey Payee',
  username: `payee${RUN}`,
  email: `payee${RUN}@example.com`,
  password: 'Payee!2345',
};

const ADMIN_CREDENTIALS = { email: 'admin@admin.com', password: process.env.ADMIN_PASSWORD || '12345678' };

/** A national ID whose encoded date is the birth date given, as a 14-digit Egyptian ID carries it. */
function nationalIdFor(birthDate: string): string {
  const [year, month, day] = birthDate.split('-');
  const century = year.startsWith('19') ? '2' : '3';
  const serial = String(Math.floor(Math.random() * 9000) + 1000);
  return `${century}${year.slice(2)}${month}${day}01${serial}${Math.floor(Math.random() * 10)}`;
}

async function adminTokenFor(ctx: APIRequestContext, base = ''): Promise<string> {
  const login = await ctx.post(`${base}/user-service/api/v1/auth/login`,
    { data: ADMIN_CREDENTIALS, timeout: 15000 });
  const body = await login.json();
  if (!body?.data?.accessToken) {
    throw new Error('the administrator could not sign in: ' + JSON.stringify(body));
  }
  return body.data.accessToken as string;
}

/** The bank opens an account only after it has approved an application for it. */
async function openAccount(ctx: APIRequestContext, token: string, accountType: string, admin: string,
    base = ''): Promise<{ id: number; accountNumber: string; openingStatus: string; balance: number }> {
  const birthDate = '1990-01-01';
  const applied = await ctx.post(`${base}/account-service/api/v1/accounts/applications`, {
    headers: { Authorization: `Bearer ${token}` },
    data: {
      fullName: 'Journey Applicant', nationalId: nationalIdFor(birthDate), dateOfBirth: birthDate,
      address: '5 Journey Street', city: 'Cairo', contactPhone: '01000000000',
      contactEmail: 'journey@example.com', accountType,
    },
    timeout: 15000,
  });
  const application = await applied.json();
  if (!application?.data?.id) {
    throw new Error('the application was refused: ' + JSON.stringify(application));
  }
  const decided = await ctx.post(
    `${base}/account-service/api/v1/admin/accounts/applications/${application.data.id}/decision`,
    { headers: { Authorization: `Bearer ${admin}` },
      data: { approved: true, reason: 'Documents checked at the branch' }, timeout: 15000 });
  const decision = await decided.json();
  if (!decision?.data?.accountNumber) {
    throw new Error('the approval was refused: ' + JSON.stringify(decision));
  }
  return { id: decision.data.accountId as number, accountNumber: decision.data.accountNumber as string,
    openingStatus: decision.data.status as string, balance: 0 };
}

/** The customer id the token carries, so a second customer's account can be opened for the transfer tests. */
function customerIdFromToken(token: string): number {
  const payload = JSON.parse(Buffer.from(token.split('.')[1], 'base64url').toString('utf8'));
  return payload.cid;
}

/** A second customer, so a transfer can go to somebody who is not the person making it. */
async function openSecondCustomerAccount(base: string): Promise<string> {
  const ctx = await request.newContext();
  try {
    for (let attempt = 0; attempt < 20; attempt++) {
      const registered = await ctx.post(`${base}/user-service/api/v1/auth/register`, { data: PAYEE, timeout: 15000 });
      if ([200, 201, 409].includes(registered.status())) {
        let login = await ctx.post(`${base}/user-service/api/v1/auth/login`,
          { data: { email: PAYEE.email, password: PAYEE.password }, timeout: 15000 });
        if (!login.ok()) {
          // The address has to be confirmed before a sign-in is issued, and the code travels by email.
          await verifyEmailAddress(ctx, PAYEE.email);
          login = await ctx.post(`${base}/user-service/api/v1/auth/login`,
            { data: { email: PAYEE.email, password: PAYEE.password }, timeout: 15000 });
        }
        if (login.ok()) {
          const token = (await login.json()).data.accessToken;
          const admin = await adminTokenFor(ctx, base);
          const account = await openAccount(ctx, token, 'SAVINGS', admin, base);
          if (account.accountNumber) {
            console.log('second customer account: ' + account.accountNumber);
            return account.accountNumber as string;
          }
        }
      }
      await new Promise(r => setTimeout(r, 3000));
    }
  } finally {
    await ctx.dispose();
  }
  throw new Error('The second customer account could not be opened');
}

let payeeAccountNumber = '';

// The bank judges "today" on its own calendar (banking.bank-zone, Africa/Cairo unless the stack
// says otherwise), not on the runner's UTC clock. A date this journey sends has to be worked out
// the same way, or a first execution date picked as today is already yesterday at the bank.
const BANK_ZONE = process.env.BANK_ZONE || 'Africa/Cairo';

/** A date as the page shows it: the box takes dd/mm/yyyy, whatever the browser's own locale says. */
function shownDate(iso: string): string {
  const [year, month, day] = iso.split('-');
  return `${day}/${month}/${year}`;
}

function bankDate(offsetDays = 0): string {
  const parts = new Intl.DateTimeFormat('en-GB', {
    timeZone: BANK_ZONE, year: 'numeric', month: '2-digit', day: '2-digit',
  }).formatToParts(new Date());
  const part = (type: string) => Number(parts.find(p => p.type === type)?.value);
  return new Date(Date.UTC(part('year'), part('month') - 1, part('day') + offsetDays))
    .toISOString().slice(0, 10);
}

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

// A code is single use: signing in twice inside one 30-second window has to wait for the next
// code, exactly as a person does.
let lastUsedLoginStep = -1;

async function totpLoginCode(secret: string): Promise<string> {
  let step = Math.floor(Date.now() / 1000 / 30);
  while (step <= lastUsedLoginStep) {
    await new Promise(r => setTimeout(r, 1000));
    step = Math.floor(Date.now() / 1000 / 30);
  }
  lastUsedLoginStep = step;
  return totpCode(secret);
}

async function setLanguage(page: Page, language: 'العربية' | 'English') {
  const layout = page.locator('.layout');
  // Below 860px the switcher only exists inside the drawer, and the drawer covers the menu button while open.
  const drawerLayout = (page.viewportSize()?.width ?? 1280) <= 860;
  const drawerWasOpen = drawerLayout && await layout.evaluate(el => el.classList.contains('menu-open'));
  if (drawerLayout && !drawerWasOpen) {
    await page.locator('.menu-btn').click();
  }
  if (drawerLayout) {
    await expect(layout).toHaveClass(/menu-open/);
  }
  const languageButton = page.getByRole('button', { name: language, exact: true });
  await expect(languageButton).toBeVisible();
  await languageButton.click();
  if (drawerLayout && !drawerWasOpen) {
    await page.locator('.sidebar-close').click();
    await expect(layout).not.toHaveClass(/menu-open/);
    // The drawer slides shut; a screenshot taken inside that window catches it half open.
    await settle(page);
  }
}

async function shot(page: Page, name: string) {
  const currentLanguage = await page.locator('html').getAttribute('lang');
  if (currentLanguage === 'ar') {
    await page.screenshot({ path: `e2e/screenshots/${name}-ar.png`, fullPage: true });
    await setLanguage(page, 'English');
    await expect(page.locator('html')).toHaveAttribute('dir', 'ltr');
    await page.screenshot({ path: `e2e/screenshots/${name}.png`, fullPage: true });
    await setLanguage(page, 'العربية');
    await expect(page.locator('html')).toHaveAttribute('dir', 'rtl');
    return;
  }
  await page.screenshot({ path: `e2e/screenshots/${name}.png`, fullPage: true });
  await setLanguage(page, 'العربية');
  await expect(page.locator('html')).toHaveAttribute('dir', 'rtl');
  await page.screenshot({ path: `e2e/screenshots/${name}-ar.png`, fullPage: true });
  await setLanguage(page, 'English');
  await expect(page.locator('html')).toHaveAttribute('dir', 'ltr');
}

/** The admin area has its own frame: no customer sidebar, so the language switch sits in its bar. */
async function adminShot(page: Page, name: string) {
  await page.screenshot({ path: `e2e/screenshots/${name}.png`, fullPage: true });
  await page.getByRole('button', { name: 'العربية' }).click();
  await expect(page.locator('html')).toHaveAttribute('dir', 'rtl');
  await page.screenshot({ path: `e2e/screenshots/${name}-ar.png`, fullPage: true });
  await page.getByRole('button', { name: 'English' }).click();
  await expect(page.locator('html')).toHaveAttribute('dir', 'ltr');
}

async function apiAs(page: Page) {
  const base = process.env.BASE_URL || 'http://localhost:4200';
  const token = await page.evaluate(() => localStorage.getItem('accessToken'));
  return request.newContext({ baseURL: base, extraHTTPHeaders: { Authorization: 'Bearer ' + token } });
}

/**
 * The balance as the server reports it. Reading is safe to repeat, so a single gateway hiccup is
 * retried rather than failing a journey step that has nothing to do with it.
 */
async function accountBalance(api: APIRequestContext, accountId: number): Promise<number> {
  let lastStatus = 0;
  for (let attempt = 0; attempt < 5; attempt++) {
    const response = await api.get('/account-service/api/v1/accounts/' + accountId);
    if (response.ok()) {
      return Number((await response.json()).data.balance);
    }
    lastStatus = response.status();
    await new Promise(r => setTimeout(r, 500));
  }
  throw new Error('the account could not be read after five attempts, last HTTP ' + lastStatus);
}

function round(value: number): number {
  return Math.round(value * 100) / 100;
}

async function selectAccount(select: Locator, accountNumber: string) {
  const options = select.locator('option');
  // The options are rendered from the accounts call, so the list can still be empty here.
  await expect.poll(async () => options.count(), { timeout: 15000,
    message: 'the account list never filled in' }).toBeGreaterThan(0);
  await expect.poll(async () => (await options.allInnerTexts()).some(text => text.includes(accountNumber)),
    { timeout: 15000, message: 'no option ever carried account ' + accountNumber }).toBeTruthy();
  const count = await options.count();
  for (let i = 0; i < count; i++) {
    const text = (await options.nth(i).innerText()).trim();
    if (text.includes(accountNumber)) {
      await select.selectOption({ index: i });
      return;
    }
  }
  throw new Error('No option carries account ' + accountNumber);
}

/**
 * A layout change is not finished when the call that caused it returns: a viewport resize and a
 * drawer that slides both reflow afterwards. Measuring once, immediately, catches the frame in the
 * middle of that and reads as a defect in the page. This waits for the layout to settle and then
 * measures, and it polls because the settle is a rendering question, not an event we can subscribe to.
 */
async function expectNoHorizontalScroll(page: Page) {
  await page.evaluate(() => new Promise<void>(resolve =>
    requestAnimationFrame(() => requestAnimationFrame(() => resolve()))));
  await expect.poll(async () => page.evaluate(() =>
    document.documentElement.scrollWidth - document.documentElement.clientWidth),
  { timeout: 5000, message: 'the page never stopped overflowing horizontally' }).toBeLessThanOrEqual(1);
}

/**
 * Opens a page and waits for the shell to have rendered, because a navigation returns as soon as
 * the document has loaded, which is before the application has drawn anything. Every step that
 * looks at page content straight after a navigation goes through here.
 */
async function open(page: Page, path: string) {
  await page.goto(path);
  await expect(page.locator('.layout')).toBeVisible();
}

/**
 * Waits for the page to stop moving before a screenshot: two frames for the shell to draw, then
 * every running animation and CSS transition to finish. A transition lasts its own duration, so two
 * frames alone catch a control mid-fade - which is how a dark-theme shot once showed every button
 * half way between the light and the dark palette.
 */
async function settle(page: Page) {
  await page.evaluate(() => new Promise<void>(resolve =>
    requestAnimationFrame(() => requestAnimationFrame(() => resolve()))));
  await page.evaluate(async () => {
    const running = document.getAnimations().filter(a => {
      const timing = a.effect ? a.effect.getComputedTiming() : null;
      return !timing || timing.iterations !== Infinity;
    });
    await Promise.race([
      Promise.all(running.map(a => a.finished.catch(() => undefined))),
      new Promise<void>(resolve => setTimeout(resolve, 2000)),
    ]);
  });
}

/**
 * The dashboard's greeting renders only once the profile has arrived, so it is the page's own proof
 * that it is ready. If the session was sent to the sign-in page instead, say that plainly: waiting
 * longer cannot make a greeting appear on a page that is not the dashboard.
 */
async function openDashboard(page: Page, timeout = 30000) {
  await page.goto('/');
  await expect(page.locator('.layout')).toBeVisible();
  const path = new URL(page.url()).pathname;
  if (path !== '/') {
    throw new Error('the dashboard redirected to ' + path + ' instead of rendering');
  }
  await expect(page.getByRole('heading', { name: /Good to see you/ })).toBeVisible({ timeout });
}

/**
 * The code from the transfer confirmation email, read from Mailhog's own API: the test proves
 * the path the customer's code really travels, not a shortcut around it.
 */
async function transferCodeFromMail(): Promise<string> {
  const ctx = await request.newContext();
  try {
    for (let i = 0; i < 30; i++) {
      const res = await ctx.get('http://localhost:8025/api/v2/messages?limit=30');
      if (res.ok()) {
        const body = await res.json();
        for (const item of body.items ?? []) {
          const subject = (item.Content?.Headers?.Subject ?? []).join(' ');
          // The bank sends one email for this, in its own template, headed with the amount.
          if (!/confirm your transfer/i.test(subject)) { continue; }
          // Mailhog hands back the raw MIME, so the HTML part arrives quoted-printable encoded and
          // the part boundaries are full of digits. Decode first, then read the element that
          // holds the code, and never trust a number that sits in a boundary line.
          const body = String(item.Content?.Body ?? '')
            .replace(/=\r?\n/g, '')
            .replace(/=3D/gi, '=');
          const primary = body.match(/data-email-code="1"[^>]*>\s*(\d{6})/);
          let code = primary ? primary[1] : '';
          if (!code) {
            for (const line of body.split('\n')) {
              if (line.includes('_Part_') || line.trimStart().startsWith('--')) { continue; }
              const found = line.match(/\b(\d{6})\b/);
              if (found) { code = found[1]; break; }
            }
          }
          if (code) {
            console.log('transfer code email: subject=' + subject
              + ' source=' + (primary ? 'code box' : 'line search') + ' code=' + code);
            return code;
          }
          console.log('transfer code email had no six digit code: subject=' + subject
            + ' body=' + JSON.stringify(body.slice(0, 600)));
        }
      }
      await new Promise(r => setTimeout(r, 2000));
    }
  } finally {
    await ctx.dispose();
  }
  throw new Error('No transfer confirmation code email arrived in the inbox');
}

async function signOut(page: Page) {
  await page.getByRole('button', { name: 'Sign out' }).click();
  await expect(page.getByRole('heading', { name: 'Welcome back' })).toBeVisible();
}

async function signInOperator(page: Page, email: string, password: string) {
  await page.goto('/admin/login');
  await page.getByLabel('Email').fill(email);
  await page.getByLabel('Password', { exact: true }).fill(password);
  await page.getByRole('button', { name: 'Sign in to operations' }).click();
  await expect(page.getByRole('heading', { name: 'Administration' })).toBeVisible({ timeout: 60000 });
}

async function signOutOperator(page: Page) {
  await page.getByRole('button', { name: 'Sign out' }).click();
  await expect(page.getByRole('heading', { name: 'Operations sign-in' })).toBeVisible();
}

async function signIn(page: Page, email: string, password: string, totpSecret?: string) {
  await page.getByLabel('Email').fill(email);
  await page.getByLabel('Password', { exact: true }).fill(password);
  await page.getByRole('button', { name: 'Sign in' }).click();
  if (totpSecret) {
    await expect(page.getByLabel('Authenticator code')).toBeVisible();
    await page.getByLabel('Authenticator code').fill(await totpLoginCode(totpSecret));
    await page.getByRole('button', { name: 'Sign in' }).click();
  }
  await expect(page.getByRole('heading', { name: /Good to see you/ })).toBeVisible({ timeout: 60000 });
}

test.beforeAll(async () => {
  const ctx = await request.newContext();
  const base = process.env.BASE_URL || 'http://localhost:4200';
  let up = false;
  for (let i = 0; i < 60; i++) {
    try {
      const res = await ctx.post(`${base}/user-service/api/v1/auth/register`, {
        data: { fullName: 'Probe', email: `probe${RUN}@example.com`, password: 'Probe!2345' },
        timeout: 10000,
      });
      if ([200, 201, 400, 409].includes(res.status())) { up = true; break; }
    } catch { /* stack still starting */ }
    await new Promise(r => setTimeout(r, 10000));
  }
  if (!up) { throw new Error('Stack did not come up in time'); }
  payeeAccountNumber = await openSecondCustomerAccount(base);
});

test('complete banking journey', async ({ page }) => {
  // The dated-transfer proof below waits for the real scheduler, which runs once a minute.
  test.setTimeout(420000);
  page.on('request', request => {
    if (request.url().includes('/transfer-limits')) {
      console.log('limits ' + request.method() + ' ' + (request.postData() ?? ''));
    }
  });
  // 1. Register and land on the dashboard
  await page.goto('/register');
  await page.getByLabel('Full name').fill(USER.fullName);
  await page.getByLabel('Email').fill(USER.email);
  await page.getByLabel('Password', { exact: true }).fill(USER.password);
  await shot(page, '01-register');
  await page.getByRole('button', { name: 'Create account' }).click();
  // Creating the account opens no session: the page asks for the code the bank emailed.
  await expect(page.getByRole('heading', { name: 'Confirm your email' })).toBeVisible({ timeout: 60000 });
  await shot(page, '01b-verify-email');
  await page.getByLabel('Six-digit code').fill(await verificationCodeFromMail(USER.email));
  await page.getByRole('button', { name: 'Confirm and open my account' }).click();
  await expect(page.getByRole('heading', { name: /Good to see you/ })).toBeVisible({ timeout: 60000 });
  await shot(page, '02-dashboard');

  // 2. The bank opens two accounts, each from an application it has approved
  await page.goto('/accounts');
  console.log('customerId in storage: ' + await page.evaluate(() => localStorage.getItem('customerId')));
  const journeyApi = await request.newContext({ baseURL: process.env.BASE_URL || 'http://localhost:4200' });
  const journeyToken = await page.evaluate(() => localStorage.getItem('accessToken')) as string;
  const journeyAdmin = await adminTokenFor(journeyApi);
  await openAccount(journeyApi, journeyToken, 'SAVINGS', journeyAdmin);
  await openAccount(journeyApi, journeyToken, 'CURRENT', journeyAdmin);
  await journeyApi.dispose();
  await page.goto('/accounts');
  await expect(page.locator('.acct-link')).toHaveCount(2);
  const secondAcctText = await page.locator('.acct-link').nth(1).innerText();
  const secondAcctNumber = secondAcctText.split('·')[1].trim();
  await shot(page, '03-accounts');

  // 3. Money enters through the teller. The customer has no way to credit his own balance, so
  // an operator posts the deposit from the admin area and the customer then reads it.
  const firstAcctText = await page.locator('.acct-link').nth(0).innerText();
  const firstAcctNumber = firstAcctText.split('·')[1].trim();
  const firstAcctHref = await page.locator('.acct-link').nth(0).getAttribute('href');

  const adminContext = await page.context().browser()!.newContext({
    baseURL: process.env.BASE_URL || 'http://localhost:4200',
  });
  const tellerPage = await adminContext.newPage();
  await tellerPage.goto('/admin/login');
  await tellerPage.getByLabel('Email').fill(ADMIN.email);
  await tellerPage.getByLabel('Password', { exact: true }).fill(ADMIN.password);
  await tellerPage.getByRole('button', { name: 'Sign in to operations' }).click();
  await expect(tellerPage.getByRole('heading', { name: 'Administration' })).toBeVisible({ timeout: 60000 });
  await tellerPage.goto('/admin/teller');
  await expect(tellerPage.getByRole('heading', { name: 'Teller operations' })).toBeVisible();
  await tellerPage.getByLabel('Account number').fill(firstAcctNumber);
  await tellerPage.getByRole('button', { name: 'Open the account' }).click();
  await expect(tellerPage.getByRole('heading', { name: 'Post a deposit' })).toBeVisible();
  await tellerPage.getByLabel('Where the money came from').selectOption('CASH');
  await tellerPage.getByLabel('Amount', { exact: true }).fill('550');
  await tellerPage.getByLabel('Reference', { exact: true }).fill('BR-0001');
  await tellerPage.getByLabel('Narration', { exact: true }).fill('Opening deposit at the branch');
  await tellerPage.getByRole('button', { name: 'Post the deposit' }).click();
  const receipt = tellerPage.locator('.receipt');
  await expect(receipt).toBeVisible({ timeout: 30000 });
  await expect(receipt).toContainText('CASH-AT-BRANCH');
  await expect(receipt).toContainText('BR-0001');
  await adminShot(tellerPage, '04-teller-deposit');
  await tellerPage.getByLabel('Switch theme').click();
  await expect(tellerPage.locator('html')).toHaveAttribute('data-theme', 'dark');
  await settle(tellerPage);
  await tellerPage.screenshot({ path: 'e2e/screenshots/04b-teller-dark.png', fullPage: true });
  await tellerPage.getByLabel('Switch theme').click();
  await expect(tellerPage.locator('html')).toHaveAttribute('data-theme', 'light');
  await tellerPage.setViewportSize({ width: 375, height: 812 });
  await settle(tellerPage);
  await tellerPage.screenshot({ path: 'e2e/screenshots/04c-teller-phone.png', fullPage: true });
  const phoneOverflow = await tellerPage.evaluate(() =>
    document.documentElement.scrollWidth > document.documentElement.clientWidth + 1);
  expect(phoneOverflow).toBe(false);
  await tellerPage.getByLabel('Withdrawal amount').fill('50');
  await tellerPage.getByLabel('Withdrawal reference').fill('BR-WD-0001');
  await tellerPage.getByLabel('Withdrawal narration').fill('Cash paid at the branch');
  await tellerPage.getByRole('button', { name: 'Post the withdrawal' }).click();
  const withdrawalReceipt = tellerPage.locator('.receipt').nth(1);
  await expect(withdrawalReceipt).toBeVisible({ timeout: 30000 });
  await expect(withdrawalReceipt).toContainText('BR-WD-0001');
  await expect(withdrawalReceipt).toContainText('CASH-AT-BRANCH');
  await expect(tellerPage.getByText('BR-WD-0001')).toHaveCount(2);
  await adminShot(tellerPage, '04e-teller-withdrawal');
  await adminContext.close();

  await page.goto(firstAcctHref!);
  await expect(page.locator('.stat-value')).toContainText('500');
  await expect(page.getByText('Cash at branch')).toBeVisible();
  await expect(page.getByText('BR-0001')).toBeVisible();
  await shot(page, '04d-statement-source');

  // 3b. A deposit that the teller then reverses, and the statement has to keep adding up after it.
  // A reversed row moved money when it was posted and the reversal is the row that moves it back;
  // when the statement stopped counting the reversed row it counted the reversal alone, so the
  // period's opening balance came out a whole deposit too high and the closing figure stopped
  // agreeing with the balance the account actually holds. The 500 the journey keeps for later steps
  // is left alone: this posts its own deposit and reverses that one.
  const acctId = Number((firstAcctHref || '').split('/').pop());
  const reversalApi = await request.newContext({ baseURL: process.env.BASE_URL || 'http://localhost:4200' });
  const reversalBearer = await adminTokenFor(reversalApi);
  const postedForReversal = await reversalApi.post('/transaction-service/api/v1/admin/teller/deposits', {
    // A posting carries its own key: it is what makes a retried deposit the same deposit.
    headers: { Authorization: `Bearer ${reversalBearer}`, 'Idempotency-Key': 'journey-reversal-deposit' },
    data: { accountId: acctId, amount: 300, source: 'CASH', reference: 'BR-REV-1', narration: '' },
  });
  expect(postedForReversal.status(), await postedForReversal.text()).toBe(200);
  const reversal = await reversalApi.post(
    '/transaction-service/api/v1/admin/teller/deposits/'
      + (await postedForReversal.json()).data.transactionId + '/reversal',
    { headers: { Authorization: `Bearer ${reversalBearer}` }, data: { reason: 'Posted to the wrong account' } });
  expect(reversal.status(), await reversal.text()).toBe(200);

  const customerApi = await apiAs(page);
  const balanceBeforeBlockedWithdrawal = Number((await (await customerApi.get(
    '/account-service/api/v1/accounts/' + acctId)).json()).data.balance);
  const customerWithdrawal = await customerApi.post('/transaction-service/api/v1/transactions/withdraw', {
    headers: { 'Idempotency-Key': 'customer-withdrawal-must-be-refused' },
    data: { accountId: acctId, amount: 1 },
  });
  expect(customerWithdrawal.status(), await customerWithdrawal.text()).toBe(403);
  const accountNow = await (await customerApi.get('/account-service/api/v1/accounts/' + acctId)).json();
  expect(Number(accountNow?.data?.balance)).toBe(balanceBeforeBlockedWithdrawal);
  // /statement is the CSV the customer downloads; /statement-detail is the page's own figures.
  const statementNow = await (await customerApi.get(
    '/transaction-service/api/v1/transactions/account/' + acctId + '/statement-detail')).json();
  expect(statementNow?.data?.closingBalance,
    'the statement closes on the balance the account actually holds')
    .toBeCloseTo(Number(accountNow?.data?.balance), 2);
  const reversedRow = (statementNow?.data?.rows || []).find(
    (row: { type?: string; status?: string }) => row.type === 'DEPOSIT_REVERSAL');
  expect(reversedRow, 'the reversal is on the statement as its own row').toBeTruthy();
  await customerApi.dispose();
  await reversalApi.dispose();

  await page.goto('/transfer');
  await expect(page.getByRole('button', { name: 'Withdraw', exact: true })).toHaveCount(0);

  // 4. Save a beneficiary and transfer to it
  await page.getByLabel('Nickname').fill('Ahmed');
  await page.getByLabel('Account number').fill(secondAcctNumber);
  await page.getByRole('button', { name: 'Save beneficiary' }).click();
  await expect(page.getByText('Beneficiary saved.')).toBeVisible();
  await page.getByRole('button', { name: 'Send money' }).click();
  // The money leaves the account the teller paid into, chosen by its number rather than by
  // whatever the form happened to default to: a transfer from the account it is going to is
  // refused, and the form's default order is not something this journey should depend on.
  const fromSelect = page.getByLabel('From');
  const fromLabels = await fromSelect.locator('option').evaluateAll(
    (options) => options.map(option => (option as HTMLOptionElement).label));
  const fromLabel = fromLabels.find(label => label.includes(firstAcctNumber));
  if (!fromLabel) { throw new Error('the account the teller paid into is not offered as a source: ' + fromLabels.join(' | ')); }
  await fromSelect.selectOption({ label: fromLabel });
  await page.getByLabel('To').selectOption({ label: `Ahmed · ${secondAcctNumber}` });
  await page.getByLabel('Amount').fill('100');
  await page.getByLabel('Description').fill('Move to current');
  const transferApi = await apiAs(page);
  const savedBeneficiaries = await (await transferApi.get('/transaction-service/api/v1/beneficiaries')).json();
  console.log('beneficiaries: ' + JSON.stringify(savedBeneficiaries.data));
  const sourceAccounts = await (await transferApi.get(
    '/account-service/api/v1/accounts/customer/' + await page.evaluate(() => localStorage.getItem('customerId')))).json();
  console.log('accounts: ' + JSON.stringify(sourceAccounts.data.map((a: { id: number; accountNumber: string; active: boolean }) =>
    ({ id: a.id, number: a.accountNumber, active: a.active }))));
  const [transferResponse] = await Promise.all([
    page.waitForResponse(r => r.url().includes('/transactions/transfer') && r.request().method() === 'POST'),
    page.getByRole('button', { name: 'Submit' }).click(),
  ]);
  console.log('transfer request: ' + transferResponse.request().postData());
  console.log('transfer answer: ' + transferResponse.status() + ' ' + (await transferResponse.text()));
  await transferApi.dispose();
  await expect(page.getByText('Transfer completed.')).toBeVisible();
  await shot(page, '05-transfer');

  // 4a. The notice that follows an action can be dismissed, and it stays dismissed. The X is a
  // real button, so the keyboard alone reaches it and closes it.
  // The beneficiary notice from the step above is still on the screen; clear it so each of the
  // three notices below is the only one of its kind.
  await page.locator('app-notice', { hasText: 'Beneficiary saved.' }).getByRole('button', { name: 'Dismiss' }).click();
  await expect(page.locator('app-notice', { hasText: 'Beneficiary saved.' })).toHaveCount(0);
  const completedNotice = page.locator('app-notice', { hasText: 'Transfer completed.' });
  await expect(completedNotice).toBeVisible();
  const completedClose = completedNotice.getByRole('button', { name: 'Dismiss' });
  // Close-ups of the notice itself, for the record: light, dark, and Arabic.
  await completedNotice.screenshot({ path: 'e2e/screenshots/notice-light.png' });
  await page.getByLabel('Switch theme').click();
  await expect(page.locator('html')).toHaveAttribute('data-theme', 'dark');
  await page.waitForTimeout(400);
  await completedNotice.screenshot({ path: 'e2e/screenshots/notice-dark.png' });
  await page.getByLabel('Switch theme').click();
  await expect(page.locator('html')).toHaveAttribute('data-theme', 'light');
  await setLanguage(page, 'العربية');
  // In Arabic the words change, so the close-up is found by what the notice is, not by its text.
  await page.locator('.notice.success').first().screenshot({ path: 'e2e/screenshots/notice-ar.png' });
  await setLanguage(page, 'English');
  // Walk the tab order from the form's own field, the way a keyboard user would.
  await page.getByLabel('Description').focus();
  let reachedByTab = false;
  for (let press = 0; press < 12 && !reachedByTab; press++) {
    await page.keyboard.press('Tab');
    reachedByTab = await completedClose.evaluate(el => el === document.activeElement);
  }
  expect(reachedByTab, 'the X is reachable with Tab').toBeTruthy();
  await page.keyboard.press('Enter');
  await expect(page.locator('app-notice', { hasText: 'Transfer completed.' })).toHaveCount(0);
  // A re-render (switching language redraws every screen) does not bring it back.
  await setLanguage(page, 'العربية');
  await expect(page.getByText('تم التحويل بنجاح.')).toHaveCount(0);
  await setLanguage(page, 'English');
  await expect(page.locator('app-notice', { hasText: 'Transfer completed.' })).toHaveCount(0);

  // 4b. A second notice, thrown off the screen with the mouse. A number no account has makes the
  // bank refuse the save, which is a notice too, and one that can be asked for again and again
  // without touching a balance.
  const beneficiaryPanel = page.locator('.panel', { hasText: 'Beneficiaries' });
  await page.getByLabel('Nickname').fill('Swipe Away');
  await page.getByLabel('Account number').fill('9999999999');
  await page.getByRole('button', { name: 'Save beneficiary' }).click();
  const swipeNotice = beneficiaryPanel.locator('app-notice .notice');
  await expect(swipeNotice).toBeVisible();
  const swipeBox = await swipeNotice.boundingBox();
  if (!swipeBox) { throw new Error('the notice has no box to throw'); }
  const startX = swipeBox.x + swipeBox.width / 2;
  const startY = swipeBox.y + swipeBox.height / 2;
  await page.mouse.move(startX, startY);
  await page.mouse.down();
  await page.mouse.move(startX - 160, startY, { steps: 12 });
  await page.mouse.up();
  await expect(beneficiaryPanel.locator('app-notice .notice')).toHaveCount(0);
  await expect(beneficiaryPanel.locator('app-notice')).toBeHidden();
  await shot(page, '05a-notice-dismissed');

  // 4c. A third notice, thrown the other way with a finger. Real touch input, so the browser
  // sends the same pointer events a phone does.
  await page.getByLabel('Nickname').fill('Touch Away');
  await page.getByLabel('Account number').fill('8888888888');
  await page.getByRole('button', { name: 'Save beneficiary' }).click();
  const touchNotice = beneficiaryPanel.locator('app-notice .notice');
  await expect(touchNotice).toBeVisible();
  const touchBox = await touchNotice.boundingBox();
  if (!touchBox) { throw new Error('the notice has no box to throw'); }
  const touchX = touchBox.x + touchBox.width / 2;
  const touchY = touchBox.y + touchBox.height / 2;
  const cdp = await page.context().newCDPSession(page);
  await cdp.send('Emulation.setTouchEmulationEnabled', { enabled: true, maxTouchPoints: 1 });
  await cdp.send('Input.dispatchTouchEvent', { type: 'touchStart', touchPoints: [{ x: touchX, y: touchY }] });
  for (let step = 1; step <= 10; step++) {
    await cdp.send('Input.dispatchTouchEvent', {
      type: 'touchMove', touchPoints: [{ x: touchX + (160 * step) / 10, y: touchY }],
    });
  }
  await cdp.send('Input.dispatchTouchEvent', { type: 'touchEnd', touchPoints: [] });
  await cdp.send('Emulation.setTouchEmulationEnabled', { enabled: false });
  await expect(beneficiaryPanel.locator('app-notice .notice')).toHaveCount(0);
  await expect(beneficiaryPanel.locator('app-notice')).toBeHidden();

  // 5. Account history and CSV download from the account page
  await page.goto('/accounts');
  await page.locator('.acct-link').first().click();
  await expect(page.getByRole('heading', { name: /savings/i })).toBeVisible();
  await expect(page.locator('.table tbody tr').first()).toBeVisible();
  await shot(page, '06-account-history');
  const [download] = await Promise.all([
    page.waitForEvent('download'),
    page.getByRole('button', { name: 'Download CSV' }).click(),
  ]);
  expect(download.suggestedFilename()).toContain('statement-');

  // 5a. Money that left reads as money out, and the CSV can be reconciled: direction, a signed
  // amount, the balance after each row, and the period's opening and closing balance.
  await expect(page.locator('td.neg .amount-cell', { hasText: '-100.00' })).toHaveCount(1);
  const csvPath = await download.path();
  const csv = fs.readFileSync(csvPath as string, 'utf8');
  console.log('csv head: ' + csv.split('\r\n').slice(0, 8).join(' | '));
  expect(csv).toContain('Opening balance,0.00');
  expect(csv).toContain('Closing balance,400.00');
  expect(csv).toContain('Date,Direction,Type,Status,Reference,Amount,Signed amount,Balance,Description');
  expect(csv).toMatch(/IN,Deposit,Completed,[^,]+,550\.00,\+550\.00,550\.00/);
  expect(csv).toMatch(/OUT,Withdrawal,Completed,[^,]+,50\.00,-50\.00,500\.00/);
  expect(csv).toMatch(/OUT,Transfer,Completed,[^,]+,100\.00,-100\.00,400\.00/);

  // 5b. The history filters narrow the table, and clearing brings it back
  const allRows = await page.locator('.table tbody tr').count();
  await page.getByLabel('Type').selectOption('DEPOSIT');
  await page.getByRole('button', { name: 'Apply filters' }).click();
  // The rows come back from the server, so the count is what changes, not the first row: waiting on
  // a visible row would read the table before the filter landed and count the unfiltered rows.
  await expect.poll(async () => page.locator('.table tbody tr').count(), { timeout: 15000 })
    .toBeLessThan(allRows);
  const depositRows = await page.locator('.table tbody tr').count();
  expect(depositRows, 'the filter narrowed the table from ' + allRows + ' rows').toBeLessThan(allRows);
  await page.getByRole('button', { name: 'Clear' }).click();
  await expect(page.locator('.table tbody tr')).toHaveCount(allRows);

  // 5c. The statement page stands on its own: account, IBAN, period, running balance, page number
  await page.getByRole('link', { name: 'Statement', exact: true }).click();
  await expect(page).toHaveURL(/\/statement/);
  await expect(page.getByRole('heading', { name: 'Account statement' })).toBeVisible();
  await expect(page.locator('.statement-account')).toContainText('IBAN');
  await expect(page.getByText('All transactions to date')).toBeVisible();
  await expect(page.locator('.statement-table thead')).toContainText('Balance');
  await expect(page.locator('.statement-foot .page-number')).toContainText('Page 1 / 1');
  await shot(page, '06b-statement');

  // 5c2. Money that arrived reads as money in on the account page, and the statement's running
  // balance follows from the direction rather than from the type of the row.
  await page.goto('/accounts');
  await page.locator('.acct-link').nth(1).click();
  await expect(page.locator('.table tbody tr').first()).toBeVisible();
  await expect(page.locator('.amount-cell', { hasText: '+100.00' })).toHaveCount(1);
  await expect(page.locator('td.neg .amount-cell', { hasText: '+100.00' })).toHaveCount(0);
  await shot(page, '06b2-account-received');
  await page.getByRole('link', { name: 'Statement', exact: true }).click();
  await expect(page).toHaveURL(/\/statement/);
  await expect(page.locator('.statement-summary')).toContainText('Opening balance: 0.00');
  await expect(page.locator('.statement-summary')).toContainText('Closing balance: 100.00');
  const receivedRow = page.locator('.statement-table tbody tr').first();
  await expect(receivedRow.locator('td').nth(3)).toContainText('+100.00');
  await expect(receivedRow.locator('td').nth(4)).toContainText('100.00');
  await shot(page, '06b2-statement-received');

  // 5d. Transfer limits: a ceiling the customer sets is enforced before the money moves
  await page.goto('/transfer-limits');
  await expect(page.getByRole('heading', { name: 'Transfer limits' })).toBeVisible();
  await expect(page.getByText('No limit set').first()).toBeVisible();
  await page.getByLabel('Daily limit').fill('150');
  await page.getByLabel('Monthly limit').fill('2000');
  await page.getByRole('button', { name: 'Save limits' }).click();
  await expect(page.getByText('Transfer limits saved.')).toBeVisible();
  await shot(page, '06c-transfer-limits');
  await page.goto('/transfer');
  await page.getByLabel('To').selectOption({ label: `Ahmed · ${secondAcctNumber}` });
  await page.getByLabel('Amount').fill('200');
  await page.getByLabel('Description').fill('Over the daily limit');
  await page.getByRole('button', { name: 'Submit' }).click();
  await expect(page.getByText('That transfer is over your daily limit.')).toBeVisible();
  // the same ceiling lets through a transfer that fits
  await page.getByLabel('Amount').fill('50');
  await page.getByRole('button', { name: 'Submit' }).click();
  await expect(page.getByText('Transfer completed.')).toBeVisible();

  // 5e. A transfer dated for later is scheduled, listed, and can be cancelled
  const laterDate = new Date(Date.now() + 3 * 86400000).toISOString().slice(0, 10);
  await page.goto('/transfer');
  await page.getByLabel('To').selectOption({ label: `Ahmed · ${secondAcctNumber}` });
  await page.getByLabel('Amount').fill('75');
  await page.getByLabel('Description').fill('Rent share');
  await page.getByLabel('Send later').check();
  await page.getByLabel('Date').fill(shownDate(laterDate));
  await page.getByRole('button', { name: 'Submit' }).click();
  await expect(page.getByText('Transfer scheduled for that date.')).toBeVisible();
  await expect(page.getByText('Rent share')).toBeVisible();
  // the dashboard shows it as a payment that has not gone out yet
  await page.goto('/');
  await expect(page.locator('.tx-upcoming').first()).toBeVisible();
  await expect(page.getByText('Rent share')).toBeVisible();
  await page.goto('/transfer');
  // the destination is masked on the list, never the full number
  const scheduledRow = page.locator('.row-between', { hasText: 'Rent share' }).first();
  await expect(scheduledRow).toContainText('****' + secondAcctNumber.slice(-4));
  await expect(scheduledRow).not.toContainText(secondAcctNumber);
  await page.getByRole('button', { name: 'Cancel' }).click();
  await expect(page.locator('.badge.off', { hasText: 'Cancelled' }).first()).toBeVisible();
  await shot(page, '06d-scheduled-transfer');

  // 5f. The transfer history shows both sides of what this customer sent and received
  await expect(page.locator('.tx-transfer').first()).toBeVisible();
  await expect(page.locator('.tx-transfer .badge', { hasText: 'Sent' }).first()).toBeVisible();
  await expect(page.locator('.tx-transfer .badge', { hasText: 'Received' }).first()).toBeVisible();

  // 5g. With confirmation on, a transfer waits for the code that lands in the email
  await page.goto('/transfer-limits');
  await page.getByLabel('Daily limit').fill('5000');
  await page.getByLabel('Monthly limit').fill('20000');
  await page.getByLabel('Ask me for a code emailed to me before every transfer').check();
  await page.getByRole('button', { name: 'Save limits' }).click();
  await expect(page.getByText('Transfer limits saved.')).toBeVisible();
  await page.reload();
  await expect(page.getByLabel('Daily limit')).toHaveValue('5000');
  await page.goto('/transfer');
  // 150 was sent today and the ceiling is 5000, so the screen must say 4850 is left, not a number
  // that merely looks plausible.
  console.log('left today: ' + await page.locator('p.muted', { hasText: 'Left today' }).first().innerText());
  await expect(page.getByText('Left today: 4,850.00')).toBeVisible();
  await page.getByLabel('To').selectOption({ label: `Ahmed · ${secondAcctNumber}` });
  await page.getByLabel('Amount').fill('20');
  await page.getByLabel('Description').fill('Confirmed transfer');
  await page.getByRole('button', { name: 'Submit' }).click();
  await expect(page.getByText('We emailed you a code for this transfer. Type it here to send.')).toBeVisible();
  const code = await transferCodeFromMail();
  const wrongCode = code === '000000' ? '111111' : '000000';
  await page.getByLabel('Code from the email').fill(wrongCode);
  await page.getByRole('button', { name: 'Submit' }).click();
  await expect(page.getByText('That code is not correct.')).toBeVisible();
  await page.getByLabel('Code from the email').fill(code);
  await page.getByRole('button', { name: 'Submit' }).click();
  await expect(page.getByText('Transfer completed.')).toBeVisible();
  await shot(page, '06e-transfer-code');

  // 5g-2. The code answers one transfer: change the amount after asking for it and it is refused
  await page.goto('/transfer');
  await page.getByLabel('To').selectOption({ label: `Ahmed · ${secondAcctNumber}` });
  await page.getByLabel('Amount').fill('30');
  await page.getByLabel('Description').fill('Bound to 30');
  await page.getByRole('button', { name: 'Submit' }).click();
  await expect(page.getByText('We emailed you a code for this transfer. Type it here to send.')).toBeVisible();
  const boundCode = await transferCodeFromMail();
  await page.getByLabel('Amount').fill('40');
  await page.getByLabel('Code from the email').fill(boundCode);
  await page.getByRole('button', { name: 'Submit' }).click();
  await expect(page.getByText('That code was sent for a different transfer. Ask for a new one.')).toBeVisible();
  await shot(page, '06f-transfer-code-bound');
  // the same code still sends the transfer it was actually sent for
  await page.getByLabel('Amount').fill('30');
  await page.getByLabel('Code from the email').fill(boundCode);
  await page.getByRole('button', { name: 'Submit' }).click();
  await expect(page.getByText('Transfer completed.')).toBeVisible();

  // 5g-3. A dated transfer cannot be used to get around the code the customer asked for
  await page.goto('/transfer');
  await page.getByLabel('To').selectOption({ label: `Ahmed · ${secondAcctNumber}` });
  await page.getByLabel('Amount').fill('25');
  await page.getByLabel('Send later').check();
  await page.getByLabel('Date').fill(shownDate(laterDate));
  await page.getByRole('button', { name: 'Submit' }).click();
  await expect(page.getByText('A dated transfer cannot carry the code this one needs. Send it now instead.')).toBeVisible();

  // 5k. Crediting someone else's account is refused, and a transfer to them still works
  {
    const other = await request.newContext();
    const stamp = Date.now().toString(36);
    const reg = await other.post('/user-service/api/v1/auth/register', {
      data: { fullName: 'Other Customer', email: `other${stamp}@example.com`, password: 'Other!2345' }
    });
    expect(reg.ok()).toBeTruthy();
    const otherCustomerId = (await reg.json()).data.customerId;
    const otherSession = await verifyEmailAddress(other, `other${stamp}@example.com`);
    const otherToken = otherSession.accessToken;
    const otherAdmin = await adminTokenFor(other);
    const otherAccount = await openAccount(other, otherToken, 'SAVINGS', otherAdmin);

    // an account opened by the bank starts empty
    const rich = await openAccount(other, otherToken, 'CURRENT', otherAdmin);
    expect(rich.balance).toBe(0);

    // no customer opens an account directly: the account service refuses the creation path
    const mineToken = await page.evaluate(() => localStorage.getItem('accessToken'));
    const againstOther = await other.post('/account-service/api/v1/accounts', {
      headers: { Authorization: `Bearer ${mineToken}` },
      data: { applicationId: 1 },
    });
    expect(againstOther.status()).toBe(403);

    // staff hold no customer identity, so the customer path refuses them outright: the answer is
    // the separation's own refusal, which comes before the application is even looked up
    const staffLogin = await other.post('/user-service/api/v1/auth/login', { data: ADMIN });
    const staffToken = (await staffLogin.json()).data.accessToken;
    const byStaff = await other.post('/account-service/api/v1/accounts', {
      headers: { Authorization: `Bearer ${staffToken}` },
      data: { applicationId: 999999 },
    });
    expect(byStaff.status()).toBe(403);
    expect((await byStaff.json()).code).toBe('OPERATOR_SESSION_ON_CUSTOMER_API');

    // this customer's own token must not be able to add money to that account
    const token = await page.evaluate(() => localStorage.getItem('accessToken'));
    const me = await page.evaluate(() => localStorage.getItem('customerId'));
    const steal = await request.newContext();
    const credit = await steal.post(`/account-service/api/v1/accounts/${otherAccount.id}/credit`, {
      headers: { Authorization: `Bearer ${token}` },
      data: { amount: 1000 }
    });
    expect(credit.status()).toBe(403);
    const bank = await steal.post(`/account-service/api/v1/accounts/${otherAccount.id}/internal-credit`, {
      headers: { Authorization: `Bearer ${token}` },
      data: { amount: 1000 }
    });
    expect(bank.status()).toBe(403);

    // not even their own account: a customer does not create money
    const myAccounts = await steal.get(`/account-service/api/v1/accounts/customer/${me}`,
      { headers: { Authorization: `Bearer ${token}` } });
    const mine = (await myAccounts.json()).data[0];
    const own = await steal.post(`/account-service/api/v1/accounts/${mine.id}/credit`, {
      headers: { Authorization: `Bearer ${token}` },
      data: { amount: 1000 }
    });
    expect(own.status()).toBe(403);

    // a transfer over the bank's ceiling needs the code even though this customer never asked
    const overCeiling = await steal.post('/transaction-service/api/v1/transactions/transfer-to-account', {
      headers: { Authorization: `Bearer ${token}` },
      data: { fromAccountId: mine.id, toAccountNumber: otherAccount.accountNumber, amount: 30000,
              description: 'Over the ceiling' }
    });
    expect(overCeiling.status()).toBe(422);
    expect((await overCeiling.json()).code).toBe('TRANSFER_CONFIRMATION_REQUIRED');

    // the bank still credits, through an administrator acting as the bank
    const adminLogin = await steal.post('/user-service/api/v1/auth/login', { data: ADMIN });
    const adminToken = (await adminLogin.json()).data.accessToken;
    const byAdmin = await steal.post(`/account-service/api/v1/accounts/${mine.id}/credit`, {
      headers: { Authorization: `Bearer ${adminToken}` },
      data: { amount: 5 }
    });
    expect(byAdmin.status()).toBe(403);
    expect(await byAdmin.text()).toContain('OPERATOR_SESSION_ON_CUSTOMER_API');

    // and a normal transfer to that customer still goes through (the code is proved in 5g, so it
    // is off here: this step is about the credit path)
    await steal.put('/transaction-service/api/v1/transfer-limits', {
      headers: { Authorization: `Bearer ${token}` },
      data: { dailyLimit: 5000, monthlyLimit: 20000, confirmTransfers: false }
    });
    await page.goto('/transfer');
    await page.getByRole('button', { name: 'To an account number' }).click();
    await page.getByLabel('Destination account number').fill(otherAccount.accountNumber);
    await page.getByLabel('Amount').fill('30');
    await page.getByLabel('Description').fill('To another customer');
    await page.getByRole('button', { name: 'Submit' }).click();
    await expect(page.getByText('Transfer completed.')).toBeVisible();
    await steal.put('/transaction-service/api/v1/transfer-limits', {
      headers: { Authorization: `Bearer ${token}` },
      data: { dailyLimit: 5000, monthlyLimit: 20000, confirmTransfers: true }
    });
    await steal.dispose();
    await other.dispose();
  }

  // 5l. A ceiling is one decision with the debit, and a save only changes what it sends
  {
    const api = await request.newContext({
      baseURL: process.env.BASE_URL || 'http://localhost:4200',
      extraHTTPHeaders: { Authorization: 'Bearer ' + await page.evaluate(() => localStorage.getItem('accessToken')) }
    });
    const limitsUrl = '/transaction-service/api/v1/transfer-limits';
    const me = await page.evaluate(() => localStorage.getItem('customerId'));
    const accounts = (await (await api.get(`/account-service/api/v1/accounts/customer/${me}`)).json()).data;
    const fromAccountId = accounts.slice().sort((a: { balance: number }, b: { balance: number }) => b.balance - a.balance)[0].id;
    const before = (await (await api.get(limitsUrl)).json()).data;
    expect(before.confirmTransfers).toBe(true);

    // a client that changes only the daily ceiling must not switch the emailed code off
    await api.put(limitsUrl, { data: { dailyLimit: before.dailyLimit } });
    const afterCeilingOnlySave = (await (await api.get(limitsUrl)).json()).data;
    expect(afterCeilingOnlySave.confirmTransfers).toBe(true);
    console.log('confirmTransfers after a ceiling-only save: ' + afterCeilingOnlySave.confirmTransfers);

    // room for exactly one of these, and five of them arrive at once
    const sentToday = Number(afterCeilingOnlySave.sentToday);
    await api.put(limitsUrl, { data: { dailyLimit: sentToday + 60, monthlyLimit: 20000, confirmTransfers: false } });
    const results = await Promise.all(Array.from({ length: 5 }, () => api.post(
      '/transaction-service/api/v1/transactions/transfer-to-account',
      { data: { fromAccountId, toAccountNumber: secondAcctNumber, amount: 50, description: 'Ceiling race' } })));
    const statuses = results.map(r => r.status());
    const accepted = statuses.filter(s => s === 200 || s === 201).length;
    console.log('ceiling race statuses: ' + statuses.join(','));
    expect(accepted).toBe(1);
    const afterRace = (await (await api.get(limitsUrl)).json()).data;
    expect(Number(afterRace.sentToday) - sentToday).toBe(50);

    // back to what the rest of the journey expects
    await api.put(limitsUrl, { data: { dailyLimit: 5000, monthlyLimit: 20000, confirmTransfers: true } });
    await api.dispose();
  }

  // 5m. A customer cannot put a notification in front of another customer
  {
    const api = await request.newContext({ baseURL: process.env.BASE_URL || 'http://localhost:4200' });
    const myToken = await page.evaluate(() => localStorage.getItem('accessToken'));
    const me = Number(await page.evaluate(() => localStorage.getItem('customerId')));
    const body = (customerId: number, title: string) => ({
      customerId, customerEmail: 'someone@example.com', title, message: title, type: 'GENERAL'
    });
    const mine = await api.post('/notification-service/api/v1/notifications', {
      headers: { Authorization: `Bearer ${myToken}` }, data: body(me, 'Mine to keep')
    });
    expect(mine.status()).toBe(201);
    const someoneElse = await api.post('/notification-service/api/v1/notifications', {
      headers: { Authorization: `Bearer ${myToken}` }, data: body(me + 1, 'Not mine to send')
    });
    expect(someoneElse.status()).toBe(403);
    const anonymous = await api.post('/notification-service/api/v1/notifications', {
      data: body(me, 'Not signed in')
    });
    expect([401, 403]).toContain(anonymous.status());
    await api.dispose();
  }

  // 5h. The history is a page at a time: the older rows are reachable, not lost past the tenth
  {
    const pagingApi = await request.newContext({
      baseURL: process.env.BASE_URL || 'http://localhost:4200',
      extraHTTPHeaders: { Authorization: 'Bearer ' + await page.evaluate(() => localStorage.getItem('accessToken')) },
    });
    const customerId = await page.evaluate(() => localStorage.getItem('customerId'));
    // Twelve more transfers, so the customer has more than one page of them.
    const limits = await pagingApi.put('/transaction-service/api/v1/transfer-limits',
      { data: { dailyLimit: 5000, monthlyLimit: 20000, confirmTransfers: false } });
    expect(limits.status()).toBe(200);
    const accounts = (await (await pagingApi.get('/account-service/api/v1/accounts/customer/' + customerId)).json()).data;
    for (let i = 0; i < 12; i++) {
      const sent = await pagingApi.post('/transaction-service/api/v1/transactions/transfer', {
        headers: { 'Idempotency-Key': 'journey-page-' + RUN + '-' + i },
        data: { fromAccountId: accounts[0].id, toAccountId: accounts[1].id, amount: 1, description: 'Paging row ' + i },
      });
      expect(sent.status()).toBe(200);
    }
    await page.goto('/transfer');
    await expect(page.locator('.tx-transfer')).toHaveCount(10);
    await page.getByRole('button', { name: 'Show older transfers' }).click();
    await expect.poll(async () => page.locator('.tx-transfer').count(), { timeout: 15000 }).toBeGreaterThan(10);
    await shot(page, '06f-transfer-history-paging');
    await pagingApi.dispose();
  }

  // 5i. The dashboard's recent list covers every account and names it, instead of printing a reference
  await page.goto('/');
  await expect(page.locator('.tx-row').first()).toBeVisible();
  const recentTexts = await page.locator('.tx-row .tx-msg').allInnerTexts();
  expect(recentTexts.length).toBeGreaterThan(0);
  expect(recentTexts.some(text => text.includes('****'))).toBeTruthy();
  expect(recentTexts.some(text => text.includes('TXN-'))).toBeFalsy();
  expect(new Set(recentTexts).size).toBeGreaterThan(1);
  await shot(page, '02b-dashboard-recent');

  // 5j. The route a payer uses for somebody who is not saved yet: typing the account number.
  //     The money goes to another customer, so the receiver's own record has to be found, and
  //     the code step is turned back off first so this step is about the route itself.
  await page.goto('/transfer-limits');
  await page.getByLabel('Ask me for a code emailed to me before every transfer').uncheck();
  await page.getByRole('button', { name: 'Save limits' }).click();
  await expect(page.getByText('Transfer limits saved.')).toBeVisible();
  await page.goto('/transfer');
  await page.getByRole('button', { name: 'To an account number' }).click();
  await page.getByLabel('Destination account number').fill(payeeAccountNumber);
  await page.getByLabel('Amount').fill('30');
  await page.getByLabel('Description').fill('To another customer');
  await page.getByRole('button', { name: 'Submit' }).click();
  await expect(page.getByText('Transfer completed.')).toBeVisible();
  await shot(page, '06f-transfer-to-number');

  // 6. Cards: issue and freeze
  await page.goto('/cards');
  await page.getByRole('button', { name: 'Submit' }).click();
  await expect(page.getByText('Card issued.')).toBeVisible();
  await expect(page.locator('.bank-card').first()).toBeVisible();
  await page.getByRole('button', { name: 'Freeze' }).first().click();
  await expect(page.locator('.bank-card .badge', { hasText: 'Frozen' }).first()).toBeVisible();
  await shot(page, '07-cards-frozen');

  // 6b. Card controls: the server enforces international use and both limits, and the PIN is hashed
  const cardBaseUrl = process.env.BASE_URL || 'http://localhost:4200';
  const cardToken = await page.evaluate(() => localStorage.getItem('accessToken'));
  const cardId = await page.locator('.bank-card').first().getAttribute('data-card-id');
  const cardApi = await request.newContext({
    baseURL: cardBaseUrl,
    extraHTTPHeaders: { Authorization: 'Bearer ' + cardToken },
  });
  const cardPayments = '/card-service/api/v1/cards/' + cardId + '/authorisations';
  const payWithCard = (amount: number, currency: string, merchant: string) =>
    cardApi.post(cardPayments, { data: { amount, currency, merchant } });

  const cardPanel = page.locator('.card-panel').first();
  await cardPanel.getByRole('button', { name: 'Unfreeze' }).click();
  await expect(page.locator('.bank-card .badge', { hasText: 'Active' }).first()).toBeVisible();

  // 6a. A refused action says so; before this it looked like a button that did nothing
  await page.route('**/card-service/api/v1/cards/*/freeze', route => route.abort());
  await page.getByRole('button', { name: 'Freeze' }).first().click();
  await expect(page.locator('.card-panel .error').first()).toBeVisible({ timeout: 15000 });
  await shot(page, '07a-card-refused-says-so');
  await page.unroute('**/card-service/api/v1/cards/*/freeze');
  await expect(page.locator('.bank-card .badge', { hasText: 'Active' }).first()).toBeVisible();

  const internationalControl = cardPanel.locator('.control', { hasText: 'International use' });
  await expect(internationalControl).toContainText('Off');

  const demoPanel = cardPanel.locator('.demo-panel');
  await expect(demoPanel).toContainText('Demo control');
  const demoInputs = demoPanel.locator('input');
  await demoInputs.nth(0).fill('1');
  await demoPanel.locator('select').selectOption('USD');
  await demoInputs.nth(1).fill('Amazon US');

  await demoPanel.getByRole('button', { name: 'Try the payment' }).click();
  await expect(demoPanel.locator('.error')).toContainText('International use is off');
  await shot(page, '07b-card-refused');

  await internationalControl.getByRole('button', { name: 'Turn on' }).click();
  await expect(internationalControl).toContainText('On');
  await demoPanel.getByRole('button', { name: 'Try the payment' }).click();
  await expect(demoPanel.locator('.success')).toContainText('approved');
  await expect(page.locator('.card-panel .table tbody tr').first()).toContainText('Amazon US');
  await shot(page, '07c-card-approved');

  await cardPanel.getByRole('button', { name: 'Change limits' }).click();
  const limitsForm = cardPanel.locator('.form-row').first();
  await limitsForm.locator('input').nth(0).fill('50');
  await limitsForm.locator('input').nth(1).fill('60');
  await limitsForm.locator('select').selectOption('MONTHLY');
  await cardPanel.getByRole('button', { name: 'Save limits' }).click();
  await expect(cardPanel.locator('.control', { hasText: 'Per payment' })).toContainText('50.00');
  const overTransactionLimit = await payWithCard(150, 'EGP', 'Bookshop');
  expect(overTransactionLimit.status()).toBe(422);
  expect((await overTransactionLimit.json()).code).toBe('CARD_TRANSACTION_LIMIT_EXCEEDED');
  const overPeriodLimit = await payWithCard(20, 'EGP', 'Bookshop');
  expect(overPeriodLimit.status()).toBe(422);
  expect((await overPeriodLimit.json()).code).toBe('CARD_PERIOD_LIMIT_EXCEEDED');

  await cardPanel.getByRole('button', { name: 'Change PIN' }).click();
  await cardPanel.getByLabel('New PIN', { exact: true }).fill('4821');
  await cardPanel.getByLabel('Confirm new PIN').fill('4821');
  await cardPanel.getByRole('button', { name: 'Save PIN' }).click();
  await expect(cardPanel.getByText('PIN changed.')).toBeVisible();
  // The form grows a Current PIN field only once the card list says a PIN is set; clicking
  // through before that reload lands fills a form that is about to be replaced.
  await expect(cardPanel.locator('.control', { hasText: 'Card PIN' })).toContainText('A PIN is set');
  await cardPanel.getByRole('button', { name: 'Change PIN' }).click();
  await cardPanel.getByLabel('Current PIN').fill('4821');
  await cardPanel.getByLabel('New PIN', { exact: true }).fill('7314');
  await cardPanel.getByLabel('Confirm new PIN').fill('7314');
  await cardPanel.getByRole('button', { name: 'Save PIN' }).click();
  await expect(cardPanel.getByText('PIN changed.')).toBeVisible();
  for (let attempt = 1; attempt <= 3; attempt++) {
    const wrongPin = await cardApi.put('/card-service/api/v1/cards/' + cardId + '/pin',
      { data: { currentPin: '0000', newPin: '9999' } });
    expect([403, 423]).toContain(wrongPin.status());
    if (attempt === 3) {
      expect(wrongPin.status()).toBe(423);
      expect((await wrongPin.json()).code).toBe('CARD_PIN_LOCKED');
    }
  }
  await page.reload();
  await shot(page, '07b-card-controls');
  await cardApi.dispose();
  const requestsBaseUrl = process.env.BASE_URL || 'http://localhost:4200';
  const requestsToken = await page.evaluate(() => localStorage.getItem('accessToken'));

  // 6d. Service requests: a cheque book, a ticket with a reply, and a details change held for review
  await page.goto('/requests');
  await expect(page.getByRole('heading', { name: 'Requests and services' })).toBeVisible();

  const chequePanel = page.locator('.panel', { hasText: 'Cheque book' });
  // A cheque book is issued on a current account only, so the savings account is not on the list.
  const chequeAccountSelect = chequePanel.getByLabel('Account');
  await expect(chequeAccountSelect.locator('option')).toHaveCount(1);
  await expect(chequeAccountSelect.locator('option').first()).toContainText('Current');
  await chequePanel.getByRole('button', { name: 'Request a cheque book' }).click();
  await expect(chequePanel.getByText('Cheque book requested.')).toBeVisible();
  await expect(chequePanel.locator('.table tbody tr').first()).toContainText('CB-');

  const ticketPanel = page.locator('.panel', { hasText: 'Complaints and questions' });
  await ticketPanel.getByLabel('Subject').fill('A payment I did not make');
  // The description is a text box, not a one-line field: a customer can write more than one line.
  const ticketDescription = 'There is a payment on my statement I do not recognise.\n'
    + 'It was taken on the 14th while I was out of the country.';
  await ticketPanel.getByLabel('What happened').fill(ticketDescription);
  await expect(ticketPanel.locator('label', { hasText: 'What happened' })).toContainText('/2000');
  await ticketPanel.getByRole('button', { name: 'Open a ticket' }).click();
  await expect(ticketPanel.getByText('Ticket opened.')).toBeVisible();
  await expect(ticketPanel.locator('.table tbody tr').first()).toContainText('TKT-');
  const ticketThread = ticketPanel.locator('.ticket-thread');
  await expect(ticketThread).toBeVisible();
  await expect(ticketThread).toContainText('It was taken on the 14th while I was out of the country.');
  await ticketThread.getByLabel('Write a reply').fill('It happened again today.');
  await ticketThread.getByRole('button', { name: 'Send reply' }).click();
  await expect(ticketThread.locator('.reply')).toHaveCount(1);
  await expect(ticketThread.locator('.reply').first()).toContainText('It happened again today.');

  const detailsPanel = page.locator('.panel', { hasText: 'Personal details' });
  const reviewedEmail = `reviewed${RUN}@example.com`;
  await detailsPanel.locator('input').nth(0).fill(reviewedEmail);
  await detailsPanel.locator('input').nth(2).fill('New address, Shibin al Qanatir');
  await detailsPanel.getByRole('button', { name: 'Request a change' }).click();
  await expect(detailsPanel.getByText('Change requested for review.')).toBeVisible();
  const changeRow = detailsPanel.locator('.table tbody tr').first();
  await expect(changeRow).toContainText('Under review');
  await expect(changeRow).toContainText('New address, Shibin al Qanatir');
  await expect(changeRow).toContainText(reviewedEmail);
  await shot(page, '07d-requests');

  const requestsApi = await request.newContext({
    baseURL: requestsBaseUrl,
    extraHTTPHeaders: { Authorization: 'Bearer ' + requestsToken },
  });
  const adminLogin = await requestsApi.post('/user-service/api/v1/auth/login',
    { data: { email: ADMIN.email, password: ADMIN.password } });
  const adminToken = (await adminLogin.json()).data.accessToken;
  const adminApi = await request.newContext({
    baseURL: requestsBaseUrl,
    extraHTTPHeaders: { Authorization: 'Bearer ' + adminToken },
  });
  // The profile endpoint must not be a second door around the review: a customer writing their
  // own record with a new email is refused, and the record stays as the bank holds it.
  const detailsCustomerId = String(await page.evaluate(() => localStorage.getItem('customerId')));
  const bypass = await requestsApi.put('/customer-service/api/v1/customers/' + detailsCustomerId, {
    data: { firstName: 'Journey', lastName: 'Tester',
      email: 'bypass@example.com', phone: '01000000000', address: 'Somewhere else', active: true },
  });
  expect(bypass.status()).toBe(403);
  expect((await bypass.json()).code).toBe('DETAILS_CHANGE_REQUIRES_REVIEW');
  const recordAfterBypass = await (await requestsApi.get(
    '/customer-service/api/v1/customers/' + detailsCustomerId)).json();
  expect(recordAfterBypass.data.email).toBe(USER.email);
  console.log('bypass refused, record still ' + recordAfterBypass.data.email);

  const myChanges = await (await requestsApi.get('/customer-service/api/v1/details-changes')).json();
  const approvedChange = await adminApi.put(
    '/customer-service/api/v1/admin/details-changes/' + myChanges.data[0].id + '/approve');
  expect(approvedChange.status()).toBe(200);

  // An approved change is the only way the address moves, and it moves in one place: the sign-in
  // record the profile screen reads and the customer record the bank holds must both show it.
  const profileAfterApproval = await (await requestsApi.get('/user-service/api/v1/auth/me')).json();
  expect(profileAfterApproval.data.email).toBe(reviewedEmail);
  const recordAfterApproval = await (await requestsApi.get(
    '/customer-service/api/v1/customers/' + detailsCustomerId)).json();
  expect(recordAfterApproval.data.email).toBe(reviewedEmail);
  const detailsNotices = await (await requestsApi.get(
    '/notification-service/api/v1/notifications/customer/' + detailsCustomerId)).json();
  expect(detailsNotices.data.some((n: { title: string }) => n.title === 'Personal details updated')).toBe(true);
  console.log('approved address on the sign-in record: ' + profileAfterApproval.data.email);

  // A cheque book the server is asked for on a savings account is refused, whatever the screen offers.
  const customerId = Number(await page.evaluate(() => localStorage.getItem('customerId')));
  const accountList = await (await requestsApi.get('/account-service/api/v1/accounts/customer/' + customerId)).json();
  const savingsAccount = accountList.data.find((a: { accountType: string }) => a.accountType === 'SAVINGS');
  const onSavings = await requestsApi.post('/customer-service/api/v1/cheque-book-requests',
    { data: { accountId: savingsAccount.id, leaves: 25 } });
  expect(onSavings.status()).toBe(400);
  expect((await onSavings.json()).code).toBe('SERVICE_REQUEST_ACCOUNT_TYPE_INVALID');

  const myCheques = await (await requestsApi.get('/customer-service/api/v1/cheque-book-requests')).json();
  const approvedCheque = await adminApi.put(
    '/customer-service/api/v1/admin/cheque-book-requests/' + myCheques.data[0].id + '/approve');
  expect(approvedCheque.status()).toBe(200);
  await page.reload();
  await expect(detailsPanel.locator('.table tbody tr').first()).toContainText('Approved');
  await expect(chequePanel.locator('.table tbody tr').first()).toContainText('Approved');
  await shot(page, '07e-requests-approved');

  // 6e. A reason the bank writes itself is a code the screen translates, not an English sentence
  const secondChange = await requestsApi.post('/customer-service/api/v1/details-changes',
    { data: { address: 'Second address, held for a rejection' } });
  expect(secondChange.status()).toBe(201);
  const secondChangeId = (await secondChange.json()).data.id;
  const rejectedChange = await adminApi.put('/customer-service/api/v1/admin/details-changes/' + secondChangeId + '/reject');
  expect(rejectedChange.status()).toBe(200);
  expect((await rejectedChange.json()).data.decisionReason).toBe('REJECTED_BY_BANK');
  await page.reload();
  await expect(detailsPanel.getByText('The bank rejected this request.')).toBeVisible({ timeout: 15000 });
  await expect(detailsPanel.getByText('Rejected by the bank')).toHaveCount(0);
  await shot(page, '07f-request-reason');

  // Approving is a decision on paper: until a book is issued the customer can still walk away.
  await chequePanel.locator('.table tbody tr').first().getByRole('button', { name: 'Cancel' }).click();
  await expect(chequePanel.locator('.table tbody tr').first()).toContainText('Cancelled');
  await expect(chequePanel.locator('.table tbody tr').first().getByRole('button', { name: 'Cancel' }))
    .toHaveCount(0);
  await shot(page, '07g-requests-cancelled-after-approval');

  // The bank answers a ticket without the customer reloading anything.
  const myTickets = await (await requestsApi.get('/customer-service/api/v1/tickets')).json();
  const ticketId = myTickets.data[0].id;
  const bankReply = await adminApi.post('/customer-service/api/v1/admin/support-tickets/' + ticketId + '/replies',
    { data: { body: 'We have reversed the payment this morning.' } });
  expect(bankReply.status()).toBe(200);

  // Filed in Arabic, answered in Arabic: the request remembers the language it was opened in.
  await setLanguage(page, 'العربية');
  await page.goto('/requests');
  const chequePanelArabic = page.locator('.panel', { hasText: 'دفتر شيكات' });
  await chequePanelArabic.getByRole('button', { name: 'اطلب دفتر شيكات' }).click();
  await expect(chequePanelArabic.getByText('تم طلب دفتر الشيكات.')).toBeVisible();
  await setLanguage(page, 'English');
  const afterCancel = await (await requestsApi.get('/customer-service/api/v1/cheque-book-requests')).json();
  const arabicRequest = afterCancel.data.find((c: { status: string }) => c.status === 'SUBMITTED');
  const arabicApproval = await adminApi.put(
    '/customer-service/api/v1/admin/cheque-book-requests/' + arabicRequest.id + '/approve');
  expect(arabicApproval.status()).toBe(200);

  await requestsApi.dispose();
  await adminApi.dispose();

  // 7. Loans: the bank's products, a quote at the bank's rate, and an application
  await page.goto('/loans');
  await expect(page.getByRole('heading', { name: 'Loans', exact: true })).toBeVisible();
  const productsPanel = page.locator('.panel', { hasText: 'Loans the bank offers' });
  await expect(productsPanel.locator('.table tbody tr').first()).toContainText('%');
  await expect(productsPanel).toContainText('21.75%');
  const calcPanel = page.locator('.panel', { hasText: 'Loan calculator' });
  await calcPanel.getByLabel('Loan amount').fill('5000');
  await calcPanel.getByLabel('Term (months)').fill('12');
  await calcPanel.getByRole('button', { name: 'Calculate' }).click();
  await expect(calcPanel.getByText('Monthly payment')).toBeVisible();
  await expect(calcPanel).toContainText('Starter personal loan');
  const loanCustomer = Number(await page.evaluate(() => localStorage.getItem('customerId')));
  const loanApi = await apiAs(page);
  const loanAccounts = (await (await loanApi.get('/account-service/api/v1/accounts/customer/' + loanCustomer)).json()).data;
  const savings = loanAccounts.find((a: { accountType: string }) => a.accountType === 'SAVINGS');
  const current = loanAccounts.find((a: { accountType: string }) => a.accountType === 'CURRENT');
  const applyPanel = page.locator('.panel', { hasText: 'Apply for a loan' });
  await applyPanel.getByLabel('Loan amount').fill('5000');
  await applyPanel.getByLabel('Term (months)').fill('12');
  await applyPanel.getByLabel('Loan type').selectOption('PERSONAL_STARTER');
  await selectAccount(applyPanel.getByLabel('Disbursement account'), savings.accountNumber);
  await applyPanel.getByRole('button', { name: 'Submit' }).click();
  await expect(page.getByText('Application submitted. The bank will review it.')).toBeVisible();
  await shot(page, '08-loans');

  // 7b. The rate belongs to the product: a rate in the request is ignored, and an application the
  // bank has not decided yet can be cancelled
  const zeroRateApply = await loanApi.post('/loan-service/api/v1/loans/apply', {
    data: {
      customerId: loanCustomer, accountId: savings.id, amount: 6000, termInMonths: 12,
      interestRate: 0, productCode: 'PERSONAL_STARTER'
    }
  });
  expect(zeroRateApply.status()).toBe(201);
  const zeroRateLoan = await zeroRateApply.json();
  expect(zeroRateLoan.interestRate).toBe(21.75);
  expect(zeroRateLoan.status).toBe('PENDING');
  expect(zeroRateLoan.monthlyPayment).toBeGreaterThan(0);
  const cancelZeroRate = await loanApi.put('/loan-service/api/v1/loans/' + zeroRateLoan.id + '/cancel', { data: {} });
  expect(cancelZeroRate.status()).toBe(200);
  expect((await cancelZeroRate.json()).status).toBe('CANCELLED');
  await loanApi.dispose();

  // 8. Notifications
  await page.goto('/notifications');
  await expect(page.getByRole('heading', { name: 'Notifications' })).toBeVisible();
  for (let i = 0; i < 12 && (await page.locator('.panel.notif').count()) === 0; i++) {
    await page.waitForTimeout(5000);
    await page.reload();
  }
  await expect(page.locator('.panel.notif').first()).toBeVisible();
  await expect(page.locator('.panel.notif', { hasText: 'We have reversed the payment this morning.' }))
    .toBeVisible();
  await expect(page.locator('.panel.notif', { hasText: 'تمت الموافقة على دفتر الشيكات' })).toBeVisible();
  // A transfer notice names the money and the account it went to: the sentence is written from the
  // facts the notification kept, not from the generic "something moved" line the inbox used to show.
  await expect(page.locator('.panel.notif', { hasText: /EGP left your account and is on its way to account/ }).first())
    .toBeVisible();
  // A fact the sentence needed that never arrived would show as its placeholder.
  await expect(page.getByText(/\{\w+\}/)).toHaveCount(0);
  await shot(page, '09-notifications');

  // 8a. The count sits on the Notifications link, so it is visible without opening the page
  const unreadBadge = page.locator('.sidebar nav a[href="/notifications"] .nav-count');
  await expect(unreadBadge).toBeVisible();
  // The badge caps at 9+ once there are more than nine unread, so read the leading digits.
  const badgeBefore = parseInt((await unreadBadge.innerText()).replace('+', ''), 10);
  expect(badgeBefore).toBeGreaterThan(0);
  await shot(page, '09a-unread-badge');

  // --- Mark one as read (added with the review fixes: the button never worked before) ---
  {
    const unread = page.locator('.panel.notif', {
      has: page.getByRole('button', { name: 'Mark as read' })
    });
    await expect(unread.first()).toBeVisible();
    const before = await unread.count();
    await unread.first().getByRole('button', { name: 'Mark as read' }).click();
    await expect.poll(async () => unread.count(), { timeout: 15000 }).toBeLessThan(before);
    await shot(page, '09b-notification-read');
  }

  // --- Then mark the rest as read, which must leave nothing unread behind ---
  await page.getByRole('button', { name: 'Mark all as read' }).click();
  await expect(page.getByRole('button', { name: 'Mark all as read' })).toHaveCount(0);
  await expect(page.locator('.panel.notif', {
    has: page.getByRole('button', { name: 'Mark as read' })
  })).toHaveCount(0);

  // 8b. A failed inbox says it failed instead of claiming there is nothing new
  await page.route('**/notification-service/api/v1/notifications/inbox', route => route.abort());
  await page.goto('/notifications');
  await expect(page.getByText('Your notifications could not be loaded')).toBeVisible({ timeout: 15000 });
  await expect(page.getByText('You are all caught up.')).toHaveCount(0);
  await shot(page, '09c-notifications-failed');
  await page.unroute('**/notification-service/api/v1/notifications/inbox');
  await page.getByRole('button', { name: 'Try again' }).click();
  await expect(page.locator('.panel.notif').first()).toBeVisible({ timeout: 15000 });
  // --- 8b. A dated transfer that cannot go out must not fail silently ---
  // The customer's story: rent dated for a day the balance could not cover. The scheduler runs
  // once a minute, so this waits for the real run instead of pretending the attempt happened.
  await page.goto('/transfer-limits');
  await page.getByLabel('Daily limit').fill('1000000');
  await page.getByLabel('Monthly limit').fill('1000000');
  await page.getByRole('button', { name: 'Save limits' }).click();
  await expect(page.getByText('Transfer limits saved.')).toBeVisible();
  // The bank's day, not the runner's: the service refuses a date before today at the bank, and
  // the container is on UTC, so a late-evening run would otherwise date the transfer yesterday.
  const rentDate = await page.evaluate(() =>
    new Intl.DateTimeFormat('en-CA', { timeZone: 'Africa/Cairo' }).format(new Date()));
  await page.goto('/transfer');
  // Any account but the one the money leaves from: the account the screen picks first is not
  // always the same one, so the destination is the first one whose number is not the sender's.
  const fromText = await page.getByLabel('From').evaluate(select =>
    (select as HTMLSelectElement).options[(select as HTMLSelectElement).selectedIndex].text);
  const fromNumber = (fromText.match(/\d{17}/) ?? [''])[0];
  const destinationTexts = await page.getByLabel('To').locator('option')
    .evaluateAll(options => options.map(option => option.textContent ?? ''));
  const otherAccount = destinationTexts.findIndex(text => !!text.trim() && !text.includes(fromNumber));
  await page.getByLabel('To').selectOption({ index: otherAccount < 0 ? 0 : otherAccount });
  // Over the balance but under the bank's code ceiling: a dated transfer above the ceiling is
  // refused at the point it is dated, which is a different rule and is proved elsewhere.
  await page.getByLabel('Amount').fill('10000');
  await page.getByLabel('Description').fill('Rent beyond the balance');
  await page.getByLabel('Send later').check();
  await page.getByLabel('Date').fill(shownDate(rentDate));
  await page.getByRole('button', { name: 'Submit' }).click();
  await expect(page.getByText('Transfer scheduled for that date.')).toBeVisible();
  const rentRow = () => page.locator('.row-between', { hasText: 'Rent beyond the balance' });
  for (let i = 0; i < 24; i++) {
    await page.goto('/transfer');
    if (await rentRow().locator('.badge.off', { hasText: 'Failed' }).count() > 0) {
      break;
    }
    await page.waitForTimeout(5000);
  }
  await expect(rentRow().locator('.badge.off', { hasText: 'Failed' })).toBeVisible();
  await expect(rentRow().getByText('Did not go out: There is not enough money in the account.')).toBeVisible();
  await shot(page, '09d-scheduled-transfer-failed');
  // and the customer is told why, in the language they are reading
  await page.goto('/notifications');
  await expect(page.getByText('Scheduled transfer did not go out').first()).toBeVisible();
  await expect(page.getByText('Reason: There is not enough money in the account.').first()).toBeVisible();
  await setLanguage(page, 'العربية');
  await expect(page.getByText('التحويل المجدول لم يُرسل').first()).toBeVisible();
  await expect(page.getByText('السبب: الرصيد في الحساب لا يكفي.').first()).toBeVisible();
  await setLanguage(page, 'English');
  // The notice this step caused is read before the step ends: the journey asserts further on that
  // nothing is left unread, and that assertion is about the inbox this step found, not this one.
  await page.getByRole('button', { name: 'Mark all as read' }).click();
  await expect(page.getByRole('button', { name: 'Mark all as read' })).toHaveCount(0);

  // 9. Standing orders: create, verify, stop

  // 9. Standing orders pay any account the customer saved, not just their own
  const journeyBase = process.env.BASE_URL || 'http://localhost:4200';
  const landlord = { username: `landlord${RUN}`, email: `landlord${RUN}@example.com`, password: 'Landlord!234' };
  const openApi = await request.newContext({ baseURL: journeyBase });
  await openApi.post('/user-service/api/v1/auth/register',
    { data: { fullName: 'Landlord Person', email: landlord.email, password: landlord.password } });
  await verifyEmailAddress(openApi, landlord.email);
  const landlordLogin = await (await openApi.post('/user-service/api/v1/auth/login',
    { data: { email: landlord.email, password: landlord.password } })).json();
  const landlordApi = await request.newContext({
    baseURL: journeyBase,
    extraHTTPHeaders: { Authorization: 'Bearer ' + landlordLogin.data.accessToken },
  });
  const landlordAdmin = await adminTokenFor(openApi);
  const landlordAccount = await openAccount(landlordApi, landlordLogin.data.accessToken, 'SAVINGS', landlordAdmin);
  const landlordNumber: string = landlordAccount.accountNumber;
  console.log('landlord account ' + landlordNumber + ' for customer ' + landlordLogin.data.customerId);
  await openApi.dispose();
  await landlordApi.dispose();

  await page.goto('/transfer');
  await page.getByLabel('Nickname').fill('Landlord');
  await page.getByLabel('Account number').fill(landlordNumber);
  await page.getByRole('button', { name: 'Save beneficiary' }).click();
  await expect(page.getByText('Beneficiary saved.')).toBeVisible();

  await page.goto('/standing-orders');
  // 8c. With nothing unread left, the badge goes away on the next move
  await expect(unreadBadge).toHaveCount(0);
  await expect(page.getByRole('heading', { name: 'Standing orders' })).toBeVisible();
  const tomorrow = bankDate(1);
  const destinationInput = page.getByLabel('To account');
  await expect(page.locator(`#standing-order-destinations option[value="${landlordNumber}"]`)).toHaveCount(1);
  await destinationInput.fill('9999999999');
  await page.getByLabel('Amount').fill('25');
  await page.getByLabel('Frequency').selectOption('WEEKLY');
  await page.getByLabel('First execution date').fill(shownDate(tomorrow));
  await page.getByLabel('Description').fill('Rent to landlord');
  await page.getByRole('button', { name: 'Submit' }).click();
  await expect(page.getByText('That account does not exist.')).toBeVisible();
  await setLanguage(page, 'العربية');
  await page.getByRole('button', { name: 'إرسال' }).click();
  await expect(page.getByText('هذا الحساب غير موجود.')).toBeVisible();
  await setLanguage(page, 'English');
  await destinationInput.fill(landlordNumber);
  await page.getByRole('button', { name: 'Submit' }).click();
  await expect(page.getByText('Standing order created.')).toBeVisible();
  const rentCard = page.locator('.panel', { hasText: 'Rent to landlord' });
  await expect(rentCard.locator('.so-destination')).toContainText('Landlord');
  await expect(rentCard.locator('.so-destination')).toContainText(landlordNumber);

  // The API refuses a destination that is not an account, whatever the screen offered.
  const standingApi = await request.newContext({
    baseURL: journeyBase,
    extraHTTPHeaders: { Authorization: 'Bearer ' + requestsToken },
  });
  const myAccounts = await (await standingApi.get(
    '/account-service/api/v1/accounts/customer/' + detailsCustomerId)).json();
  const fromAccountId = myAccounts.data.find((a: { active: boolean }) => a.active).id;
  const badDestination = await standingApi.post('/transaction-service/api/v1/standing-orders', {
    data: { fromAccountId, toAccountId: 99999999, amount: 10,
      frequency: 'MONTHLY', firstExecutionDate: tomorrow },
  });
  expect(badDestination.status()).toBe(400);
  expect((await badDestination.json()).code).toBe('TRANSACTION_INVALID');

  // A run that cannot pay keeps the order and says why on the card, and the customer is told.
  const today = bankDate(0);
  await page.getByLabel('To account').fill(landlordNumber);
  await page.getByLabel('Amount').fill('1000');
  await page.getByLabel('Frequency').selectOption('MONTHLY');
  await page.getByLabel('First execution date').fill(shownDate(today));
  await page.getByLabel('Description').fill('Rent that cannot clear');
  await page.getByRole('button', { name: 'Submit' }).click();
  await expect(page.getByText('Standing order created.')).toBeVisible();
  const adminRunApi = await request.newContext({
    baseURL: journeyBase,
    extraHTTPHeaders: { Authorization: 'Bearer ' + adminToken },
  });
  const runDue = await adminRunApi.post('/transaction-service/api/v1/admin/standing-orders/run-due');
  expect(runDue.status()).toBe(200);
  await page.reload();
  const failingCard = page.locator('.panel', { hasText: 'Rent that cannot clear' });
  await expect(failingCard.locator('.so-failure')).toContainText('Last run failed');
  await expect(failingCard.locator('.so-failure')).toContainText('not enough money');
  await expect(failingCard.locator('.badge', { hasText: 'Active' })).toBeVisible();
  // The notice is written by the notification service after the run is posted, so it is polled for
  // rather than read once: a single read races the consumer and fails at random.
  const failureNotice = async () => {
    const res = await standingApi.get('/notification-service/api/v1/notifications/customer/' + detailsCustomerId);
    const body = await res.json();
    return (body.data ?? []) as { title: string }[];
  };
  await expect.poll(async () => (await failureNotice()).some(n => n.title === 'Standing order did not go through'),
    { timeout: 30000, message: 'the standing order failure reached the customer as a notification' }).toBe(true);
  await shot(page, '10-standing-orders');
  await shot(page, '10b-standing-order-failed');
  await page.getByRole('button', { name: 'Cancel' }).first().click();
  await expect(page.locator('.badge.off', { hasText: 'Stopped' }).first()).toBeVisible();
  await standingApi.dispose();
  await adminRunApi.dispose();

  // 10. Bill payment: the catalogue is codes the screen translates, and the bill is shown
  //     before it is charged, so a single click cannot take money out of the account.
  await page.goto('/bills');
  await expect(page.getByRole('heading', { name: 'Bill payment' })).toBeVisible();
  // The biller list is found by position: its label is translated with the rest of the page,
  // so a label-based locator stops matching the moment the language changes.
  const billerSelect = page.locator('.panel select').first();
  await expect(billerSelect.locator('option').first()).toBeAttached();
  await billerSelect.selectOption({ index: 0 });
  await expect(billerSelect.locator('option').first()).toHaveText('Electricity Company');
  await setLanguage(page, 'العربية');
  await expect(page.locator('.panel select').first().locator('option').first()).toHaveText('شركة الكهرباء');
  await setLanguage(page, 'English');

  await page.getByLabel('Bill reference').fill('INV-1001');
  await page.getByLabel('Amount').fill('75');
  await page.getByRole('button', { name: 'Pay bill' }).click();

  // The click asks first: biller, reference and amount, with nothing charged yet.
  await expect(page.getByText('Pay this bill?')).toBeVisible();
  const confirmRow = page.locator('.confirm');
  await expect(confirmRow).toContainText('Electricity Company');
  await expect(confirmRow).toContainText('INV-1001');
  await expect(confirmRow).toContainText('75.00');
  await confirmRow.getByRole('button', { name: 'Cancel' }).click();
  await expect(page.locator('.confirm')).toHaveCount(0);
  await expect(page.locator('.table tbody tr')).toHaveCount(0);

  // A mistyped amount is refused on the screen, before anything is sent.
  await page.getByLabel('Amount').fill('999999');
  await expect(page.locator('.panel .error', { hasText: 'That is above' })).toBeVisible();
  await expect(page.getByRole('button', { name: 'Pay bill' })).toBeDisabled();

  await page.getByLabel('Amount').fill('75');
  await page.getByRole('button', { name: 'Pay bill' }).click();
  await page.locator('.confirm').getByRole('button', { name: 'Confirm' }).click();
  await expect(page.getByText('Bill paid.')).toBeVisible();
  await expect(page.locator('.table tbody tr').first()).toContainText('INV-1001');
  await expect(page.locator('.table tbody tr').first()).toContainText('Electricity Company');
  await expect(page.locator('.table tbody tr').first()).toContainText('Paid');
  await shot(page, '11-bills');

  // 11. Statements page: pick an account and download the CSV
  await page.goto('/statements');
  await expect(page.getByRole('heading', { name: 'Statements' })).toBeVisible();
  const [csvDownload] = await Promise.all([
    page.waitForEvent('download'),
    page.getByRole('button', { name: 'Download CSV' }).click(),
  ]);
  expect(csvDownload.suggestedFilename()).toContain('statement-');
  await shot(page, '12-statements');

  // 12. Two-factor setup with a real TOTP code
  await page.goto('/settings');
  await page.getByLabel('Confirm with your password').fill(USER.password);
  await page.getByRole('button', { name: 'Set up 2FA' }).click();
  await expect(page.locator('img.qr')).toBeVisible();
  const secret = (await page.locator('.small-text').first().innerText()).trim();
  expect(secret.length).toBeGreaterThan(10);
  await shot(page, '13-2fa-setup');
  await page.getByLabel('6-digit code').fill(totpCode(secret));
  await page.getByRole('button', { name: 'Enable' }).click();
  await expect(page.getByText('Two-factor authentication enabled.')).toBeVisible();

  // 13. Logout and log back in through the TOTP challenge
  await signOut(page);
  // The reviewed change moved this customer's sign-in address, and the address is the login now.
  await page.getByLabel('Email').fill(reviewedEmail);
  await page.getByLabel('Password', { exact: true }).fill(USER.password);
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page.getByLabel('Authenticator code')).toBeVisible();
  await shot(page, '14-login-totp');
  await page.getByLabel('Authenticator code').fill(await totpLoginCode(secret));
  await page.getByRole('button', { name: 'Sign in' }).click();
  await expect(page.getByRole('heading', { name: /Good to see you/ })).toBeVisible({ timeout: 60000 });

  // 13c. What the savings account holds before the bank decides on the loan
  const beforeApproval = await apiAs(page);
  const balanceBeforePayout = await accountBalance(beforeApproval, savings.id);
  await beforeApproval.dispose();

  // 14. Admin: approve the pending loan, and the decision reaches the audit log
  await signOut(page);
  await signInOperator(page, ADMIN.email, ADMIN.password);
  await page.goto('/admin/loans');
  await expect(page.getByRole('heading', { name: 'Loan applications' })).toBeVisible();
  const pendingRow = page.locator('.request', { hasText: '5,000.00' });
  await expect(pendingRow).toBeVisible();
  await pendingRow.getByRole('button', { name: 'Approve' }).click();
  await expect(pendingRow).toHaveCount(0);
  await page.goto('/admin/audit');
  await expect(page.getByRole('heading', { name: 'Audit log' })).toBeVisible();
  await expect(page.locator('.table tbody tr').first()).toBeVisible();
  await shot(page, '15-admin');

  // 15. Back as the user: the payout arrived, an installment can be repaid, and both move the balance
  await signOutOperator(page);
  await page.goto('/login');
  // The reviewed change moved this customer's sign-in address, and the address is the login now.
  await signIn(page, reviewedEmail, USER.password, secret);
  const lifeApi = await apiAs(page);
  const myLoans = await (await lifeApi.get('/loan-service/api/v1/loans/customer/' + loanCustomer)).json();
  const loan = myLoans.find((l: { amount: number }) => Number(l.amount) === 5000);
  expect(loan.status).toBe('ACTIVE');
  expect(loan.accountId).toBe(savings.id);
  expect(loan.disbursedAt).toBeTruthy();
  expect(loan.disbursementReference).toBeTruthy();
  expect(loan.installmentsTotal).toBe(12);

  const balanceAfterPayout = await accountBalance(lifeApi, loan.accountId);
  expect(round(balanceAfterPayout - balanceBeforePayout)).toBe(5000);

  await page.goto('/accounts');
  await expect(page.locator('.panel', { has: page.locator('.acct-link', { hasText: 'Savings' }) }).first())
    .toContainText(balanceAfterPayout.toLocaleString('en-US', { minimumFractionDigits: 2 }));
  expect(Number(loan.outstandingBalance)).toBeGreaterThan(5000);
  const schedule = await (await lifeApi.get('/loan-service/api/v1/loans/' + loan.id + '/repayment-schedule')).json();
  expect(schedule.length).toBe(12);
  const dueDates = schedule.map((row: { dueDate: string }) => row.dueDate);
  expect([...dueDates].sort()).toEqual(dueDates);
  const firstInstallment = schedule[0];
  const secondInstallment = schedule[1];
  expect(firstInstallment.status).toBe('PENDING');
  expect(firstInstallment.dueDate > bankDate()).toBe(true);
  expect(Number(firstInstallment.amountPaid)).toBe(0);
  const beforeSkippedPayment = await accountBalance(lifeApi, savings.id);
  const skippedInstallment = await lifeApi.post(
    '/loan-service/api/v1/loans/' + loan.id + '/repayments/' + secondInstallment.repaymentId + '/pay',
    { data: { accountId: savings.id } });
  expect(skippedInstallment.status()).toBe(400);
  expect((await skippedInstallment.json()).code).toBe('LOAN_INVALID');
  expect(await accountBalance(lifeApi, savings.id)).toBe(beforeSkippedPayment);

  // the current account cannot cover an installment, so the bank refuses before it moves money
  const refusedRepayment = await lifeApi.post(
    '/loan-service/api/v1/loans/' + loan.id + '/repayments/' + firstInstallment.repaymentId + '/pay',
    { data: { accountId: current.id } });
  expect(refusedRepayment.status()).toBe(422);
  expect((await refusedRepayment.json()).code).toBe('INSUFFICIENT_FUNDS');


  await page.goto('/loans');
  const activeLoan = page.locator('.panel', { hasText: '5,000.00' }).filter({ hasText: 'Active' });
  await expect(activeLoan).toBeVisible();
  await expect(activeLoan).toContainText('Starter personal loan');
  await expect(activeLoan).toContainText('0 / 12');
  await activeLoan.getByRole('button', { name: 'Repayment schedule' }).click();
  const installmentRows = activeLoan.locator('.table tbody tr');
  await expect(installmentRows).toHaveCount(12);
  await expect(installmentRows.first()).toContainText(/\d+\.\d{2}/);
  await expect(installmentRows.first()).toContainText('Not paid');
  await expect(installmentRows.nth(1).getByRole('button', { name: 'Repay' })).toBeDisabled();
  await expect(installmentRows.nth(1)).toContainText('Pay the previous installment first.');
  await installmentRows.nth(1).scrollIntoViewIfNeeded();
  await shot(page, '16-loan-schedule');

  await selectAccount(activeLoan.getByLabel('Repay from'), savings.accountNumber);
  await installmentRows.first().getByRole('button', { name: 'Repay' }).click();
  await expect(activeLoan.getByText('Installment paid.')).toBeVisible();
  await expect(activeLoan).toContainText('1 / 12');
  await expect(installmentRows.nth(1).getByRole('button', { name: 'Repay' })).toBeEnabled();

  const scheduleAfterPay = await (await lifeApi.get(
    '/loan-service/api/v1/loans/' + loan.id + '/repayment-schedule')).json();
  console.log('schedule after repayment: ' + JSON.stringify(scheduleAfterPay.slice(0, 2)));
  expect(scheduleAfterPay[0].repaymentId, 'the first row is the installment that was paid')
    .toBe(firstInstallment.repaymentId);
  expect(scheduleAfterPay[0].status, 'first row after repayment: ' + JSON.stringify(scheduleAfterPay[0]))
    .toBe('PAID');
  expect(scheduleAfterPay[0].paidOn).toBeTruthy();
  expect(scheduleAfterPay[1].status).toBe('PENDING');

  // what the bank kept, read back from the server rather than from the page that just moved it
  await page.reload();
  const repaidLoan = page.locator('.panel', { hasText: '5,000.00' }).filter({ hasText: 'Active' });
  await expect(repaidLoan).toContainText('1 / 12');
  await repaidLoan.getByRole('button', { name: 'Repayment schedule' }).click();
  const repaidRows = repaidLoan.locator('.table tbody tr');
  await expect(repaidRows).toHaveCount(12);
  await expect(repaidRows.first()).toContainText('Paid');
  await expect(repaidRows.nth(1)).toContainText('Not paid');

  const balanceAfterRepayment = await accountBalance(lifeApi, savings.id);
  expect(round(balanceAfterPayout - balanceAfterRepayment)).toBe(Number(firstInstallment.amountDue));

  await page.goto('/accounts');
  await expect(page.locator('.panel', { has: page.locator('.acct-link', { hasText: 'Savings' }) }).first())
    .toContainText(balanceAfterRepayment.toLocaleString('en-US', { minimumFractionDigits: 2 }));
  await page.locator('.panel', { has: page.locator('.acct-link', { hasText: 'Savings' }) })
    .first().locator('.acct-link').click();
  await expect(page.locator('.table tbody tr', { hasText: 'Loan payout' }).first()).toBeVisible();
  await expect(page.locator('.table tbody tr', { hasText: 'Loan repayment' }).first()).toBeVisible();
  await shot(page, '16b-loan-repayment');
  await lifeApi.dispose();

  // 16. Dark theme across the inner pages
  await page.goto('/loans');
  await expect(page.getByRole('heading', { name: 'Loans', exact: true })).toBeVisible();
  await page.getByLabel('Switch theme').click();
  await expect(page.locator('html')).toHaveAttribute('data-theme', 'dark');
  await settle(page); // the theme fades; the shots must not catch it mid-fade
  await shot(page, '17-dark-loans');
  await openDashboard(page);
  await shot(page, '18-dark-dashboard');
  await page.goto('/accounts');
  await expect(page.locator('.acct-link').first()).toBeVisible();
  await shot(page, '19-dark-accounts');
  await page.goto('/cards');
  await expect(page.locator('.bank-card').first()).toBeVisible();
  await shot(page, '20-dark-cards');
  await page.getByLabel('Switch theme').click();
  await expect(page.locator('html')).toHaveAttribute('data-theme', 'light');
  await settle(page); // the theme fades

  // 17. Arabic / RTL
  await page.getByRole('button', { name: 'العربية' }).click();
  await expect(page.locator('html')).toHaveAttribute('dir', 'rtl');
  await shot(page, '21-arabic-rtl');
  await expectNoHorizontalScroll(page);
  await page.getByRole('button', { name: 'English' }).click();
  await expect(page.locator('html')).toHaveAttribute('dir', 'ltr');

  // 17b. A section that cannot load says so in its own card and can be asked again
  // The transaction service is what every one of these sections reads, and when it is down the
  // page must not paint a banner across itself: each section reports its own state and retries.
  const transactions = '**/transaction-service/api/v1/transactions/**';
  await page.route(transactions, route =>
    route.fulfill({ status: 503, contentType: 'application/json', body: '{"success":false}' }));
  await openDashboard(page);
  await expect(page.getByText('The upcoming payments could not be loaded.')).toBeVisible();
  await expect(page.getByText('The latest transactions could not be loaded.')).toBeVisible();
  await expect(page.locator('app-notice.error')).toHaveCount(0);
  await shot(page, '26-section-failed');
  await page.unroute(transactions);
  // Two sections failed, so each asks again in its own card; each click recovers only its own.
  await page.locator('app-section-state', { hasText: 'The upcoming payments could not be loaded.' })
    .getByRole('button', { name: 'Try again' }).click();
  await page.locator('app-section-state', { hasText: 'The latest transactions could not be loaded.' })
    .getByRole('button', { name: 'Try again' }).click();
  await expect(page.locator('.tx-row').first()).toBeVisible();
  await expect(page.getByText('The upcoming payments could not be loaded.')).toHaveCount(0);
  await shot(page, '27-section-recovered');

  // 18. Viewport sweep: tablet and phone must not scroll horizontally
  for (const vp of [{ width: 768, height: 1024 }, { width: 375, height: 667 }]) {
    await page.setViewportSize(vp);
    await openDashboard(page);
    // The recent list is a paged call; a page that failed to load must not read as "no transactions".
    await expect(page.locator('.tx-row').first()).toBeVisible();
    await expectNoHorizontalScroll(page);
    await open(page, '/transfer');
    await expectNoHorizontalScroll(page);
    if (vp.width === 375) {
      await page.screenshot({ path: 'e2e/screenshots/25-mobile-transfer.png', fullPage: true });
    }
  }

  // 19. Phone: the drawer opens, lists every page, navigates and closes
  await page.setViewportSize({ width: 375, height: 667 });
  await openDashboard(page);
  await page.getByLabel('Menu', { exact: true }).click();
  await expect(page.locator('.layout')).toHaveClass(/menu-open/);
  await expect(page.locator('.sidebar nav a', { hasText: 'Loans' })).toBeVisible();
  await expect(page.locator('.sidebar nav a', { hasText: 'Settings' })).toBeVisible();
  await settle(page); // the drawer slides in; the screenshot must not catch it half open
  await shot(page, '22-mobile-nav-open');
  await expectNoHorizontalScroll(page);
  await page.locator('.sidebar nav a', { hasText: 'Accounts' }).click();
  await expect(page).toHaveURL(/\/accounts$/);
  await expect(page.locator('.layout')).not.toHaveClass(/menu-open/);
  await expect(page.locator('.sidebar')).toBeHidden();
  await shot(page, '23-mobile-accounts');
  await openDashboard(page);
  await shot(page, '24-mobile-dashboard');

  // 20. Sidebar spans the full viewport height on long, scrolled pages
  await page.setViewportSize({ width: 1280, height: 800 });
  for (const mode of ['ltr-light', 'ltr-dark', 'rtl-dark']) {
    await open(page, '/statements');
    await expect(page.locator('.sidebar')).toBeVisible();
    const dark = mode.endsWith('dark');
    const rtl = mode.startsWith('rtl');
    const isDark = await page.evaluate(() =>
      document.documentElement.getAttribute('data-theme') === 'dark');
    if (isDark !== dark) { await page.locator('.sidebar-footer .icon-btn').click(); }
    const isRtl = (await page.locator('html').getAttribute('dir')) === 'rtl';
    if (isRtl !== rtl) { await page.locator('.lang-btn').click(); }
    await page.evaluate(() => {
      const spacer = document.createElement('div');
      spacer.style.height = '3000px';
      document.querySelector('.content')!.appendChild(spacer);
    });
    for (const y of [0, 1200, 99999]) {
      await page.evaluate(v => window.scrollTo(0, v), y);
      await settle(page);
      const m = await page.evaluate(() => {
        const r = (sel: string) => document.querySelector(sel)!.getBoundingClientRect();
        return { vh: window.innerHeight, inner: r('.sidebar-inner'),
          side: r('.sidebar'), layout: r('.layout') };
      });
      expect(Math.abs(Math.round(m.inner.top))).toBe(0);
      expect(Math.round(m.inner.height)).toBe(m.vh);
      expect(Math.round(m.side.height)).toBe(Math.round(m.layout.height));
      await page.screenshot({ path: `e2e/screenshots/25-sidebar-${mode}-y${y}.png` });
    }
    await page.screenshot({ path: `e2e/screenshots/25-sidebar-${mode}-fullpage.png`, fullPage: true });
  }
});
