import { HttpInterceptorFn } from '@angular/common/http';

export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const token = localStorage.getItem('accessToken');
  const headers: Record<string, string> = {
    // The bank answers a service request in the language it was filed in, so every call says
    // which language the person is reading right now.
    'Accept-Language': localStorage.getItem('lang') === 'ar' ? 'ar' : 'en'
  };
  if (token && !req.url.includes('/auth/login') && !req.url.includes('/auth/register')
      && !req.url.includes('/auth/refresh')) {
    headers['Authorization'] = `Bearer ${token}`;
  }
  return next(req.clone({ setHeaders: headers }));
};
