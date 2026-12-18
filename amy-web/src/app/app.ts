import { Component, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, NavigationEnd, Router, RouterOutlet } from '@angular/router';
import { filter, map } from 'rxjs';
import { Footer } from './core/layout/footer/footer';
import { Header } from './core/layout/header/header';

/**
 * How the frame looks on a page (set with `data: { chrome: ... }` in app.routes.ts):
 *  - 'normal'  light header + footer
 *  - 'overlay' header floats over a big photo (home page) + footer
 *  - 'none'    no header/footer (sign-in pages, like the mockups)
 */
export type Chrome = 'normal' | 'overlay' | 'none';

// The root component: the frame around every page.
// <router-outlet> is the hole where the current page appears.
@Component({
  selector: 'app-root',
  imports: [RouterOutlet, Header, Footer],
  template: `
    @if (chrome() !== 'none') {
      <app-header [overlay]="chrome() === 'overlay'" />
    }
    <main id="main"><router-outlet /></main>
    @if (chrome() !== 'none') {
      <app-footer />
    }
  `,
})
export class App {
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);

  /** Reads `chrome` from the page we just opened. */
  protected readonly chrome = toSignal(
    this.router.events.pipe(
      filter((e) => e instanceof NavigationEnd),
      map(() => {
        let r = this.route.snapshot;
        while (r.firstChild) r = r.firstChild;
        return (r.data['chrome'] as Chrome | undefined) ?? 'normal';
      }),
    ),
    { initialValue: 'none' as Chrome },
  );
}
