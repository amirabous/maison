import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { spaceOf } from '../../auth/auth.guards';
import { AuthStore } from '../../auth/auth.store';
import { CartCountStore } from '../../cart/cart-count.store';
import { Bell } from '../bell/bell';

@Component({
  selector: 'app-header',
  imports: [RouterLink, RouterLinkActive, Bell],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './header.html',
  host: { '(window:scroll)': 'onScroll()' },
  styleUrl: './header.scss',
})
export class Header {
  protected readonly auth = inject(AuthStore);
  protected readonly cart = inject(CartCountStore);

  /** true on the home page: the header floats, light, over the big photo. */
  readonly overlay = input(false);

  /** On the home page: true once the visitor scrolls past the top, so the header turns solid. */
  protected readonly scrolled = signal(false);

  /** Mobile menu open/closed — a local signal, no store needed for UI-only state. */
  protected readonly menuOpen = signal(false);

  protected readonly firstName = computed(() => this.auth.user()?.name.split(' ')[0] ?? 'Account');
  /** Designers/ateliers waiting for approval land on the "we are reading" page. */
  /** Where "My account" goes: the waiting page, the professional's own space, or the client account. */
  protected readonly accountLink = computed(() => spaceOf(this.auth.user()));

  protected readonly links = [
    { path: '/shop', label: 'Collections' },
    { path: '/designers', label: 'Designers' },
    { path: '/studio', label: 'Studio' },
    { path: '/discover', label: 'Discover' },
    { path: '/map', label: 'Craft map' },
  ];

  constructor() {
    // Keep "Bag (n)" up to date when someone logs in or out.
    effect(() => {
      if (this.auth.isClient()) this.cart.refresh();
      else this.cart.clear();
    });
  }

  protected onScroll(): void {
    const past = window.scrollY > 60;
    if (past !== this.scrolled()) this.scrolled.set(past);
  }

  protected toggleMenu(): void {
    this.menuOpen.update((open) => !open);
  }

  protected closeMenu(): void {
    this.menuOpen.set(false);
  }
}
