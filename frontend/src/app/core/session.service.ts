import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, catchError, map, of, shareReplay } from 'rxjs';
import { API, ApiResponse } from './api.service';
import { AuthService, OPERATOR_ROLE, UserProfile } from './auth.service';

@Injectable({ providedIn: 'root' })
export class SessionService {
  private http = inject(HttpClient);
  private auth = inject(AuthService);

  private customerCheck: { token: string; result: Observable<boolean> } | null = null;
  private operatorCheck: { token: string; result: Observable<boolean> } | null = null;

  customerSignedIn(): Observable<boolean> {
    const token = this.auth.customerToken;
    if (!token || localStorage.getItem('world') === 'OPERATOR') {
      return of(false);
    }
    if (this.customerCheck?.token === token) {
      return this.customerCheck.result;
    }
    const result = this.http.get<ApiResponse<UserProfile>>(`${API}/user-service/api/v1/auth/me`).pipe(
      map(r => !!r.data && r.data.role !== OPERATOR_ROLE),
      catchError(() => of(false)),
      shareReplay(1)
    );
    this.customerCheck = { token, result };
    return result;
  }

  operatorSignedIn(): Observable<boolean> {
    const token = this.auth.operatorToken;
    if (!token) {
      return of(false);
    }
    if (this.operatorCheck?.token === token) {
      return this.operatorCheck.result;
    }
    const result = this.http.get<ApiResponse<UserProfile>>(`${API}/user-service/api/v1/auth/me`,
      { headers: { Authorization: `Bearer ${token}` } }).pipe(
      map(r => !!r.data && r.data.role === OPERATOR_ROLE),
      catchError(() => of(false)),
      shareReplay(1)
    );
    this.operatorCheck = { token, result };
    return result;
  }
}
