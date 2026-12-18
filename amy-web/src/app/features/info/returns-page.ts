import { ChangeDetectionStrategy, Component } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';

/** Returns & cancellations: what the client can do, and when. */
@Component({
  selector: 'app-returns-page',
  imports: [RouterLink, RouterLinkActive],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="intro">
      <div class="intro__left">
        <span class="label">Help · Returns</span>
        <h1 class="display intro__title">Changed <span class="italic">your mind?</span></h1>
      </div>
      <p class="intro__text">
        Pieces on Amy are made by hand, for you. Here is what you can do before, during and after the making — simply and fairly.
      </p>
    </section>
    <nav class="help-nav" aria-label="Help">
      <a routerLink="/delivery" routerLinkActive="is-active">Delivery</a>
      <a routerLink="/returns" routerLinkActive="is-active">Returns</a>
      <a routerLink="/contact" routerLinkActive="is-active">Contact</a>
    </nav>

    <section class="block">
      <div class="block__head">
        <h2 class="display">Before it <span class="italic">ships</span></h2>
        <p>Free, in one click.</p>
      </div>
      <div class="block__body">
        <p>
          As long as no piece of your order has left the workshop, you can cancel it yourself from <a routerLink="/orders">your orders</a>.
          You are refunded in full, at once, and the pieces go back to the ateliers.
        </p>
      </div>
    </section>

    <section class="block">
      <div class="block__head">
        <h2 class="display">After <span class="italic">delivery</span></h2>
        <p>14 days to return a piece.</p>
      </div>
      <div class="block__body">
        <ol class="steps-list">
          <li><span><strong>Tell us within 14 days</strong>Write to us from the <a routerLink="/contact">contact page</a> with your order number (AMY-…) and the piece.</span></li>
          <li><span><strong>The atelier arranges the pick-up</strong>Keep the piece in its packaging if you can. The atelier tells you when its carrier comes.</span></li>
          <li><span><strong>You are refunded</strong>Once the piece is back and checked, you are refunded for it. Return transport is charged at the standard delivery price.</span></li>
        </ol>
        <p class="small muted">Each atelier may add its own conditions (for example on made-to-measure pieces) — you find them on the page of each piece, under “Returns”.</p>
      </div>
    </section>

    <section class="block">
      <div class="block__head">
        <h2 class="display">Damaged or <span class="italic">not right</span></h2>
      </div>
      <div class="block__body">
        <div class="card">
          <p>
            If a piece arrives damaged or does not match its description, write to us within 48 hours with a few photos.
            The atelier repairs it, replaces it or refunds it — at no cost to you. With full transit insurance, the piece is covered for its whole value.
          </p>
        </div>
        <a class="link-caps" routerLink="/contact">Contact us</a>
      </div>
    </section>
  `,
  styleUrl: './info.scss',
  styles: `
    @use 'tokens' as t;
    .block__body a:not(.link-caps) { color: t.$ink; }
    .small { font-size: 13px; }
  `,
})
export class ReturnsPage {}
