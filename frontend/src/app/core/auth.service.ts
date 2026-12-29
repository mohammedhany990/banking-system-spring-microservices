import { Injectable, inject } from '@angular/core';
import { Router } from '@angular/router';
import { BehaviorSubject, EMPTY, Observable, map, tap } from "rxjs";
import { ApiService, API } from './api.service';
import { HttpClient } from '@angular/common/http';

/**
 * The browser's own IANA time zone, sent with the sign-in so the session list can say roughly where
 * a device is. It is a reported fact, not a guess, and the service says unknown when it is missing.
 */
function browserTimeZone(): string | undefined {
  try {
    return Intl.DateTimeFormat().resolvedOptions().timeZone || undefined;
  } catch {
    return undefined;
  }
}

export interface LoginResponse {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresInMs: number;
  username: string;
  role: string;
  customerId: number;
  totpEnabled: boolean;
}

export interface RegisterResult {
  email: string;
  verificationRequired: boolean;
  codeSent: boolean;
  codeExpiresInSeconds: number;
  resendAfterSeconds: number;
}

export interface UserProfile {
  id: number;
  fullName: string;
  username: string;
  email: string;
  role: string;
  customerId: number;
  active: boolean;
  totpEnabled: boolean;
}

@Injectable({ providedIn: 'root' })
export class AuthService {
  private api = inject(ApiService);
  private http = inject(HttpClient);
  private router = inject(Router);

  private profileSubject = new BehaviorSubject<UserProfile | null>(null);
  profile$ = this.profileSubject.asObservable();

  get accessToken(): string | null {
    return localStorage.getItem('accessToken');
  }

  get refreshToken(): string | null {
    return localStorage.getItem('refreshToken');
  }

  get isLoggedIn(): boolean {
    return !!this.accessToken;
  }

  get role(): string | null {
    return localStorage.getItem('role');
  }

  get customerId(): number | null {
    const id = localStorage.getItem('customerId');
    return id ? Number(id) : null;
  }

  register(fullName: string, email: string, password: string, language?: string) {
    return this.api.post<RegisterResult>('/user-service/api/v1/auth/register',
      { fullName, email, password, language });
  }

  /**
   * The code from the email is the only way to a session for a new account: this call is what
   * issues the tokens, and it stores them exactly as a sign-in does.
   */
  verifyEmail(email: string, code: string) {
    return this.http.post<{ success: boolean; message: string; data: LoginResponse }>(
      `${API}/user-service/api/v1/auth/verify-email`,
      { email, code, clientTimeZone: browserTimeZone() }).pipe(
      tap(r => {
        if (r.success && r.data) {
          this.store(r.data);
        }
      })
    );
  }

  resendVerificationCode(email: string, language?: string) {
    return this.api.post<RegisterResult>('/user-service/api/v1/auth/verify-email/resend', { email, language });
  }

  /**
   * The language the bank writes to this customer in. It is what the next email is written in, so
   * switching the app to Arabic is also a statement about the post.
   */
  saveLanguagePreference(language: string): Observable<unknown> {
    const id = this.customerId;
    if (!id) {
      return EMPTY;
    }
    return this.api.put<unknown>(`/customer-service/api/v1/customers/${id}/language`, { language });
  }

  requestPasswordReset(email: string) {
    return this.api.post<void>('/user-service/api/v1/auth/forgot-password', { email });
  }

  resetPassword(email: string, code: string, newPassword: string) {
    return this.api.post<void>('/user-service/api/v1/auth/reset-password', { email, code, newPassword });
  }

  login(email: string, password: string, totpCode?: string) {
    return this.http.post<{ success: boolean; message: string; data: LoginResponse }>(
      `${API}/user-service/api/v1/auth/login`,
      { email, password, totpCode, clientTimeZone: browserTimeZone() }).pipe(
      tap(r => {
        if (r.success && r.data) {
          this.store(r.data);
        }
      })
    );
  }

  refresh(): Observable<LoginResponse> {
    return this.http.post<{ success: boolean; message: string; data: LoginResponse }>(
      `${API}/user-service/api/v1/auth/refresh`, { refreshToken: this.refreshToken }).pipe(
      tap(r => {
        if (r.success && r.data) {
          this.store(r.data);
        }
      }),
      map(r => r.data)
    );
  }

  loadProfile() {
    return this.api.get<UserProfile>('/user-service/api/v1/auth/me').pipe(
      tap(p => this.profileSubject.next(p))
    );
  }

  logout() {
    const rt = this.refreshToken;
    if (rt) {
      this.api.post<unknown>('/user-service/api/v1/auth/logout', { refreshToken: rt }).subscribe({ error: () => {} });
    }
    localStorage.clear();
    this.profileSubject.next(null);
    this.router.navigate(['/login']);
  }

  private store(data: LoginResponse) {
    localStorage.setItem('accessToken', data.accessToken);
    localStorage.setItem('refreshToken', data.refreshToken);
    localStorage.setItem('username', data.username);
    localStorage.setItem('role', data.role);
    if (data.customerId != null) {
      localStorage.setItem('customerId', String(data.customerId));
    }
  }
}
