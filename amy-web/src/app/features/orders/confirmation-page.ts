import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { friendlyError } from '../../core/auth/auth-errors';
import { AuthStore } from '../../core/auth/auth.store';
import { PricePipe } from '../../core/shop/price.pipe';
import { ShopApi } from '../../core/shop/shop.api';
import { orderNumber, type Order } from '../../core/shop/shop.models';

/** "Thank you, Camille." after placing an order (Confirmation mockup). Address: /orders/:id/confirmed */
@Component({
  selector: 'app-confirmation-page',
  imports: [RouterLink, DatePipe, PricePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="page">
      <header class="top"><a routerLink="/" class="display top__logo">AMY</a></header>
      @if (order(); as o) {
        <main class="main">
          <span class="lab">Order {{ number() }} · {{ o.createdAt | date: 'd MMMM y' }}</span>
          <h1 class="display title">Thank you,<br /><span class="italic">{{ firstName() }}.</span></h1>
          <p class="text">
            Your order is confirmed. Each atelier now prepares its own pieces and will tell you when they leave the workshop.
          </p>

          <div class="lines">
            @for (item of o.items; track item._id) {
              <div class="lines__item">
                @if (item.imageUrl) {
                  <img [src]="item.imageUrl" alt="" />
                } @else {
                  <span class="mood mood--linen lines__img"></span>
                }
                <div>
                  <span class="display lines__name">{{ item.name }}{{ item.quantity > 1 ? ' × ' + item.quantity : '' }}</span>
                  <span class="lab">{{ item.priceCents * item.quantity | price: o.currency }}</span>
                </div>
              </div>
            }
          </div>

          <div class="facts">
            <div><span class="lab">Total</span><span class="display facts__total">{{ o.totalCents | price: o.currency }}</span></div>
            <div>
              <span class="lab">{{ o.delivery?.method === 'pickup' ? 'Collected by' : 'Delivered to' }}</span>
              <span class="facts__text">{{ o.shippingAddress.line1 }}, {{ o.shippingAddress.postalCode }} {{ o.shippingAddress.city }}</span>
            </div>
            @if (o.delivery; as d) {
              <div>
                <span class="lab">{{ d.methodLabel }}</span>
                <span class="facts__text">{{ d.days }}@if (d.slot !== 'any' && d.method !== 'pickup') { · {{ d.slotLabel }} }</span>
              </div>
            }
          </div>

          @if (o.delivery; as d) {
            <dl class="bill">
              <div><dt>Pieces</dt><dd>{{ o.subtotalCents ?? 0 | price: o.currency }}</dd></div>
              <div><dt>{{ d.methodLabel }}</dt><dd>{{ o.deliveryCents ? (o.deliveryCents | price: o.currency) : 'Free' }}</dd></div>
              @for (x of d.extras; track x.key) {
                <div><dt>{{ x.label }}</dt><dd>{{ x.included ? 'Included' : (x.priceCents | price: o.currency) }}</dd></div>
              }
              @if (d.promo) {
                <div class="bill__promo"><dt>{{ d.promo.code }} · {{ d.promo.label }}</dt><dd>− {{ o.discountCents ?? 0 | price: o.currency }}</dd></div>
              }
            </dl>
            @if (d.giftMessage) {
              <blockquote class="gift-card">
                <span class="lab">Your card will read</span>
                <span class="display italic">“{{ d.giftMessage }}”</span>
              </blockquote>
            }
          }

          <div class="buttons">
            <a class="btn btn--light" routerLink="/orders">Follow my order</a>
            <a class="btn btn--outline" routerLink="/shop">Keep browsing</a>
          </div>
        </main>
      } @else if (error()) {
        <main class="main"><p role="alert">{{ error() }}</p><a class="btn btn--light" routerLink="/orders">My orders</a></main>
      }
    </div>
  `,
  styles: `
    @use 'tokens' as t;
    .page { min-height: 100vh; display: flex; flex-direction: column; background: t.$night; color: t.$bone; }
    .top { padding: 24px t.$gutter-phone; display: flex; justify-content: center; border-bottom: 1px solid rgba(236, 232, 225, 0.12); }
    .top__logo { font-size: 30px; letter-spacing: 0.5em; padding-left: 0.5em; text-decoration: none; }
    .lab { font-size: 10px; font-weight: t.$weight-regular; letter-spacing: 0.3em; text-transform: uppercase; color: rgba(236, 232, 225, 0.6); }
    .main {
      flex: 1; width: 100%; max-width: 1080px; margin: 0 auto; padding: 120px 24px;
      display: flex; flex-direction: column; align-items: center; gap: 40px; text-align: center;
      @media (max-width: 600px) { padding: 72px t.$gutter-phone; }
    }
    .title { font-size: clamp(56px, 7vw, 104px); line-height: 0.92; }
    .text { max-width: 540px; font-size: 16px; line-height: 1.9; color: rgba(236, 232, 225, 0.75); }
    .lines { width: 100%; display: flex; flex-wrap: wrap; gap: 24px; justify-content: center; padding-top: 24px; }
    .lines__item {
      flex: 1 1 320px; max-width: 460px; display: flex; gap: 20px; align-items: center; padding: 20px;
      border: 1px solid rgba(236, 232, 225, 0.15); text-align: left;
      img, .lines__img { flex: 0 0 88px; width: 88px; height: 104px; object-fit: cover; }
      div { display: flex; flex-direction: column; gap: 6px; }
    }
    .lines__name { font-size: 22px; }
    .facts {
      width: 100%; display: flex; gap: 24px 48px; flex-wrap: wrap; justify-content: center; padding: 24px 0;
      border-block: 1px solid rgba(236, 232, 225, 0.15);
      div { display: flex; flex-direction: column; gap: 6px; }
    }
    .facts__total { font-size: 32px; }
    .facts__text { font-size: 15px; padding-top: 8px; }
    .bill {
      width: 100%; max-width: 520px; margin: 0; display: flex; flex-direction: column; gap: 12px;
      div { display: flex; justify-content: space-between; gap: 16px; font-size: 14px; }
      dt { color: rgba(236, 232, 225, 0.65); text-align: left; }
      dd { margin: 0; white-space: nowrap; }
    }
    .bill__promo dd { color: t.$gold; }
    .gift-card {
      margin: 0; padding: 32px 40px; display: flex; flex-direction: column; gap: 14px;
      border: 1px solid t.$gold-faint; background: rgba(201, 167, 122, 0.06);
      .display { font-size: 26px; line-height: 1.3; }
    }
    .buttons { display: flex; gap: 12px; flex-wrap: wrap; justify-content: center; }
    .btn--outline { border-color: t.$bone; background: transparent; color: t.$bone; &:hover { background: t.$bone; color: t.$ink; } }
  `,
})
export class ConfirmationPage {
  private readonly api = inject(ShopApi);
  private readonly user = inject(AuthStore).user;
  readonly id = input.required<string>();

  protected readonly order = signal<Order | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly number = computed(() => (this.order() ? orderNumber(this.order()!) : ''));
  protected readonly firstName = computed(() => (this.user()?.name ?? '').split(' ')[0]);

  constructor() {
    effect(() => {
      this.api.order(this.id()).then(
        (o) => this.order.set(o),
        (e) => this.error.set(friendlyError(e)),
      );
    });
  }
}
