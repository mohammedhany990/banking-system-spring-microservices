import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { map } from 'rxjs';
import { AuthService } from './auth.service';
import { SessionService } from './session.service';

export const authGuard: CanActivateFn = () => {
  const sessions = inject(SessionService);
  const auth = inject(AuthService);
  const router = inject(Router);
  return sessions.customerSignedIn().pipe(
    map(signedIn => signedIn ? true : router.createUrlTree([auth.operatorToken ? '/admin' : '/login']))
  );
};
