import { APIRequestContext, expect, request } from '@playwright/test';

const MAILHOG = process.env.MAILHOG_URL || 'http://localhost:8025';

/** Mailhog hands back the raw MIME, so the html part arrives quoted-printable encoded. */
function decoded(raw: string): string {
  return raw.replace(/=\r?\n/g, '').replace(/=3D/gi, '=');
}

/**
 * The confirmation code from the email the bank actually sent, read from Mailhog's own API, so a
 * test proves the path the customer's code travels instead of taking the code from a shortcut.
 */
export async function verificationCodeFromMail(email: string, timeoutMs = 180000): Promise<string> {
  const ctx = await request.newContext();
  try {
    const deadline = Date.now() + timeoutMs;
    while (Date.now() < deadline) {
      const res = await ctx.get(`${MAILHOG}/api/v2/messages?limit=80`);
      if (res.ok()) {
        const body = await res.json();
        for (const item of body.items ?? []) {
          const recipients = (item.To ?? [])
            .map((to: { Mailbox?: string; Domain?: string }) => `${to.Mailbox}@${to.Domain}`.toLowerCase());
          if (!recipients.includes(email.toLowerCase())) {
            continue;
          }
          const subject = (item.Content?.Headers?.Subject ?? []).join(' ');
          if (!/confirm your email|أكّد عنوان بريدك/i.test(subject)) {
            continue;
          }
          const html = decoded(String(item.Content?.Body ?? ''));
          const found = html.match(/data-email-code="1"[^>]*>\s*(\d{6})/);
          if (found) {
            console.log('confirmation email for ' + email + ': subject=' + subject + ' code from the code box');
            return found[1];
          }
          console.log('confirmation email for ' + email + ' carried no six digit code: '
            + JSON.stringify(html.slice(0, 500)));
        }
      }
      await new Promise(r => setTimeout(r, 1500));
    }
  } finally {
    await ctx.dispose();
  }
  throw new Error('No email confirmation code arrived for ' + email);
}

/** Confirms an address that was registered through the API, and returns the session it issued. */
export async function verifyEmailAddress(ctx: APIRequestContext, email: string): Promise<string> {
  const code = await verificationCodeFromMail(email);
  const verified = await ctx.post('/user-service/api/v1/auth/verify-email', {
    data: { email, code, clientTimeZone: 'Africa/Cairo' },
    timeout: 20000,
  });
  expect(verified.ok(), 'verify-email answered ' + verified.status()).toBeTruthy();
  return (await verified.json()).data.accessToken as string;
}

/** A customer that exists and is waiting for its code. */
export async function registerAccount(ctx: APIRequestContext, user: {
  fullName: string; email: string; password: string;
}, language = 'en'): Promise<{ customerId: number; resendAfterSeconds: number }> {
  const registered = await ctx.post('/user-service/api/v1/auth/register', {
    data: { ...user, language },
    timeout: 20000,
  });
  expect(registered.ok(), 'register answered ' + registered.status()).toBeTruthy();
  const body = await registered.json();
  return { customerId: body.data.customerId as number, resendAfterSeconds: body.data.resendAfterSeconds as number };
}

/** A customer that exists, has confirmed its address, and holds a session. */
export async function registerVerified(ctx: APIRequestContext, user: {
  fullName: string; email: string; password: string;
}, language = 'en'): Promise<{ accessToken: string; customerId: number }> {
  const registered = await ctx.post('/user-service/api/v1/auth/register', {
    data: { ...user, language },
    timeout: 20000,
  });
  expect(registered.ok(), 'register answered ' + registered.status()).toBeTruthy();
  const body = await registered.json();
  const accessToken = await verifyEmailAddress(ctx, user.email);
  return { accessToken, customerId: body.data.customerId as number };
}
