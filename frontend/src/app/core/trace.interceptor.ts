import { Injectable, inject } from '@angular/core';
import { HttpInterceptorFn, HttpErrorResponse } from '@angular/common/http';
import { BehaviorSubject, catchError, throwError } from 'rxjs';

/**
 * A reference a person can quote when something fails.
 *
 * The browser starts the trace: every call carries a W3C traceparent header, the gateway and
 * every service continue that trace, and each service writes the trace id into its log lines.
 * When a call fails, the id of the trace that failed is shown to the person, so a support
 * question ("the transfer failed") becomes one trace id that can be grepped across the logs.
 */
@Injectable({ providedIn: 'root' })
export class ProblemReference {
  private readonly current = new BehaviorSubject<string | null>(null);
  readonly id$ = this.current.asObservable();

  get id(): string | null {
    return this.current.value;
  }

  remember(traceId: string): void {
    this.current.next(traceId);
  }

  clear(): void {
    this.current.next(null);
  }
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
