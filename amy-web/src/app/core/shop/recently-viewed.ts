import type { Product } from './shop.models';

/**
 * The last pieces this browser looked at, kept in localStorage (only on this device).
 * A small copy of each piece is enough to draw a card.
 */
const KEY = 'amy.recently-viewed';
const MAX = 8;

export function recentlyViewed(): Product[] {
  try {
    const list = JSON.parse(localStorage.getItem(KEY) ?? '[]');
    return Array.isArray(list) ? list : [];
  } catch {
    return [];
  }
}

export function rememberViewed(p: Product): void {
  const small: Product = {
    _id: p._id, name: p.name, description: '', priceCents: p.priceCents, currency: p.currency, stock: p.stock,
    imageUrls: p.imageUrls.slice(0, 2), color: p.color, ratingAvg: 0, ratingCount: 0, createdAt: p.createdAt,
    atelier: { _id: p.atelier._id, name: p.atelier.name, atelierProfile: { shopName: p.atelier.atelierProfile?.shopName } },
    category: p.category,
  };
  try {
    const list = [small, ...recentlyViewed().filter((x) => x._id !== p._id)].slice(0, MAX);
    localStorage.setItem(KEY, JSON.stringify(list));
  } catch {
    // private window or storage full: simply not remembered
  }
}
