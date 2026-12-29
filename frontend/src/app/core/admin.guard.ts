import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { map } from 'rxjs';
import { AuthService } from './auth.service';
import { SessionService } from './session.service';

export const adminGuard: CanActivateFn = () => {
  const sessions = inject(SessionService);
  const auth = inject(AuthService);
  const router = inject(Router);
  return sessions.operatorSignedIn().pipe(
    map(signedIn => signedIn ? true : router.createUrlTree([auth.customerToken ? '/' : '/admin/login']))
  );
};
