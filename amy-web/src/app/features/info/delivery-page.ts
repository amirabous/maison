import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { formatPrice } from '../../core/shop/price.pipe';
import { ShopApi } from '../../core/shop/shop.api';
import type { DeliveryRates } from '../../core/shop/shop.models';

/** Delivery: every method and its price in each zone, straight from the API (the same rules as the bag). */
@Component({
  selector: 'app-delivery-page',
  imports: [RouterLink, RouterLinkActive],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="intro">
      <div class="intro__left">
        <span class="label">Help · Delivery</span>
        <h1 class="display intro__title">From the workshop <span class="italic">to your room</span></h1>
      </div>
      <p class="intro__text">
        Every piece is made to order and shipped by the atelier that made it. Choose how it arrives when you place your order —
        the prices below are the ones the bag uses.
      </p>
    </section>
    <nav class="help-nav" aria-label="Help">
      <a routerLink="/delivery" routerLinkActive="is-active">Delivery</a>
      <a routerLink="/returns" routerLinkActive="is-active">Returns</a>
      <a routerLink="/contact" routerLinkActive="is-active">Contact</a>
    </nav>

    <section class="block">
      <div class="block__head">
        <h2 class="display">Ways to <span class="italic">receive it</span></h2>
        <p>Standard and express are charged once per atelier, since each one ships its own pieces.</p>
      </div>
      <div class="block__body">
        @if (rates(); as r) {
          <div class="table-wrap">
            <table class="rates">
              <thead>
                <tr><th>Method</th>@for (z of r.zones; track z.key) { <th>{{ z.label }}<small>{{ z.countries.join(', ') }}</small></th> }</tr>
              </thead>
              <tbody>
                @for (m of r.methods; track m.key) {
                  <tr>
                    <th scope="row"><span class="display">{{ m.label }}</span><small>{{ m.days }}</small><span class="rates__desc">{{ m.description }}</span></th>
                    @for (z of r.zones; track z.key) { <td>{{ price(m, z.key) }}</td> }
                  </tr>
                }
              </tbody>
            </table>
          </div>
          <p class="free">Standard delivery is <strong>free in Tunisia</strong> from {{ fmt(r.freeStandardFromCents) }}.</p>
        } @else if (failed()) {
          <p>The price list could not be loaded right now. You will always see the exact delivery price in your bag before paying.</p>
        } @else {
          <p class="muted">Loading the price list…</p>
        }
      </div>
    </section>

    @if (extras().length) {
      <section class="block">
        <div class="block__head">
          <h2 class="display">The <span class="italic">extras</span></h2>
          <p>Add them in the bag. White-glove delivery already includes assembly and protection.</p>
        </div>
        <div class="block__body extras">
          @for (x of extras(); track x.key) {
            <div class="extra">
              <span class="display extra__name">{{ x.label }}</span>
              <span class="extra__price">{{ x.percent ? x.percent + '% of the pieces' : fmt(x.priceCents ?? 0) }}</span>
              <p>{{ x.description }}</p>
            </div>
          }
        </div>
      </section>
    }

    <section class="block">
      <div class="block__head"><h2 class="display">How it <span class="italic">goes</span></h2></div>
      <div class="block__body">
        <ol class="steps-list">
          <li><span><strong>Confirmed</strong>Your payment is accepted and each atelier receives its pieces to make.</span></li>
          <li><span><strong>In the workshop</strong>The atelier posts photos in your orders while your piece is being made.</span></li>
          <li><span><strong>Shipped</strong>You receive the carrier and the tracking number as soon as it leaves.</span></li>
          <li><span><strong>Delivered</strong>At your door, or in the room you chose with white-glove. You can then review the piece.</span></li>
        </ol>
        <a class="link-caps" routerLink="/orders">Follow my orders</a>
      </div>
    </section>
  `,
  styleUrl: './info.scss',
  styles: `
    @use 'tokens' as t;
    .table-wrap { overflow-x: auto; }
    .rates { width: 100%; min-width: 560px; border-collapse: collapse; font-size: 14px;
      th, td { padding: 18px 16px 18px 0; text-align: left; vertical-align: top; border-bottom: 1px solid t.$line; }
      thead th { font-size: 10px; font-weight: 400; letter-spacing: 0.25em; text-transform: uppercase; color: t.$text-muted;
        small { display: block; margin-top: 4px; letter-spacing: 0.05em; text-transform: none; } }
      tbody th { font-weight: 400; max-width: 320px; .display { display: block; font-size: 21px; color: t.$ink; } small { display: block; margin: 4px 0 6px; color: t.$gold; font-size: 12px; } }
      td { white-space: nowrap; color: t.$ink; } }
    .rates__desc { display: block; font-size: 13px; line-height: 1.6; color: t.$text-muted; }
    .free { padding: 16px 20px; background: t.$paper; strong { color: t.$ink; font-weight: 500; } }
    .extras { display: grid; grid-template-columns: repeat(auto-fill, minmax(240px, 1fr)); gap: 16px; }
    .extra { display: grid; gap: 6px; padding: 22px; background: t.$paper; border: 1px solid t.$line;
      p { font-size: 13px; line-height: 1.6; color: t.$text-muted; } }
    .extra__name { font-size: 20px; color: t.$ink; }
    .extra__price { font-size: 13px; color: t.$gold; }
  `,
})
export class DeliveryPage {
  protected readonly rates = signal<DeliveryRates | null>(null);
  protected readonly failed = signal(false);
  protected readonly extras = computed(() => this.rates()?.extras ?? []);

  constructor() {
    inject(ShopApi).deliveryRates().then((r) => this.rates.set(r), () => this.failed.set(true));
  }

  protected fmt(cents: number): string {
    return formatPrice(cents, 'TND');
  }

  /** "35 TND", "Free", or "—" when the method does not go there. */
  protected price(m: DeliveryRates['methods'][number], zone: string): string {
    const v = m.perOrder ? m.perOrder[zone] : m.perAtelier?.[zone];
    if (v === undefined) return '—';
    if (v === 0) return 'Free';
    return this.fmt(v) + (m.perAtelier ? ' / atelier' : '');
  }
}
