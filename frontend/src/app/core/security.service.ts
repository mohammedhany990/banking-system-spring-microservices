import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { ApiService } from './api.service';

export interface OpenSession {
  id: number;
  label: string;
  location: string | null;
  clientTimeZone: string | null;
  ipAddress: string | null;
  firstSeen: string;
  lastSeen: string;
  current: boolean;
}

export interface SignInAttempt {
  id: number;
  attemptedAt: string;
  deviceLabel: string | null;
  ipAddress: string | null;
  succeeded: boolean;
  failureCode: string | null;
}

export interface AttemptPage {
  content: SignInAttempt[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
}

/** The customer's own sign-ins: what is open, what was attempted, and how to close it. */
@Injectable({ providedIn: 'root' })
export class SecurityService {
  private api = inject(ApiService);

  sessions(): Observable<OpenSession[]> {
    return this.api.get<OpenSession[]>('/user-service/api/v1/security/sessions');
  }

  endSession(sessionId: number): Observable<void> {
    return this.api.delete<void>(`/user-service/api/v1/security/sessions/${sessionId}`);
  }

  endOtherSessions(): Observable<number> {
    return this.api.post<number>('/user-service/api/v1/security/sessions/end-others', {});
  }

  changePassword(currentPassword: string, newPassword: string, confirmNewPassword: string): Observable<void> {
    return this.api.post<void>('/user-service/api/v1/auth/change-password',
      { currentPassword, newPassword, confirmNewPassword });
  }

  attempts(page = 0, size = 20): Observable<AttemptPage> {
    return this.api.get<AttemptPage>('/user-service/api/v1/security/sign-in-attempts', { page, size });
  }
}
