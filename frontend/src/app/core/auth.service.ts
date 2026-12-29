import { Injectable, inject } from '@angular/core';
import { Router } from '@angular/router';
import { BehaviorSubject, EMPTY, Observable, map, tap } from 'rxjs';
import { ApiService, API, ApiResponse } from './api.service';
import { HttpClient } from '@angular/common/http';

export type World = 'CUSTOMER' | 'OPERATOR';

export const OPERATOR_ROLE = 'ADMIN';
export const OPERATOR_SESSION_KEY = 'hb.operator.session';

export interface LoginResponse {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresInMs: number;
  username: string;
  role: string;
  world: World;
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

export interface OperatorSession {
  accessToken: string;
  refreshToken: string;
  username: string;
}

function browserTimeZone(): string | undefined {
  try {
    return Intl.DateTimeFormat().resolvedOptions().timeZone || undefined;
  } catch {
    return undefined;
  }
}

@Injectable({ providedIn: 'root' })
export class AuthService {
  private api = inject(ApiService);
  private http = inject(HttpClient);
  private router = inject(Router);

  private profileSubject = new BehaviorSubject<UserProfile | null>(null);
  profile$ = this.profileSubject.asObservable();

  get customerToken(): string | null {
    return localStorage.getItem('accessToken');
  }

  get refreshToken(): string | null {
    return localStorage.getItem('refreshToken');
  }

  get isLoggedIn(): boolean {
    return !!this.customerToken;
  }

  get customerId(): number | null {
    const id = localStorage.getItem('customerId');
    return id ? Number(id) : null;
  }

  get operatorSession(): OperatorSession | null {
    const raw = localStorage.getItem(OPERATOR_SESSION_KEY);
    if (!raw) {
      return null;
    }
    try {
      const parsed = JSON.parse(raw) as OperatorSession;
      return parsed && parsed.accessToken ? parsed : null;
    } catch {
      return null;
    }
  }

  get operatorToken(): string | null {
    return this.operatorSession?.accessToken ?? null;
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

  login(email: string, password: string, totpCode?: string): Observable<LoginResponse> {
    return this.http.post<ApiResponse<LoginResponse>>(
      `${API}/user-service/api/v1/auth/login`,
      { email, password, totpCode, clientTimeZone: browserTimeZone() }).pipe(
      tap(r => {
        if (r.success && r.data) {
          this.store(r.data);
        }
      }),
      map(r => r.data)
    );
  }

  refresh(): Observable<LoginResponse> {
    return this.http.post<ApiResponse<LoginResponse>>(
      `${API}/user-service/api/v1/auth/refresh`, { refreshToken: this.refreshToken }).pipe(
      tap(r => {
        if (r.success && r.data) {
          this.store(r.data);
        }
      }),
      map(r => r.data)
    );
  }

  loadProfile(): Observable<UserProfile> {
    return this.api.get<UserProfile>('/user-service/api/v1/auth/me').pipe(
      tap(p => this.profileSubject.next(p))
    );
  }

  loadOperatorProfile(): Observable<UserProfile> {
    const token = this.operatorToken;
    if (!token) {
      return EMPTY;
    }
    return this.http.get<ApiResponse<UserProfile>>(`${API}/user-service/api/v1/auth/me`,
      { headers: { Authorization: `Bearer ${token}` } }).pipe(map(r => r.data));
  }

  logout(world: World = 'CUSTOMER') {
    if (world === 'OPERATOR') {
      const session = this.operatorSession;
      if (session) {
        this.http.post(`${API}/user-service/api/v1/auth/logout`, { refreshToken: session.refreshToken })
          .subscribe({ error: () => {} });
      }
      localStorage.removeItem(OPERATOR_SESSION_KEY);
      this.router.navigate(['/admin/login']);
      return;
    }
    const rt = this.refreshToken;
    if (rt) {
      this.http.post(`${API}/user-service/api/v1/auth/logout`, { refreshToken: rt }).subscribe({ error: () => {} });
    }
    ['accessToken', 'refreshToken', 'username', 'role', 'customerId', 'world'].forEach(key => localStorage.removeItem(key));
    this.profileSubject.next(null);
    this.router.navigate(['/login']);
  }

  private store(data: LoginResponse) {
    if (data.world === 'OPERATOR') {
      const session: OperatorSession = {
        accessToken: data.accessToken,
        refreshToken: data.refreshToken,
        username: data.username,
      };
      localStorage.setItem(OPERATOR_SESSION_KEY, JSON.stringify(session));
      return;
    }
    localStorage.setItem('accessToken', data.accessToken);
    localStorage.setItem('refreshToken', data.refreshToken);
    localStorage.setItem('username', data.username);
    localStorage.setItem('role', data.role);
    localStorage.setItem('world', 'CUSTOMER');
    if (data.customerId != null) {
      localStorage.setItem('customerId', String(data.customerId));
    }
  }
}
