import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { formatDate } from '@angular/common';
import { RouterLink } from '@angular/router';
import { friendlyError } from '../../core/auth/auth-errors';
import { MyAmyMenu } from '../../core/layout/my-amy-menu/my-amy-menu';
import { PricePipe } from '../../core/shop/price.pipe';
import { ShopApi } from '../../core/shop/shop.api';
import { orderNumber, type Order, type OrderItem } from '../../core/shop/shop.models';
import { ReviewDialog, type ReviewTarget } from '../reviews/review-dialog';
import { Diary } from '../../core/shop/diary';

const STATUS_LABELS: Record<Order['status'], string> = {
  pending_payment: 'Awaiting payment',
  paid: 'In preparation',
  payment_failed: 'Payment declined',
  cancelled: 'Cancelled',
  completed: 'Delivered',
};

/** "Your orders" (Orders mockup): each piece with its Confirmed → Shipped → Delivered progress. */
@Component({
  selector: 'app-orders-page',
  imports: [RouterLink, DatePipe, PricePipe, MyAmyMenu, ReviewDialog, Diary],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './orders-page.html',
  styleUrl: './orders-page.scss',
})
export class OrdersPage {
  private readonly api = inject(ShopApi);

  protected readonly orders = signal<Order[] | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly busy = signal<string | null>(null);
  protected readonly number = orderNumber;

  /** The piece being reviewed (the window is open while this is set). */
  protected readonly reviewing = signal<ReviewTarget | null>(null);
  /** Pieces reviewed during this visit, to say thank you instead of showing the button again. */
  protected readonly reviewed = signal<ReadonlySet<string>>(new Set());

  constructor() {
    this.api.orders().then(
      // Failed payments are not real orders: hide them.
      (page) => this.orders.set(page.items.filter((o) => o.status !== 'payment_failed' && o.status !== 'pending_payment')),
      (e) => this.error.set(friendlyError(e)),
    );
  }

  protected statusLabel(order: Order): string {
    return STATUS_LABELS[order.status];
  }

  protected pieceCount(order: Order): number {
    return order.items.reduce((n, i) => n + i.quantity, 0);
  }

  /** The 4 steps of one piece, with the date each one happened. */
  protected steps(order: Order, item: OrderItem) {
    const level = { pending: 0, shipped: 1, delivered: 2, cancelled: -1 }[item.status];
    const firstPage = item.diary?.[0]?.at;
    return [
      { label: 'Confirmed', done: level >= 0, date: order.paidAt ?? order.createdAt },
      { label: 'In the workshop', done: level >= 1 || !!firstPage, date: firstPage },
      { label: 'Shipped', done: level >= 1, date: item.shippedAt },
      { label: 'Delivered', done: level >= 2, date: item.deliveredAt },
    ];
  }

  /** You can cancel until the first piece leaves the workshop. */
  protected canCancel(order: Order): boolean {
    return order.status === 'paid' && order.items.every((i) => i.status === 'pending');
  }

  protected async cancel(order: Order): Promise<void> {
    if (!confirm(`Cancel order ${orderNumber(order)}? You will be refunded and the pieces go back to the ateliers.`)) return;
    this.busy.set(order._id);
    this.error.set(null);
    try {
      const updated = await this.api.cancelOrder(order._id);
      this.orders.update((list) => list!.map((o) => (o._id === updated._id ? updated : o)));
    } catch (e) {
      this.error.set(friendlyError(e));
    } finally {
      this.busy.set(null);
    }
  }

  protected review(item: OrderItem): void {
    const when = item.deliveredAt ? ' · ' + formatDate(item.deliveredAt, 'd MMMM y', 'en') : '';
    this.reviewing.set({ type: 'product', id: item.product, name: item.name, caption: 'Delivered' + when });
  }

  protected reviewClosed(published: boolean): void {
    const target = this.reviewing();
    if (published && target) this.reviewed.update((set) => new Set(set).add(target.id));
    this.reviewing.set(null);
  }
}
