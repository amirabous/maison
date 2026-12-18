import { orderNumber, type OrderItem, type Sale } from '../../core/shop/shop.models';

export interface SaleRow {
  sale: Sale;
  item: OrderItem;
  number: string;
  client: string;
}

/** One row per item (an order may hold several of my pieces). */
export function saleRows(sales: Sale[]): SaleRow[] {
  return sales.flatMap((sale) =>
    sale.items.map((item) => ({ sale, item, number: orderNumber({ _id: sale.orderId }), client: shortName(sale.customer?.name) })),
  );
}

/** "Camille Rousseau" → "Camille R." (ateliers do not need the full name). */
export function shortName(name = 'A client'): string {
  const [first, last] = name.split(' ');
  return last ? `${first} ${last[0]}.` : first;
}

export const ITEM_LABELS: Record<OrderItem['status'], { label: string; tone: string }> = {
  pending: { label: 'Confirmed — to prepare', tone: 'gold' },
  shipped: { label: 'Shipped', tone: 'wait' },
  delivered: { label: 'Delivered', tone: 'ok' },
  cancelled: { label: 'Cancelled', tone: 'off' },
};
