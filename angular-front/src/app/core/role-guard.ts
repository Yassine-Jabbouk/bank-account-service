import { CanActivateFn, Router } from '@angular/router';
import { inject } from '@angular/core';
import { AuthService, Role } from './auth';

/** UI convenience only: the real rights are enforced by the microservices. */
export const roleGuard = (role: Role): CanActivateFn => () => {
  const auth = inject(AuthService);
  return auth.hasRole(role) ? true : inject(Router).createUrlTree(['/']);
};
