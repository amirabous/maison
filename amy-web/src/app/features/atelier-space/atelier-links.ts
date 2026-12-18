import type { SpaceLink } from '../../core/layout/space-shell/space-shell';

/** The menu of the atelier space. */
export function atelierLinks(toPrepare = 0): SpaceLink[] {
  return [
    { path: '/atelier', label: 'Overview', exact: true },
    { path: '/atelier/pieces', label: 'Pieces' },
    { path: '/atelier/orders', label: 'Orders', count: toPrepare },
    { path: '/atelier/profile', label: 'Atelier profile' },
  ];
}

/** How many of my items still wait to be shipped. */
export function countToPrepare(sales: { orderStatus: string; items: { status: string }[] }[]): number {
  return sales.filter((s) => s.orderStatus === 'paid').reduce((n, s) => n + s.items.filter((i) => i.status === 'pending').length, 0);
}
