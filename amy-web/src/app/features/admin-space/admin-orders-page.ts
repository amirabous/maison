import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { friendlyError } from '../../core/auth/auth-errors';
import { SpaceShell } from '../../core/layout/space-shell/space-shell';
import { AdminApi, type AdminOrder, type AdminStats } from '../../core/shop/admin.api';
import { PricePipe } from '../../core/shop/price.pipe';
import { orderNumber } from '../../core/shop/shop.models';
import { adminLinks, ORDER_STATUS } from './admin-links';

/** AdminOrders mockup: every order on Amy. */
@Component({
  selector: 'app-admin-orders-page',
  imports: [DatePipe, PricePipe, SpaceShell],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <app-space-shell title="Administration" [admin]="true" [links]="links()">
      <div class="head">
        <div class="head__titles">
          <span class="label">{{ allCount() }} orders · {{ (stats()?.revenueCents ?? 0) | price }} sold</span>
          <h1 class="display title">All <span class="italic">orders</span></h1>
        </div>
      </div>

      <div class="toolbar">
        <div class="search">
          <label class="visually-hidden" for="order-q">Search an order number or a client</label>
          <input id="order-q" class="field__input" type="search" placeholder="Order number, client or atelier"
                 [value]="query()" (input)="query.set($any($event.target).value)" />
        </div>
        <div class="chips" role="group" aria-label="Filter by status">
          @for (c of chips(); track c.label) {
            <button type="button" class="chip" [class.is-on]="status() === c.id" [attr.aria-pressed]="status() === c.id" (click)="load(c.id)">
              {{ c.label }} {{ c.count }}
            </button>
          }
        </div>
      </div>

      @if (error()) {
        <p class="notice notice--error" role="alert">{{ error() }}</p>
      }

      @if (orders() === null) {
        <p class="empty">Loading…</p>
      } @else if (shown().length) {
        <div class="table-wrap">
          <table class="table">
            <thead><tr><th>Order</th><th>Date</th><th>Client</th><th>Ateliers</th><th>Pieces</th><th>Total</th><th>Status</th></tr></thead>
            <tbody>
              @for (o of shown(); track o._id) {
                <tr>
                  <td><span class="display">{{ number(o) }}</span></td>
                  <td class="small">{{ o.createdAt | date: 'd MMM y, HH:mm' }}</td>
                  <td>{{ o.user?.name ?? '—' }}<br /><span class="small muted">{{ o.shippingAddress.city }}</span></td>
                  <td class="small">{{ ateliers(o) }}</td>
                  <td>{{ pieces(o) }}</td>
                  <td>{{ o.totalCents | price: o.currency }}</td>
                  <td><span class="badge" [attr.data-tone]="labels[o.status].tone">{{ labels[o.status].label }}</span>
                    <br /><span class="small muted">{{ delivered(o) }}</span></td>
                </tr>
              }
            </tbody>
          </table>
        </div>
      } @else {
        <p class="empty">No orders here.</p>
      }
    </app-space-shell>
  `,
  styleUrls: ['../../core/layout/space-shell/space-page.scss', './admin-space.scss'],
})
export class AdminOrdersPage {
  private readonly api = inject(AdminApi);
  protected readonly labels = ORDER_STATUS;
  protected readonly orders = signal<AdminOrder[] | null>(null);
  protected readonly status = signal<string | undefined>(undefined);
  protected readonly query = signal('');
  protected readonly error = signal<string | null>(null);
  protected readonly stats = signal<AdminStats | null>(null);
  protected readonly links = computed(() => adminLinks(this.stats()));

  protected readonly allCount = computed(() => Object.values(this.stats()?.ordersByStatus ?? {}).reduce<number>((a, b) => a + (b ?? 0), 0));
  protected readonly chips = computed(() => {
    const by = this.stats()?.ordersByStatus ?? {};
    return [
      { id: undefined as string | undefined, label: 'All', count: this.allCount() },
      ...Object.entries(ORDER_STATUS).map(([id, s]) => ({ id: id as string | undefined, label: s.label, count: by[id] ?? 0 })),
    ];
  });
  protected readonly shown = computed(() => {
    const q = this.query().trim().toLowerCase();
    const all = this.orders() ?? [];
    if (!q) return all;
    return all.filter((o) => [this.number(o), o.user?.name ?? '', o.user?.email ?? '', this.ateliers(o)].join(' ').toLowerCase().includes(q));
  });

  constructor() {
    this.api.stats().then((s) => this.stats.set(s), () => undefined);
    this.load(undefined);
  }

  protected async load(status: string | undefined): Promise<void> {
    this.status.set(status);
    this.orders.set(null);
    this.error.set(null);
    try {
      this.orders.set((await this.api.orders(status)).items);
    } catch (e) {
      this.orders.set([]);
      this.error.set(friendlyError(e));
    }
  }

  protected number(o: AdminOrder): string {
    return orderNumber(o);
  }

  protected ateliers(o: AdminOrder): string {
    const names = o.items.map((i) => i.atelier?.atelierProfile?.shopName || i.atelier?.name || '?');
    return [...new Set(names)].join(', ');
  }

  protected pieces(o: AdminOrder): number {
    return o.items.reduce((n, i) => n + i.quantity, 0);
  }

  protected delivered(o: AdminOrder): string {
    if (o.status !== 'paid' && o.status !== 'completed') return '';
    const done = o.items.filter((i) => i.status === 'delivered').length;
    return `${done}/${o.items.length} delivered`;
  }
}
