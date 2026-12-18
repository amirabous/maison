import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core';
import { RouterLink } from '@angular/router';
import { isDarkMood, moodFor } from '../../core/shop/mood';
import { PricePipe } from '../../core/shop/price.pipe';
import type { Product } from '../../core/shop/shop.models';

/** One piece in a grid: photo, name, price, atelier (Shop mockup). */
@Component({
  selector: 'app-product-card',
  imports: [RouterLink, PricePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @let p = product();
    <a class="card" [routerLink]="['/shop', p._id]">
      <div class="card__img mood mood--{{ mood() }}" [style.height.px]="height()" [class.is-dark]="dark()">
        @if (p.imageUrls[0]) {
          <img class="card__photo" [src]="p.imageUrls[0]" [alt]="p.name" loading="lazy" />
        }
        @if (p.imageUrls[1]) {
          <!-- a second angle that fades in on hover -->
          <img class="card__photo card__photo--alt" [src]="p.imageUrls[1]" alt="" loading="lazy" />
        }
        @if (p.stock > 0 && p.stock <= 3) {
          <span class="card__badge">Last pieces</span>
        } @else if (p.stock === 0) {
          <span class="card__badge">Sold out</span>
        }
      </div>
      <div class="card__row">
        <span class="display card__name">{{ p.name }}</span>
        <span class="card__price">{{ p.priceCents | price: p.currency }}</span>
      </div>
      @if (showAtelier()) {
        <span class="card__atelier">{{ p.atelier.atelierProfile?.shopName || p.atelier.name }}</span>
      }
    </a>
    @if (quickable()) {
      <button type="button" class="card__quick" [style.top.px]="height() - 64" (click)="quickView.emit(p)">Quick view</button>
    }
  `,
  styles: `
    @use 'tokens' as t;
    :host { display: block; min-width: 0; }
    .card { display: flex; flex-direction: column; gap: 16px; text-decoration: none; color: inherit; }
    .card__img { position: relative; overflow: hidden; }
    :host { position: relative; }
    .card__photo { position: absolute; inset: 0; width: 100%; height: 100%; object-fit: cover; transition: opacity 0.8s t.$ease-lux, transform 1.4s t.$ease-lux; }
    .card__photo--alt { opacity: 0; }
    .card:hover .card__photo { transform: scale(1.04); }
    .card:hover .card__photo--alt { opacity: 1; }
    .card__quick {
      position: absolute; left: 50%; translate: -50% 8px; padding: 14px 26px; border: 0;
      background: rgba(236, 232, 225, 0.94); color: t.$ink; font: inherit; font-size: 10px;
      letter-spacing: 0.3em; text-transform: uppercase; cursor: pointer; opacity: 0;
      transition: opacity 0.4s t.$ease-lux, translate 0.4s t.$ease-lux, background 0.3s;
      &:hover { background: t.$ink; color: t.$bone; }
      &:focus-visible { opacity: 1; translate: -50% 0; }
      @media (hover: none) { opacity: 1; translate: -50% 0; padding: 10px 16px; }
    }
    :host(:hover) .card__quick { opacity: 1; translate: -50% 0; }
    .card__badge {
      position: absolute; top: 18px; left: 20px;
      font-size: 10px; font-weight: t.$weight-regular; letter-spacing: 0.32em; text-transform: uppercase;
      .is-dark & { color: t.$bone; }
    }
    .card__row { display: flex; justify-content: space-between; gap: 12px; align-items: baseline; }
    .card__name { font-size: 24px; line-height: 1.1; }
    .card__price { font-size: 14px; white-space: nowrap; }
    .card__atelier {
      margin-top: -6px; font-size: 10px; font-weight: t.$weight-regular;
      letter-spacing: 0.32em; text-transform: uppercase; color: t.$text-muted;
    }
    a:hover .card__name { text-decoration: underline; text-decoration-thickness: 1px; text-underline-offset: 4px; }
  `,
})
export class ProductCard {
  readonly product = input.required<Product>();
  readonly height = input(480);
  readonly showAtelier = input(true);
  /** Show the "Quick view" button (the shop opens the window). */
  readonly quickable = input(false);
  readonly quickView = output<Product>();
  protected readonly mood = computed(() => moodFor(this.product()));
  protected readonly dark = computed(() => isDarkMood(this.mood()));
}
