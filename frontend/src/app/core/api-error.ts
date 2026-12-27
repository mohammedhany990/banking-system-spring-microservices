/**
 * Turns a failed HTTP call into a translation key.
 *
 * The server answers with a stable code and an English message. The message is for logs;
 * a screen shows the sentence that belongs to the code in the reader's language, and a
 * generic sentence when the code is one nobody has written a sentence for yet. A page must
 * never put the server's message on screen.
 */
export function errorKey(error: unknown, fallback = 'error.generic'): string {
  const body = (error as { error?: { code?: string } })?.error;
  const code = body?.code;
  if (!code || typeof code !== 'string') {
    return fallback;
  }
  return `error.${code.toLowerCase()}`;
}
