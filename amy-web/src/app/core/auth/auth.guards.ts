import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthStore } from './auth.store';
import type { AmyUser, Role } from './user.model';

/** Where someone's own space is: clients have their account, the others their workspace. */
export function spaceOf(user: Pick<AmyUser, 'role' | 'status'> | null | undefined): string {
  if (user?.status === 'pending' || user?.status === 'rejected') return '/pending';
  switch (user?.role) {
    case 'designer': return '/designer';
    case 'atelier': return '/atelier';
    case 'admin': return '/admin';
    default: return '/account';
  }
}

// Guards decide if a page may open. They only improve the experience:
// the real security is the API, which checks every request.

/** Pages for logged-in people with an Amy account (e.g. /account). */
export const authGuard: CanActivateFn = async (_route, state) => {
  const auth = inject(AuthStore);
  const router = inject(Router);
  await auth.ready;
  switch (auth.state()) {
    case 'ready':
      return true;
    case 'needs-registration':
      return router.createUrlTree(['/welcome']);
    default:
      return router.createUrlTree(['/login'], { queryParams: { returnUrl: state.url } });
  }
};

/** Login / sign-up pages: if you are already logged in, go to your account. */
export const guestGuard: CanActivateFn = async () => {
  const auth = inject(AuthStore);
  const router = inject(Router);
  await auth.ready;
  if (auth.state() === 'ready') return router.createUrlTree(['/account']);
  if (auth.state() === 'needs-registration') return router.createUrlTree(['/welcome']);
  return true;
};

/** The "choose your role" page: only between Firebase sign-up and Amy registration. */
export const onboardingGuard: CanActivateFn = async () => {
  const auth = inject(AuthStore);
  const router = inject(Router);
  await auth.ready;
  if (auth.state() === 'needs-registration') return true;
  return router.createUrlTree([auth.state() === 'ready' ? '/account' : '/login']);
};

/** The "we are reviewing your application" page: only for designers/ateliers waiting for approval. */
export const pendingGuard: CanActivateFn = async () => {
  const auth = inject(AuthStore);
  const router = inject(Router);
  await auth.ready;
  if (auth.state() !== 'ready') return router.createUrlTree(['/login']);
  return auth.user()?.status === 'pending' ? true : router.createUrlTree(['/account']);
};

/**
 * Pages for some roles only, e.g. the bag and the Studio are for clients.
 * Anyone else is sent to their own space (a designer to /designer…).
 */
export function rolesGuard(...roles: Role[]): CanActivateFn {
  return async (_route, state) => {
    const auth = inject(AuthStore);
    const router = inject(Router);
    await auth.ready;
    if (auth.state() === 'needs-registration') return router.createUrlTree(['/welcome']);
    if (auth.state() !== 'ready') return router.createUrlTree(['/login'], { queryParams: { returnUrl: state.url } });
    const user = auth.user()!;
    return roles.includes(user.role) ? true : router.createUrlTree([spaceOf(user)]);
  };
}

/** Bag, orders, Studio, favorites, consultations: clients only. */
export const clientGuard: CanActivateFn = rolesGuard('client');

/**
 * The spaces of professionals and admins: /designer, /atelier, /admin.
 * Someone still waiting for approval goes to /pending; other roles go home.
 */
export function roleGuard(role: Role): CanActivateFn {
  return async (_route, state) => {
    const auth = inject(AuthStore);
    const router = inject(Router);
    await auth.ready;
    if (auth.state() === 'needs-registration') return router.createUrlTree(['/welcome']);
    if (auth.state() !== 'ready') return router.createUrlTree(['/login'], { queryParams: { returnUrl: state.url } });
    const user = auth.user()!;
    if (user.role !== role) return router.createUrlTree(['/']);
    if (user.status === 'pending' || user.status === 'rejected') return router.createUrlTree(['/pending']);
    return true;
  };
}
