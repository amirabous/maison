import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { friendlyError } from '../../core/auth/auth-errors';
import { SpaceShell } from '../../core/layout/space-shell/space-shell';
import { AtelierApi } from '../../core/shop/atelier.api';
import { PricePipe } from '../../core/shop/price.pipe';
import type { OrderItemStatus, Sale } from '../../core/shop/shop.models';
import { atelierLinks, countToPrepare } from './atelier-links';
import { ITEM_LABELS, saleRows } from './sale-rows';

/** Every order with the atelier's pieces, by state. */
@Component({
  selector: 'app-atelier-orders-page',
  imports: [RouterLink, DatePipe, PricePipe, SpaceShell],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <app-space-shell title="Atelier" [links]="links()">
      <h1 class="display title">Your <span class="italic">orders</span></h1>
      <div class="tabs" role="tablist">
        @for (t of tabs(); track t.id) {
          <button type="button" class="tab" role="tab" [class.is-on]="tab() === t.id" [attr.aria-selected]="tab() === t.id"
                  (click)="tab.set(t.id)">{{ t.label }} · {{ t.count }}</button>
        }
      </div>
      @if (error()) {
        <p class="notice notice--error" role="alert">{{ error() }}</p>
      }
      @if (sales() === null) {
        <p class="empty">Loading…</p>
      } @else if (rows().length) {
        <div class="table-wrap">
          <table class="table">
            <thead><tr><th>Order</th><th>Date</th><th>Client</th><th>Piece</th><th>Qty</th><th>Amount</th><th>Status</th><th></th></tr></thead>
            <tbody>
              @for (r of rows(); track r.item._id) {
                <tr>
                  <td>{{ r.number }}</td>
                  <td>{{ r.sale.createdAt | date: 'd MMM y' }}</td>
                  <td>{{ r.client }}</td>
                  <td class="display">{{ r.item.name }}</td>
                  <td>{{ r.item.quantity }}</td>
                  <td>{{ r.item.priceCents * r.item.quantity | price: 'TND' }}</td>
                  <td><span class="badge" [attr.data-tone]="labels[r.item.status].tone">{{ labels[r.item.status].label }}</span></td>
                  <td><a class="link" [routerLink]="['/atelier/orders', r.sale.orderId]">Open</a></td>
                </tr>
              }
            </tbody>
          </table>
        </div>
      } @else {
        <p class="empty">Nothing here yet.</p>
      }
    </app-space-shell>
  `,
  styleUrl: '../../core/layout/space-shell/space-page.scss',
})
export class AtelierOrdersPage {
  protected readonly sales = signal<Sale[] | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly tab = signal<OrderItemStatus>('pending');
  protected readonly labels = ITEM_LABELS;
  protected readonly links = computed(() => atelierLinks(countToPrepare(this.sales() ?? [])));

  private readonly all = computed(() => saleRows(this.sales() ?? []));
  protected readonly tabs = computed(() =>
    (['pending', 'shipped', 'delivered', 'cancelled'] as OrderItemStatus[]).map((id) => ({
      id,
      label: { pending: 'To prepare', shipped: 'Shipped', delivered: 'Delivered', cancelled: 'Cancelled' }[id],
      count: this.all().filter((r) => r.item.status === id).length,
    })),
  );
  protected readonly rows = computed(() => this.all().filter((r) => r.item.status === this.tab()));

  constructor() {
    inject(AtelierApi).sales().then(
      (page) => this.sales.set(page.items),
      (e) => {
        this.sales.set([]);
        this.error.set(friendlyError(e));
      },
    );
  }
}
