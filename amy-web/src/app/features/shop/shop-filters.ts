// The choices in the filter panel of the Shop mockup.
// The values must match what the demo data / ateliers store (style, material, color).

export const STYLES = ['Modern', 'Scandinavian', 'Art Deco', 'Classic', 'Mediterranean'];
export const MATERIALS = ['Solid wood', 'Bouclé & wool', 'Leather', 'Stone', 'Brass'];
export const TONES = [
  { name: 'Bone', hex: '#efe9df' },
  { name: 'Sand', hex: '#cfc4b2' },
  { name: 'Walnut', hex: '#4a3528' },
  { name: 'Moss', hex: '#3d4033' },
  { name: 'Clay', hex: '#9c6a4f' },
  { name: 'Ink', hex: '#14120f' },
];
/** Prices in cents. */
export const PRICES = [
  { key: 'under-1000', label: 'Under 1 000 TND', max: 100_000 },
  { key: '1000-3000', label: '1 000 — 3 000 TND', min: 100_000, max: 300_000 },
  { key: '3000-5000', label: '3 000 — 5 000 TND', min: 300_000, max: 500_000 },
  { key: 'over-5000', label: 'Over 5 000 TND', min: 500_000 },
] as { key: string; label: string; min?: number; max?: number }[];

export const SORTS = [
  { value: 'newest', label: 'Newest' },
  { value: 'price_asc', label: 'Price, ascending' },
  { value: 'price_desc', label: 'Price, descending' },
  { value: 'rating', label: 'Best rated' },
] as const;

/** Short text under the title, per category. */
export const INTROS: Record<string, string> = {
  '': 'Furniture and objects from independent ateliers — each piece with the name of the hands behind it.',
  seating: 'Lounge chairs, sofas and daybeds from independent ateliers — each made to order, each with the name of the hands behind it.',
  tables: 'Dining, coffee and side tables in solid wood, stone and brass.',
  storage: 'Sideboards and cabinets built to last for generations.',
  lighting: 'Pendants and lamps in blown glass, brass and ceramic, for warm evenings.',
  decor: 'Bowls, vases and small objects to finish a room.',
};
