/** Shapes of what the API sends back for the shop (see amy-express catalog, cart and orders). */

export interface Category {
  _id: string;
  name: string;
  slug: string;
  parent: string | null;
}

export interface AtelierRef {
  _id: string;
  name: string;
  avatarUrl?: string;
  atelierProfile?: { shopName?: string; city?: string; description?: string; shipsTo?: string; returnsPolicy?: string; leadTime?: string };
}

/** GET /ateliers/:id — what anyone can see about an atelier. */
export interface PublicAtelier {
  id: string;
  name: string;
  avatarUrl?: string;
  atelierProfile?: NonNullable<AtelierRef['atelierProfile']> & {
    foundedYear?: number;
    craftspeople?: number;
    ratingAvg?: number;
    ratingCount?: number;
  };
}

export interface Product {
  _id: string;
  name: string;
  description: string;
  priceCents: number;
  currency: string;
  stock: number;
  imageUrls: string[];
  style?: string;
  material?: string;
  color?: string;
  dimensionsCm?: { width?: number; height?: number; depth?: number };
  ratingAvg: number;
  ratingCount: number;
  atelier: AtelierRef;
  category: Pick<Category, '_id' | 'name' | 'slug'>;
  createdAt: string;
}

export interface Paged<T> {
  items: T[];
  page: number;
  limit: number;
  total: number;
  totalPages: number;
}

export interface Review {
  _id: string;
  rating: number;
  title?: string;
  comment: string;
  author: { name: string } | null;
  createdAt: string;
}

export interface CartLine {
  productId: string;
  quantity: number;
  product: Product | null;
  lineTotalCents: number;
  available: boolean;
  problem: 'unavailable' | 'not_enough_stock' | null;
}

export interface CartView {
  items: CartLine[];
  totalCents: number;
  currency: string;
  canCheckout: boolean;
}

export interface ShippingAddress {
  fullName: string;
  phone: string;
  line1: string;
  line2?: string;
  city: string;
  postalCode?: string;
  country: string;
}

export type OrderStatus = 'pending_payment' | 'paid' | 'payment_failed' | 'cancelled' | 'completed';
export type OrderItemStatus = 'pending' | 'shipped' | 'delivered' | 'cancelled';

export interface OrderItem {
  _id: string;
  product: string;
  atelier: string;
  name: string;
  imageUrl?: string;
  priceCents: number;
  quantity: number;
  status: OrderItemStatus;
  shippedAt?: string;
  deliveredAt?: string;
  carrier?: string;
  trackingNumber?: string;
  /** The workshop diary: photos and words from the atelier while the piece is made. */
  diary?: DiaryEntry[];
}

export type DiaryStep = 'started' | 'making' | 'finishing' | 'ready' | 'note';
export interface DiaryEntry {
  _id: string;
  step: DiaryStep;
  note: string;
  imageUrl?: string;
  at: string;
}

export type DeliveryMethod = 'standard' | 'express' | 'white_glove' | 'pickup';
export type DeliveryExtra = 'gift_wrap' | 'assembly' | 'removal' | 'insurance' | 'floor_protection';
export type DeliverySlot = 'any' | 'morning' | 'afternoon' | 'evening';

/** GET /orders/delivery-options — the choices, priced for the bag. */
export interface DeliveryOptions {
  countries: string[];
  zone: string;
  freeStandardFromCents: number;
  methods: { key: DeliveryMethod; label: string; description: string; days: string; available: boolean; priceCents: number }[];
  extras: { key: DeliveryExtra; label: string; description: string; priceCents: number; percent?: number; includedWith: DeliveryMethod[]; notWith: DeliveryMethod[] }[];
  slots: { key: DeliverySlot; label: string }[];
}

export interface DeliveryChoice {
  method: DeliveryMethod;
  extras: DeliveryExtra[];
  slot: DeliverySlot;
  giftMessage?: string;
  promoCode?: string;
}

/** GET /orders/delivery-rates — the public price list. */
export interface DeliveryRates {
  freeStandardFromCents: number;
  zones: { key: string; label: string; countries: string[] }[];
  methods: {
    key: DeliveryMethod; label: string; description: string; days: string;
    perAtelier: Record<string, number> | null; perOrder: Record<string, number> | null;
  }[];
  extras?: { key: DeliveryExtra; label: string; description: string; priceCents: number | null; percent: number | null; includedWith: DeliveryMethod[] }[];
}

/** What the order will cost — POST /orders/quote, and saved on the order. */
export interface OrderDelivery {
  method: DeliveryMethod;
  methodLabel: string;
  days: string;
  zone: string;
  slot: DeliverySlot;
  slotLabel: string;
  giftMessage?: string;
  extras: { key: DeliveryExtra; label: string; priceCents: number; included: boolean }[];
  promo?: { code: string; label: string };
}

export interface Quote extends OrderDelivery {
  subtotalCents: number;
  deliveryCents: number;
  extrasCents: number;
  discountCents: number;
  totalCents: number;
}

