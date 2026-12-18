import { ChangeDetectionStrategy, Component } from '@angular/core';
import { RouterLink } from '@angular/router';

/** Shown for pages that are not built yet (Shop, Discover, Designers, Studio…). */
@Component({
  selector: 'app-coming-soon-page',
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="container soon">
      <p class="caption muted">Coming soon</p>
      <h1 class="display">This room is <span class="italic">still being furnished</span></h1>
      <a class="link-caps" routerLink="/">Back home</a>
    </section>
  `,
  styles: `
    @use 'tokens' as t;
    .soon { display: flex; flex-direction: column; gap: t.$space-4; padding-block: t.$space-9; }
    h1 { font-size: clamp(40px, 6vw, 72px); max-width: 800px; }
    .link-caps { align-self: flex-start; }
  `,
})
export class ComingSoonPage {}
