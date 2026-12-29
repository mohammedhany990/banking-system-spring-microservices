import { HttpInterceptorFn } from '@angular/common/http';
import { OPERATOR_SESSION_KEY, OperatorSession } from './auth.service';

function operatorToken(): string | null {
  const raw = localStorage.getItem(OPERATOR_SESSION_KEY);
  if (!raw) {
    return null;
  }
  try {
    const parsed = JSON.parse(raw) as OperatorSession;
    return parsed && parsed.accessToken ? parsed.accessToken : null;
  } catch {
    return null;
  }
}

export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const operatorCall = req.url.includes('/admin-service/');
  const token = operatorCall ? operatorToken() : localStorage.getItem('accessToken');
  const headers: Record<string, string> = {
    'Accept-Language': localStorage.getItem('lang') === 'ar' ? 'ar' : 'en'
  };
  const publicCall = req.url.includes('/auth/login') || req.url.includes('/auth/register')
    || req.url.includes('/auth/refresh');
  if (token && !publicCall && !req.headers.has('Authorization')) {
    headers['Authorization'] = `Bearer ${token}`;
  }
  return next(req.clone({ setHeaders: headers }));
};
