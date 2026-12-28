import { Injectable, inject } from '@angular/core';
import { HttpInterceptorFn, HttpErrorResponse } from '@angular/common/http';
import { BehaviorSubject, catchError, throwError } from 'rxjs';

/** A failure, and the trace that carries it, so a support question has one thing to quote. */
export interface Problem {
  id: string;
  at: Date;
}

/**
 * The reference a person can quote when something fails.
 *
 * The browser starts the trace: every call carries a W3C traceparent header, the gateway and
 * every service continue that trace, and each service writes the trace id into its log lines.
 * When a call fails, the trace that failed is kept here and the screen shows a reference built
 * from it, so "the transfer failed" becomes one reference a person can read out and support can
 * turn back into the trace id with one search.
 */
@Injectable({ providedIn: 'root' })
export class ProblemReference {
  private readonly current = new BehaviorSubject<Problem | null>(null);
  readonly problem$ = this.current.asObservable();

  get problem(): Problem | null {
    return this.current.value;
  }

  remember(traceId: string): void {
    this.current.next({ id: traceId, at: new Date() });
  }

  /** A failure belongs to the screen it happened on: turning a page must not carry it along. */
  clear(): void {
    this.current.next(null);
  }
}

/**
 * The reference shown to a person, built from the trace id it points at.
 *
 * BNK-20261229-4F55B5FA reads out loud, says which day it happened on, and the eight characters
 * after the date are the first eight of the trace id, so support strips the prefix and the dashes
 * and greps the logs for the rest. Nothing is invented: the same failure always shows the same
 * reference, and two failures collide only if they happen on the same day and their trace ids
 * agree on their first thirty-two bits.
 */
export function problemReference(problem: Problem): string {
  const day = problem.at;
  const date = `${day.getFullYear()}${String(day.getMonth() + 1).padStart(2, '0')}${String(day.getDate()).padStart(2, '0')}`;
  const trace = problem.id.replace(/[^0-9a-f]/gi, '').slice(0, 8).toUpperCase();
  return `BNK-${date}-${trace}`;
}

function hex(bytes: number): string {
  const values = new Uint8Array(bytes);
  crypto.getRandomValues(values);
  return Array.from(values, b => b.toString(16).padStart(2, '0')).join('');
}

export const traceInterceptor: HttpInterceptorFn = (req, next) => {
  const reference = inject(ProblemReference);
  const traceId = hex(16);
  const spanId = hex(8);
  const traced = req.clone({
    setHeaders: { traceparent: `00-${traceId}-${spanId}-01` }
  });
  return next(traced).pipe(
    catchError((error: unknown) => {
      if (error instanceof HttpErrorResponse && error.status >= 400) {
        reference.remember(traceId);
      }
      return throwError(() => error);
    })
  );
};