export interface Order {
  _id: string;
  items: OrderItem[];
  subtotalCents?: number;
  deliveryCents?: number;
  extrasCents?: number;
  discountCents?: number;
  delivery?: OrderDelivery;
  totalCents: number;
  currency: string;
  status: OrderStatus;
  shippingAddress: ShippingAddress;
  paidAt?: string;
  createdAt: string;
}

/** The short order number shown to people: AMY-4F2A9C */
export function orderNumber(order: Pick<Order, '_id'>): string {
  return `AMY-${order._id.slice(-6).toUpperCase()}`;
}

// ── Designers, favorites, appointments ─────────────────────────────────────

export interface Designer {
  id: string;
  name: string;
  avatarUrl?: string;
  designerProfile: {
    studioName?: string;
    tagline?: string;
    bio?: string;
    city?: string;
    specialties: string[];
    hourlyRateCents?: number;
    yearsOfPractice?: number;
    languages?: string[];
    formats?: 'both' | 'video' | 'in_person';
    portfolio: { _id: string; title: string; description?: string; imageUrls: string[]; createdAt?: string }[];
    ratingAvg: number;
    ratingCount: number;
  };
}

export interface Favorite {
  id: string;
  targetType: 'product' | 'design' | 'designer';
  targetId: string;
  createdAt: string;
  /** The saved thing itself (null if it was removed since). */
  item:
    | null
    | {
        _id: string;
        name?: string;
        title?: string;
        priceCents?: number;
        currency?: string;
        imageUrls?: string[];
        status?: string;
        avatarUrl?: string;
        designerProfile?: { city?: string; ratingAvg?: number };
      };
}

export type AppointmentStatus = 'requested' | 'accepted' | 'declined' | 'cancelled' | 'completed';

export interface Appointment {
  _id: string;
  client: { _id: string; name: string; avatarUrl?: string };
  designer: { _id: string; name: string; avatarUrl?: string; designerProfile?: { city?: string } };
  project?: { _id: string; name: string; room?: string } | null;
  startsAt: string;
  durationMinutes: number;
  mode: 'in_person' | 'video';
  message: string;
  status: AppointmentStatus;
  designerNote?: string;
}

export interface ProjectSummary {
  _id: string;
  name: string;
  room?: string;
}

// ── Discover (inspiration rooms, called "designs" by the API) ─────────────────
export interface Look {
  _id: string;
  title: string;
  description: string;
  imageUrls: string[];
  room?: string;
  style?: string;
  /** Ids in the list; full pieces on the detail page. */
  products: (Product | string)[];
  author: { _id: string; name: string; avatarUrl?: string; role: string } | null;
  status?: 'published' | 'hidden';
  createdAt: string;
}

// ── Studio (a client's projects) ──────────────────────────────────────────────
export type BoardItemType = 'furniture' | 'image' | 'color' | 'material' | 'note';

export interface BoardItem {
  _id?: string;
  type: BoardItemType;
  /** Full piece when read from the API, the id when saving. */
  product?: Pick<Product, '_id' | 'name' | 'priceCents' | 'currency' | 'imageUrls' | 'stock'> | string | null;
  design?: { _id: string; title: string; imageUrls: string[] } | string | null;
  imageUrl?: string;
  colorHex?: string;
  label?: string;
  text?: string;
  x: number;
  y: number;
  width: number;
  height: number;
  z: number;
  /** Turned clockwise, in degrees (0 = straight). */
  rotation?: number;
  /** Mirrored left-right. */
  flipped?: boolean;
}

export type ExpenseCategory = 'furniture' | 'paint' | 'labor' | 'decor' | 'other';

export interface Expense {
  _id: string;
  label: string;
  category: ExpenseCategory;
  amountCents: number;
  paid: boolean;
  date: string;
}

export type ProjectStatus = 'planning' | 'in_progress' | 'done';

export interface Project {
  _id: string;
  owner: string;
  name: string;
  room?: string;
  style?: string;
  description: string;
  budgetCents: number;
  currency: string;
  status: ProjectStatus;
  moodboard?: BoardItem[];
  expenses?: Expense[];
  createdAt: string;
  updatedAt: string;
}

export interface Budget {
  currency: string;
  budgetCents: number;
  spentCents: number;
  paidCents: number;
  remainingCents: number;
  overBudget: boolean;
  byCategory: Record<string, number>;
  moodboardFurnitureCents: number;
}

// ── Atelier space ─────────────────────────────────────────────────────────────
/** A piece as its atelier sees it (GET /products/mine): category is only an id, status can be archived. */
export interface MyPiece extends Omit<Product, 'atelier' | 'category'> {
  atelier: string;
  category: string;
  status: 'active' | 'archived' | 'hidden';
  updatedAt: string;
}

/** One order seen by an atelier: only its own items (GET /orders/sales). */
export interface Sale {
  orderId: string;
  orderStatus: OrderStatus;
  customer: { _id: string; name: string } | null;
  shippingAddress: ShippingAddress;
  delivery?: OrderDelivery;
  createdAt: string;
  items: OrderItem[];
}
