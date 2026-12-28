import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable, map } from 'rxjs';
import { environment } from '../../environments/environment';

export interface ApiResponse<T> {
  success: boolean;
  message: string;
  data: T;
}

export const API = environment.apiUrl;

@Injectable({ providedIn: 'root' })
export class ApiService {
  private http = inject(HttpClient);

  get<T>(path: string, params?: Record<string, string | number>): Observable<T> {
    let httpParams = new HttpParams();
    if (params) {
      Object.entries(params).forEach(([k, v]) => httpParams = httpParams.set(k, String(v)));
    }
    return this.http.get<ApiResponse<T>>(`${API}${path}`, { params: httpParams }).pipe(map(r => r.data));
  }

  post<T>(path: string, body: unknown, idempotencyKey?: string,
          extraHeaders?: Record<string, string>): Observable<T> {
    const headers: Record<string, string> = { ...(extraHeaders ?? {}) };
    if (idempotencyKey) {
      headers['Idempotency-Key'] = idempotencyKey;
    }
    return this.http.post<ApiResponse<T>>(`${API}${path}`, body, { headers }).pipe(map(r => r.data));
  }

  put<T>(path: string, body: unknown): Observable<T> {
    return this.http.put<ApiResponse<T>>(`${API}${path}`, body).pipe(map(r => r.data));
  }

  patch<T>(path: string, body: unknown = {}): Observable<T> {
    return this.http.patch<ApiResponse<T>>(`${API}${path}`, body).pipe(map(r => r.data));
  }

  delete<T>(path: string): Observable<T> {
    return this.http.delete<ApiResponse<T>>(`${API}${path}`).pipe(map(r => r.data));
  }

  getBlob(path: string, params?: Record<string, string>): Observable<Blob> {
    let httpParams = new HttpParams();
    if (params) {
      Object.entries(params).forEach(([k, v]) => httpParams = httpParams.set(k, v));
    }
    return this.http.get(`${API}${path}`, { params: httpParams, responseType: 'blob' });
  }

  getText(path: string, params?: Record<string, string>): Observable<string> {
    let httpParams = new HttpParams();
    if (params) {
      Object.entries(params).forEach(([k, v]) => httpParams = httpParams.set(k, v));
    }
    return this.http.get(`${API}${path}`, { params: httpParams, responseType: 'text' });
  }
}
