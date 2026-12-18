import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { friendlyError } from '../../core/auth/auth-errors';
import { AuthStore } from '../../core/auth/auth.store';
import { SpaceShell } from '../../core/layout/space-shell/space-shell';
import { AtelierApi } from '../../core/shop/atelier.api';
import { moodFor } from '../../core/shop/mood';
import { PricePipe, formatPrice } from '../../core/shop/price.pipe';
import { ShopApi } from '../../core/shop/shop.api';
import type { Category, MyPiece, Sale } from '../../core/shop/shop.models';
import { atelierLinks, countToPrepare } from './atelier-links';
import { ITEM_LABELS, saleRows, type SaleRow } from './sale-rows';

/** "Good morning, Atelier Nord" (Vendor mockup): figures, orders to prepare, the collection. */
@Component({
  selector: 'app-atelier-dash-page',
  imports: [RouterLink, DatePipe, PricePipe, SpaceShell],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './atelier-dash-page.html',
  styleUrl: '../../core/layout/space-shell/space-page.scss',
})
export class AtelierDashPage {
  private readonly api = inject(AtelierApi);
  protected readonly user = inject(AuthStore).user;

  protected readonly sales = signal<Sale[]>([]);
  protected readonly pieces = signal<MyPiece[]>([]);
  private readonly categories = signal<Category[]>([]);
  protected readonly loading = signal(true);
  protected readonly error = signal<string | null>(null);
  protected readonly busy = signal<string | null>(null);
  protected readonly today = new Date();
  protected readonly labels = ITEM_LABELS;

  protected readonly links = computed(() => atelierLinks(countToPrepare(this.sales())));
  protected readonly shopName = computed(() => this.user()?.atelierProfile?.shopName || this.user()?.name || '');
  protected readonly greeting = computed(() => {
    const h = this.today.getHours();
    return h < 12 ? 'Good morning' : h < 18 ? 'Good afternoon' : 'Good evening';
  });
  /** Items still on their way: to prepare, then shipped. */
  protected readonly open = computed(() =>
    saleRows(this.sales().filter((s) => s.orderStatus === 'paid')).filter((r) => r.item.status === 'pending' || r.item.status === 'shipped'),
  );

  protected readonly kpis = computed(() => {
    const now = new Date();
    const month = now.toLocaleDateString('en-GB', { month: 'long' });
    const thisMonth = saleRows(this.sales()).filter((r) => {
      const d = new Date(r.sale.createdAt);
      return r.item.status !== 'cancelled' && d.getMonth() === now.getMonth() && d.getFullYear() === now.getFullYear();
    });
    const sold = thisMonth.reduce((sum, r) => sum + r.item.priceCents * r.item.quantity, 0);
    const count = thisMonth.reduce((n, r) => n + r.item.quantity, 0);
    const toPrepare = countToPrepare(this.sales());
    const published = this.pieces().filter((p) => p.status === 'active').length;
    const drafts = this.pieces().filter((p) => p.status === 'archived').length;
    const profile = this.user()?.atelierProfile;
    return [
      { label: `Sales — ${month}`, value: formatPrice(sold, 'TND'), note: `${count} ${count === 1 ? 'piece' : 'pieces'}`, alert: false },
      { label: 'To prepare', value: String(toPrepare), note: toPrepare ? 'Ship them soon' : 'All shipped', alert: toPrepare > 0 },
      { label: 'Published', value: String(published), note: drafts ? `${drafts} hidden from the shop` : 'Every piece is online', alert: false },
      { label: 'Rating', value: profile?.ratingCount ? profile.ratingAvg.toFixed(1) : '—', note: `${profile?.ratingCount ?? 0} verified reviews`, alert: false },
    ];
  });

  constructor() {
    void this.load();
    inject(ShopApi).categories().then((list) => this.categories.set(list), () => undefined);
  }

  private async load(): Promise<void> {
    try {
      const [sales, pieces] = await Promise.all([this.api.sales(), this.api.myPieces()]);
      this.sales.set(sales.items);
      this.pieces.set(pieces.items);
    } catch (e) {
      this.error.set(friendlyError(e));
    } finally {
      this.loading.set(false);
    }
  }

  protected categoryName(id: string): string {
    return this.categories().find((c) => c._id === id)?.name ?? '';
  }

  protected mood(p: MyPiece): string {
    return moodFor(p);
  }

  /** The next step of an item: to prepare → shipped → delivered. */
  protected async advance(row: SaleRow): Promise<void> {
    const next = row.item.status === 'pending' ? 'shipped' : 'delivered';
    this.busy.set(row.item._id);
    this.error.set(null);
    try {
      await this.api.updateItem(row.sale.orderId, row.item._id, next);
      this.sales.set((await this.api.sales()).items);
    } catch (e) {
      this.error.set(friendlyError(e));
    } finally {
      this.busy.set(null);
    }
  }
}
