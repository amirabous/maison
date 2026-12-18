import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { friendlyError } from '../../core/auth/auth-errors';
import { ShopApi } from '../../core/shop/shop.api';
import type { Product, PublicAtelier } from '../../core/shop/shop.models';
import { ProductCard } from '../shop/product-card';

/** /ateliers/:id — an atelier's public page: logo, story, how they ship, and all their pieces. */
@Component({
  selector: 'app-atelier-page',
  imports: [RouterLink, ProductCard],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (error()) {
      <div class="container page"><p class="muted" role="alert">{{ error() }}</p><a class="line" routerLink="/shop">Back to the collections</a></div>
    } @else if (atelier(); as a) {
      <div class="container page">
        <header class="hero">
          @if (a.avatarUrl) {
            <img class="hero__logo" [src]="a.avatarUrl" [alt]="name() + ' logo'" />
          } @else {
            <span class="hero__logo hero__logo--empty mood mood--walnut" aria-hidden="true">{{ name().charAt(0) }}</span>
          }
          <div class="hero__text">
            <span class="caption muted">Atelier{{ a.atelierProfile?.city ? ' · ' + a.atelierProfile?.city : '' }}{{ a.atelierProfile?.foundedYear ? ' · since ' + a.atelierProfile?.foundedYear : '' }}</span>
            <h1 class="display hero__title">{{ name() }}</h1>
            @if (a.atelierProfile?.description) { <p class="hero__story">{{ a.atelierProfile?.description }}</p> }
          </div>
        </header>

        <dl class="facts">
          @if (a.atelierProfile?.craftspeople) { <div><dt class="caption muted">Craftspeople</dt><dd>{{ a.atelierProfile?.craftspeople }}</dd></div> }
          @if (a.atelierProfile?.leadTime) { <div><dt class="caption muted">Made in</dt><dd>{{ a.atelierProfile?.leadTime }}</dd></div> }
          @if (a.atelierProfile?.shipsTo) { <div><dt class="caption muted">Ships to</dt><dd>{{ a.atelierProfile?.shipsTo }}</dd></div> }
          @if (a.atelierProfile?.returnsPolicy) { <div><dt class="caption muted">Returns</dt><dd>{{ a.atelierProfile?.returnsPolicy }}</dd></div> }
          @if (a.atelierProfile?.ratingCount) { <div><dt class="caption muted">Rating</dt><dd>{{ a.atelierProfile?.ratingAvg }} / 5 · {{ a.atelierProfile?.ratingCount }} reviews</dd></div> }
        </dl>

        <section class="pieces">
          <h2 class="display pieces__title">The <span class="italic">collection</span> · {{ pieces()?.length ?? '' }}</h2>
          @if (pieces(); as list) {
            <div class="grid">
              @for (p of list; track p._id) { <app-product-card [product]="p" [showAtelier]="false" /> }
              @empty { <p class="muted">No pieces in the shop right now.</p> }
            </div>
          } @else {
            <p class="muted">Loading…</p>
          }
        </section>
      </div>
    } @else {
      <div class="container page"><p class="muted">Loading…</p></div>
    }
  `,
  styles: `
    @use 'tokens' as t;
    .page { padding-top: 64px; padding-bottom: 120px; display: flex; flex-direction: column; gap: 56px; }
    .hero { display: flex; gap: 40px; align-items: center; flex-wrap: wrap; }
    .hero__logo { flex: 0 0 160px; width: 160px; height: 160px; object-fit: cover; }
    .hero__logo--empty { display: flex; align-items: center; justify-content: center; font-family: t.$font-display; font-size: 64px; color: t.$bone; }
    .hero__text { flex: 1 1 360px; display: flex; flex-direction: column; gap: 16px; }
    .hero__title { font-size: clamp(48px, 7vw, 88px); line-height: 0.95; }
    .hero__story { max-width: 620px; font-size: 16px; line-height: 1.9; color: t.$text-body; white-space: pre-line; }
    .facts { margin: 0; display: grid; grid-template-columns: repeat(auto-fit, minmax(180px, 1fr)); gap: 24px; padding: 28px 0; border-top: 1px solid t.$line; border-bottom: 1px solid t.$line;
      div { display: flex; flex-direction: column; gap: 6px; } dd { margin: 0; font-size: 15px; } }
    .facts:empty { display: none; }
    .pieces { display: flex; flex-direction: column; gap: 32px; }
    .pieces__title { font-size: 40px; }
    .grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(min(240px, 100%), 1fr)); gap: 48px 28px; }
  `,
})
export class AtelierPage {
  private readonly shop = inject(ShopApi);
  readonly id = input.required<string>();
  protected readonly atelier = signal<PublicAtelier | null>(null);
  protected readonly pieces = signal<Product[] | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly name = computed(() => this.atelier()?.atelierProfile?.shopName || this.atelier()?.name || '');

  constructor() {
    effect(() => {
      const id = this.id();
      this.atelier.set(null);
      this.pieces.set(null);
      this.error.set(null);
      this.shop.atelier(id).then(
        (a) => this.atelier.set(a),
        (e) => this.error.set(friendlyError(e)),
      );
      this.shop.products({ atelier: id, limit: 48 }).then(
        (page) => this.pieces.set(page.items),
        () => this.pieces.set([]),
      );
    });
  }
}
