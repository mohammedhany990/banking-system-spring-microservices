/**
 * Turns a failed HTTP call into a translation key.
 *
 * The server answers with a stable code and an English message. The message is for logs;
 * a screen shows the sentence that belongs to the code in the reader's language, and a
 * generic sentence when the code is one nobody has written a sentence for yet. A page must
 * never put the server's message on screen.
 */
/**
 * The sentence for a failure code the server stored on a row, such as the reason a dated transfer
 * did not go out. A code nobody has written a sentence for falls back to the sentence about the
 * payment itself, so a screen never prints a code raw.
 */
export function failureReasonKey(code: string | null | undefined,
  fallback = 'error.transfer_failed'): string {
  const known = ['insufficient_funds', 'transaction_invalid', 'transfer_failed',
    'transfer_daily_limit_exceeded', 'transfer_monthly_limit_exceeded', 'account_not_found'];
  const key = (code ?? '').toLowerCase();
  return known.includes(key) ? `error.${key}` : fallback;
}

export function errorKey(error: unknown, fallback = 'error.generic'): string {
  const body = (error as { error?: { code?: string } })?.error;
  const code = body?.code;
  if (!code || typeof code !== 'string') {
    return fallback;
  }
  return `error.${code.toLowerCase()}`;
}
