import {
  ChangeDetectionStrategy, Component, ElementRef, afterNextRender, computed, inject, input, output, signal, viewChild,
} from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { friendlyError } from '../../core/auth/auth-errors';
import { AuthStore } from '../../core/auth/auth.store';
import { PricePipe } from '../../core/shop/price.pipe';
import { ShopApi } from '../../core/shop/shop.api';
import type { Product } from '../../core/shop/shop.models';

/**
 * "Quick view": a piece's photos, details and "Add to bag", without leaving the shop.
 * Uses the browser's own <dialog> (Esc closes it, focus stays inside).
 */
@Component({
  selector: 'app-quick-view',
  imports: [RouterLink, PricePipe],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @let p = product();
    <dialog #dialog class="qv" [attr.aria-label]="p.name" (cancel)="close()" (click)="backdrop($event)">
      <div class="qv__inner">
        <div class="qv__media">
          @if (p.imageUrls.length) {
            <img class="qv__img" [src]="p.imageUrls[photo()]" [alt]="p.name" />
            @if (p.imageUrls.length > 1) {
              <button type="button" class="qv__arrow qv__arrow--prev" (click)="step(-1)" aria-label="Previous photo">‹</button>
              <button type="button" class="qv__arrow qv__arrow--next" (click)="step(1)" aria-label="Next photo">›</button>
              <div class="qv__thumbs">
                @for (url of p.imageUrls; track url; let i = $index) {
                  <button type="button" class="qv__thumb" [class.is-on]="i === photo()" (click)="photo.set(i)" [attr.aria-label]="'Photo ' + (i + 1)">
                    <img [src]="url" alt="" />
                  </button>
                }
              </div>
            }
          } @else {
            <div class="qv__img mood mood--linen"></div>
          }
        </div>

        <div class="qv__body">
          <button type="button" class="qv__close" (click)="close()" aria-label="Close">✕</button>
          <span class="qv__lab">{{ p.atelier.atelierProfile?.shopName || p.atelier.name }} · {{ p.category.name }}</span>
          <h2 class="display qv__name">{{ p.name }}</h2>
          <span class="qv__price">{{ p.priceCents | price: p.currency }}</span>
          @if (p.description) { <p class="qv__text">{{ p.description }}</p> }

          <dl class="qv__facts">
            @if (p.material) { <div><dt>Material</dt><dd>{{ p.material }}</dd></div> }
            @if (p.color) { <div><dt>Tone</dt><dd>{{ p.color }}</dd></div> }
            @if (p.style) { <div><dt>Style</dt><dd>{{ p.style }}</dd></div> }
            @if (size()) { <div><dt>Size</dt><dd>{{ size() }}</dd></div> }
            <div><dt>Availability</dt><dd>{{ p.stock === 0 ? 'Sold out' : p.stock <= 3 ? 'Only ' + p.stock + ' left' : 'In stock' }}</dd></div>
          </dl>

          @if (auth.canShop()) {
            <div class="qv__buy">
              <div class="qv__qty">
                <button type="button" (click)="qty(-1)" [disabled]="quantity() <= 1" aria-label="One less">−</button>
                <span>{{ quantity() }}</span>
                <button type="button" (click)="qty(1)" [disabled]="quantity() >= p.stock" aria-label="One more">+</button>
              </div>
              <button type="button" class="btn qv__add" (click)="add()" [disabled]="busy() || p.stock === 0">
                {{ p.stock === 0 ? 'Sold out' : busy() ? 'Adding…' : 'Add to bag' }}
              </button>
            </div>
          }
          @if (message(); as m) {
            <p class="qv__msg" [class.is-error]="!m.ok" role="status">
              {{ m.text }} @if (m.ok) { <a routerLink="/cart" (click)="close()">See the bag →</a> }
            </p>
          }
          <a class="line qv__more" [routerLink]="['/shop', p._id]" (click)="close()">The full story of this piece</a>
        </div>
      </div>
    </dialog>
  `,
  styles: `
    @use 'tokens' as t;
    .qv {
      width: min(1080px, calc(100vw - 32px)); max-height: calc(100vh - 32px); padding: 0; border: 0;
      background: t.$bone; color: t.$ink; overflow: auto;
      &::backdrop { background: rgba(14, 13, 12, 0.72); backdrop-filter: blur(6px); }
      &[open] { animation: qv-in 0.5s t.$ease-lux; }
    }
    @keyframes qv-in { from { opacity: 0; transform: translateY(24px) scale(0.98); } }
    .qv__inner { display: flex; flex-wrap: wrap; }
    .qv__media { position: relative; flex: 1 1 420px; min-height: 420px; background: t.$paper; }
    .qv__img { display: block; width: 100%; height: 100%; min-height: 420px; max-height: 720px; object-fit: cover; }
    .qv__arrow {
      position: absolute; top: 50%; translate: 0 -50%; width: 44px; height: 44px; border: 0; border-radius: 50%;
      background: rgba(236, 232, 225, 0.85); color: t.$ink; font-size: 22px; cursor: pointer;
      &:hover { background: t.$bone; }
    }
    .qv__arrow--prev { left: 16px; }
    .qv__arrow--next { right: 16px; }
    .qv__thumbs { position: absolute; left: 16px; bottom: 16px; display: flex; gap: 8px; }
    .qv__thumb {
      width: 52px; height: 52px; padding: 0; border: 1px solid transparent; background: none; cursor: pointer; opacity: 0.7;
      img { width: 100%; height: 100%; object-fit: cover; }
      &.is-on { border-color: t.$gold; opacity: 1; }
    }
    .qv__body { position: relative; flex: 1 1 380px; padding: 56px 48px 48px; display: flex; flex-direction: column; gap: 18px;
      @media (max-width: 600px) { padding: 40px 20px 32px; } }
    .qv__close { position: absolute; top: 16px; right: 16px; width: 40px; height: 40px; border: 0; background: none; font-size: 16px; cursor: pointer; &:hover { color: t.$gold; } }
    .qv__lab { font-size: 10px; letter-spacing: 0.3em; text-transform: uppercase; color: t.$text-muted; }
    .qv__name { font-size: clamp(36px, 4vw, 52px); line-height: 0.95; margin: 0; }
    .qv__price { font-size: 18px; }
    .qv__text { margin: 0; font-size: 14px; line-height: 1.8; color: t.$text-body; }
    .qv__facts { margin: 0; display: grid; grid-template-columns: 1fr 1fr; gap: 14px 24px; padding: 18px 0; border-block: 1px solid t.$line;
      dt { font-size: 9px; letter-spacing: 0.3em; text-transform: uppercase; color: t.$text-muted; }
      dd { margin: 4px 0 0; font-size: 14px; } }
    .qv__buy { display: flex; gap: 12px; }
    .qv__qty { display: flex; align-items: center; border: 1px solid rgba(20, 18, 15, 0.25);
      button { width: 40px; height: 100%; border: 0; background: none; font-size: 18px; cursor: pointer; &:disabled { opacity: 0.3; } }
      span { min-width: 28px; text-align: center; } }
    .qv__add { flex: 1; }
    .qv__msg { margin: 0; font-size: 13px; &.is-error { color: t.$danger; } a { color: inherit; } }
    .qv__more { align-self: flex-start; }
  `,
})
export class QuickView {
  private readonly api = inject(ShopApi);
  private readonly router = inject(Router);
  protected readonly auth = inject(AuthStore);

  readonly product = input.required<Product>();
  readonly closed = output<void>();

  private readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');
  protected readonly photo = signal(0);
  protected readonly quantity = signal(1);
  protected readonly busy = signal(false);
  protected readonly message = signal<{ ok: boolean; text: string } | null>(null);

  protected readonly size = computed(() => {
    const d = this.product().dimensionsCm;
    if (!d?.width) return '';
    return `${d.width} × ${d.depth ?? '–'} × ${d.height ?? '–'} cm`;
  });

  constructor() {
    afterNextRender(() => this.dialog().nativeElement.showModal());
  }

  protected step(by: number): void {
    const n = this.product().imageUrls.length;
    this.photo.update((i) => (i + by + n) % n);
  }

  protected qty(by: number): void {
    this.quantity.update((q) => Math.min(this.product().stock, Math.max(1, q + by)));
  }

  protected async add(): Promise<void> {
    if (!this.auth.isLoggedIn()) {
      this.close();
      void this.router.navigate(['/login'], { queryParams: { returnUrl: this.router.url } });
      return;
    }
    this.busy.set(true);
    this.message.set(null);
    try {
      await this.api.addToCart(this.product()._id, this.quantity());
      this.message.set({ ok: true, text: 'Added to your bag.' });
    } catch (e) {
      this.message.set({ ok: false, text: friendlyError(e) });
    } finally {
      this.busy.set(false);
    }
  }

  /** A click on the dark area around the window closes it. */
  protected backdrop(event: MouseEvent): void {
    if (event.target === this.dialog().nativeElement) this.close();
  }

  protected close(): void {
    this.dialog().nativeElement.close();
    this.closed.emit();
  }
}
