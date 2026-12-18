import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { friendlyError } from '../../core/auth/auth-errors';
import { AuthStore } from '../../core/auth/auth.store';
import { moodFor } from '../../core/shop/mood';
import { PricePipe, formatPrice } from '../../core/shop/price.pipe';
import { ShopApi } from '../../core/shop/shop.api';
import { recentlyViewed, rememberViewed } from '../../core/shop/recently-viewed';
import type { DeliveryRates, Product, Review } from '../../core/shop/shop.models';
import { Piece3d } from './piece-3d';
import { ProductCard } from './product-card';

type Section = 'dimensions' | 'materials' | 'delivery' | 'atelier';

/** One piece (Product mockup). The address is /shop/<product id>. */
@Component({
  selector: 'app-product-page',
  imports: [RouterLink, PricePipe, DatePipe, ProductCard, Piece3d],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './product-page.html',
  styleUrl: './product-page.scss',
})
export class ProductPage {
  private readonly api = inject(ShopApi);
  protected readonly auth = inject(AuthStore);
  private readonly router = inject(Router);

  /** From the address /shop/:id (withComponentInputBinding in app.config.ts). */
  readonly id = input.required<string>();

  protected readonly product = signal<Product | null>(null);
  protected readonly reviews = signal<Review[]>([]);
  protected readonly related = signal<Product[]>([]);
  /** Pieces seen before on this device (not this one). */
  protected readonly recent = signal<Product[]>([]);
  protected readonly rates = signal<DeliveryRates | null>(null);
  /** "From 35 TND · free from 3 000 TND" for the standard delivery in Tunisia. */
  protected readonly deliveryLine = computed(() => {
    const r = this.rates();
    const standard = r?.methods.find((m) => m.key === 'standard')?.perAtelier?.['tunisia'];
    if (!r || standard === undefined) return '';
    return `Standard delivery ${formatPrice(standard)} · free from ${formatPrice(r.freeStandardFromCents)} · express and white-glove at checkout`;
  });
  protected readonly notFound = signal(false);
  protected readonly quantity = signal(1);
  protected readonly busy = signal(false);
  protected readonly message = signal<{ ok: boolean; text: string } | null>(null);
  protected readonly favorite = signal(false);
  protected readonly open = signal<Section | null>('dimensions');

  protected readonly mood = computed(() => (this.product() ? moodFor(this.product()!) : 'linen'));
  /** "Lune lounge chair" → "Lune" + italic "lounge chair", like the mockup. */
  protected readonly nameParts = computed(() => {
    const [first, ...rest] = (this.product()?.name ?? '').split(' ');
    return { first, rest: rest.join(' ') };
  });
  protected readonly atelierName = computed(() => {
    const a = this.product()?.atelier;
    return a?.atelierProfile?.shopName || a?.name || '';
  });

  constructor() {
    effect(() => void this.load(this.id()));
  }

  private async load(id: string): Promise<void> {
    this.product.set(null);
    this.notFound.set(false);
    this.message.set(null);
    this.quantity.set(1);
    try {
      const product = await this.api.product(id);
      this.product.set(product);
      this.recent.set(recentlyViewed().filter((p) => p._id !== id).slice(0, 4));
      rememberViewed(product);
      this.api.deliveryRates().then((r) => this.rates.set(r), () => undefined);
      const [reviews, related] = await Promise.all([
        this.api.reviews(id).catch(() => ({ items: [] as Review[] })),
        this.api.products({ category: product.category._id, limit: 5 }).catch(() => ({ items: [] as Product[] })),
      ]);
      this.reviews.set(reviews.items);
      this.related.set(related.items.filter((p) => p._id !== id).slice(0, 4));
      if (this.auth.isClient()) {
        this.api.favoriteProductIds().then((ids) => this.favorite.set(ids.has(id)), () => undefined);
      }
    } catch {
      this.notFound.set(true);
    }
  }

  /** "35 TND" or "—" when a method does not go to that zone. */
  protected rate(m: DeliveryRates['methods'][number], zone: string): string {
    const v = m.perOrder ? m.perOrder[zone] : m.perAtelier?.[zone];
    if (v === undefined) return '—';
    return v === 0 ? 'Free' : formatPrice(v);
  }

  /** Scrolls down to the 3D view. */
  protected show3d(): void {
    document.getElementById('in-3d')?.scrollIntoView({ behavior: 'smooth', block: 'center' });
  }

  protected toggle(section: Section): void {
    this.open.update((current) => (current === section ? null : section));
  }

  protected changeQuantity(step: number): void {
    const max = this.product()?.stock ?? 1;
    this.quantity.update((q) => Math.min(max, Math.max(1, q + step)));
  }

  /** Signed out → go to Sign in first, then come back here. */
  private needLogin(): boolean {
    if (this.auth.isLoggedIn()) return false;
    void this.router.navigate(['/login'], { queryParams: { returnUrl: this.router.url } });
    return true;
  }

  protected async addToBag(): Promise<void> {
    const product = this.product();
    if (!product || this.needLogin()) return;
    this.busy.set(true);
    this.message.set(null);
    try {
      await this.api.addToCart(product._id, this.quantity());
      this.message.set({ ok: true, text: `Added to your bag.` });
    } catch (e) {
      this.message.set({ ok: false, text: friendlyError(e) });
    } finally {
      this.busy.set(false);
    }
  }

  protected async toggleFavorite(): Promise<void> {
    const product = this.product();
    if (!product || this.needLogin()) return;
    const next = !this.favorite();
    this.favorite.set(next);
    try {
      await this.api.setFavorite(product._id, next);
    } catch (e) {
      this.favorite.set(!next);
      this.message.set({ ok: false, text: friendlyError(e) });
    }
  }
}
