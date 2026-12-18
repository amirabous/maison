import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { Router, RouterLink, RouterLinkActive } from '@angular/router';
import { spaceOf } from '../../auth/auth.guards';
import { AuthStore } from '../../auth/auth.store';

/** The "My Amy" side menu of the Account and Orders mockups. */
@Component({
  selector: 'app-my-amy-menu',
  imports: [RouterLink, RouterLinkActive],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <nav class="menu" aria-label="My Amy">
      <span class="menu__title">My Amy</span>
      @for (link of links(); track link.path) {
        <a [routerLink]="link.path" routerLinkActive="is-active" ariaCurrentWhenActive="page" #rla="routerLinkActive">
          {{ link.label }}
          @if (rla.isActive) { <span aria-hidden="true">—</span> }
        </a>
      }
      <button type="button" class="menu__signout" (click)="signOut()">Sign out</button>
    </nav>
  `,
  styles: `
    @use 'tokens' as t;
    :host { flex: 1 1 220px; max-width: 240px; @media (max-width: 700px) { max-width: none; } }
    .menu { display: flex; flex-direction: column; }
    .menu__title {
      padding-bottom: 16px; font-size: 10px; font-weight: t.$weight-regular;
      letter-spacing: t.$caps-spacing; text-transform: uppercase; color: t.$text-muted;
    }
    a, .menu__signout {
      display: flex; justify-content: space-between; align-items: center; min-height: 48px;
      font-size: 15px; text-decoration: none; color: t.$text-muted; border-bottom: 1px solid t.$line-soft;
      &:hover, &.is-active { color: t.$ink; }
    }
    .menu__signout {
      margin-top: 32px; padding: 0; border: 0; border-bottom: 1px solid t.$line-soft;
      background: none; font-weight: t.$weight-light; text-align: left; cursor: pointer;
    }
  `,
})
export class MyAmyMenu {
  private readonly auth = inject(AuthStore);
  private readonly router = inject(Router);

  /** Clients see their projects, orders…; professionals and admins only their space and their account. */
  protected readonly links = computed(() =>
    this.auth.isClient()
      ? [
          { path: '/studio', label: 'Projects' },
          { path: '/orders', label: 'Orders' },
          { path: '/appointments', label: 'Appointments' },
          { path: '/favorites', label: 'Favorites' },
          { path: '/account', label: 'Account' },
        ]
      : [
          { path: spaceOf(this.auth.user()), label: 'My space' },
          { path: '/account', label: 'Account' },
        ],
  );

  protected async signOut(): Promise<void> {
    await this.auth.signOut();
    await this.router.navigateByUrl('/');
  }
}
