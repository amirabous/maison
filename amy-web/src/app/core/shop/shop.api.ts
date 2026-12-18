import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { environment } from '../../../environments/environment';
import { CartCountStore } from '../cart/cart-count.store';
import type { CartView, Category, DeliveryChoice, DeliveryOptions, DeliveryRates, Order, Paged, Product, PublicAtelier, Quote, Review, ShippingAddress } from './shop.models';

export interface ProductFilters {
  category?: string;
  atelier?: string;
  style?: string;
  material?: string;
  color?: string;
  minPrice?: number;
  maxPrice?: number;
  sort?: 'newest' | 'price_asc' | 'price_desc' | 'rating';
  q?: string;
  page?: number;
  limit?: number;
}

/** Every call the shop pages make to the Amy API, in one place. */
@Injectable({ providedIn: 'root' })
export class ShopApi {
  private readonly http = inject(HttpClient);
  private readonly cartCount = inject(CartCountStore);
  private readonly api = environment.apiUrl;

  // ── Catalog (public) ──────────────────────────────────────────────────────
  categories(): Promise<Category[]> {
    return firstValueFrom(this.http.get<Category[]>(`${this.api}/categories`));
  }

  products(filters: ProductFilters = {}): Promise<Paged<Product>> {
    let params = new HttpParams();
    for (const [key, value] of Object.entries(filters)) {
      if (value !== undefined && value !== '') params = params.set(key, String(value));
    }
    return firstValueFrom(this.http.get<Paged<Product>>(`${this.api}/products`, { params }));
  }

  /** Every approved atelier (for the names sliding on the home page). */
  ateliers(limit = 50): Promise<Paged<PublicAtelier>> {
    return firstValueFrom(this.http.get<Paged<PublicAtelier>>(`${this.api}/ateliers`, { params: { limit, sort: 'name' } }));
  }

  /** An atelier's public page (logo, story, shipping). */
  atelier(id: string): Promise<PublicAtelier> {
    return firstValueFrom(this.http.get<PublicAtelier>(`${this.api}/ateliers/${id}`));
  }

  product(id: string): Promise<Product> {
    return firstValueFrom(this.http.get<Product>(`${this.api}/products/${id}`));
  }

  reviews(productId: string): Promise<Paged<Review>> {
    const params = { targetType: 'product', targetId: productId, limit: 5 };
    return firstValueFrom(this.http.get<Paged<Review>>(`${this.api}/reviews`, { params }));
  }

  // ── Bag (signed in) — every change also updates "Bag (n)" in the header ──
  async cart(): Promise<CartView> {
    return this.counted(await firstValueFrom(this.http.get<CartView>(`${this.api}/cart`)));
  }

  async addToCart(productId: string, quantity = 1): Promise<CartView> {
    const body = { productId, quantity };
    return this.counted(await firstValueFrom(this.http.post<CartView>(`${this.api}/cart/items`, body)));
  }

  async setQuantity(productId: string, quantity: number): Promise<CartView> {
    const url = `${this.api}/cart/items/${productId}`;
    return this.counted(await firstValueFrom(this.http.put<CartView>(url, { quantity })));
  }

  // ── Delivery ──────────────────────────────────────────────────────────────
  /** The public delivery price list (cached for the visit). */
  deliveryRates(): Promise<DeliveryRates> {
    this.rates ??= firstValueFrom(this.http.get<DeliveryRates>(`${this.api}/orders/delivery-rates`));
    this.rates.catch(() => (this.rates = undefined));
    return this.rates;
  }
  private rates?: Promise<DeliveryRates>;

  deliveryOptions(country: string): Promise<DeliveryOptions> {
    return firstValueFrom(this.http.get<DeliveryOptions>(`${this.api}/orders/delivery-options`, { params: { country } }));
  }

  quote(country: string, delivery: DeliveryChoice): Promise<Quote> {
    return firstValueFrom(this.http.post<Quote>(`${this.api}/orders/quote`, { country, ...delivery }));
  }

  async checkout(
    shippingAddress: ShippingAddress,
    delivery: DeliveryChoice,
    simulatePayment: 'success' | 'failure' = 'success',
  ): Promise<Order> {
    const order = await firstValueFrom(
      this.http.post<Order>(`${this.api}/orders/checkout`, { shippingAddress, delivery, simulatePayment }),
    );
    this.cartCount.clear();
    return order;
  }

  // ── Orders ────────────────────────────────────────────────────────────────
  orders(): Promise<Paged<Order>> {
    return firstValueFrom(this.http.get<Paged<Order>>(`${this.api}/orders`, { params: { limit: 50 } }));
  }

  order(id: string): Promise<Order> {
    return firstValueFrom(this.http.get<Order>(`${this.api}/orders/${id}`));
  }

  cancelOrder(id: string): Promise<Order> {
    return firstValueFrom(this.http.post<Order>(`${this.api}/orders/${id}/cancel`, {}));
  }

  // ── Favorites ─────────────────────────────────────────────────────────────
  async favoriteProductIds(): Promise<Set<string>> {
    const favorites = await firstValueFrom(
      this.http.get<{ targetId: string }[]>(`${this.api}/favorites`, { params: { type: 'product' } }),
    );
    return new Set(favorites.map((f) => f.targetId));
  }

  setFavorite(productId: string, on: boolean): Promise<unknown> {
    const url = `${this.api}/favorites/product/${productId}`;
    return firstValueFrom(on ? this.http.put(url, {}) : this.http.delete(url));
  }

  private counted(cart: CartView): CartView {
    this.cartCount.set(cart.items.reduce((sum, line) => sum + line.quantity, 0));
    return cart;
  }

  // ── Contact page ──────────────────────────────────────────────────────────
  /** Sends a message to the Amy team (no login needed). */
  contact(message: { name: string; email: string; topic: string; orderNumber?: string; message: string }): Promise<{ received: boolean }> {
    return firstValueFrom(this.http.post<{ received: boolean }>(`${this.api}/contact`, message));
  }
}
