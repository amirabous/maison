import { z } from "zod";
import { badRequest } from "../../common/errors.js";

/**
 * Delivery prices and options — the ONE place they are decided.
 * The website asks for a quote (POST /orders/quote) and shows exactly what the server will charge.
 * All amounts are in cents (TND × 100).
 */

// Where the parcel goes. Each zone has its own prices.
const ZONES = {
  tunisia: { label: "Tunisia", countries: ["Tunisia"] },
  maghreb: { label: "Maghreb", countries: ["Algeria", "Morocco", "Libya"] },
  europe: { label: "Europe", countries: ["France", "Italy"] },
} as const;
type Zone = keyof typeof ZONES;

export const COUNTRIES = Object.values(ZONES).flatMap((z) => z.countries);

export const DELIVERY_METHODS = ["standard", "express", "white_glove", "pickup"] as const;
export type DeliveryMethod = (typeof DELIVERY_METHODS)[number];

/** Free standard delivery in Tunisia from this amount of pieces. */
export const FREE_STANDARD_FROM = 3000_00;

interface MethodRule {
  label: string;
  description: string;
  days: string;
  /** Price per atelier (each atelier ships its own pieces), by zone. Missing zone = not offered there. */
  perAtelier?: Partial<Record<Zone, number>>;
  /** Price for the whole order, by zone. */
  perOrder?: Partial<Record<Zone, number>>;
}

const METHODS: Record<DeliveryMethod, MethodRule> = {
  standard: {
    label: "Standard delivery",
    description: "To your door, by the atelier's carrier. Free in Tunisia from 3 000 TND.",
    days: "5–10 working days",
    perAtelier: { tunisia: 35_00, maghreb: 120_00, europe: 220_00 },
  },
  express: {
    label: "Express",
    description: "Prepared first and sent by courier.",
    days: "2–4 working days",
    perAtelier: { tunisia: 90_00, maghreb: 260_00, europe: 390_00 },
  },
  white_glove: {
    label: "White-glove",
    description: "Two handlers carry each piece to the room of your choice, unpack, assemble and take every box away.",
    days: "On an appointment, 7–14 days",
    perOrder: { tunisia: 280_00 },
  },
  pickup: {
    label: "Collect at the atelier",
    description: "Pick your pieces up yourself; the atelier calls you when they are ready.",
    days: "When ready",
    perOrder: { tunisia: 0 },
  },
};

export const EXTRAS = ["gift_wrap", "assembly", "removal", "insurance", "floor_protection"] as const;
export type Extra = (typeof EXTRAS)[number];

interface ExtraRule {
  label: string;
  description: string;
  /** Fixed price, or a share of the pieces' total. */
  priceCents?: number;
  percent?: number;
  /** Already part of these methods (shown as "included"). */
  includedWith?: DeliveryMethod[];
  /** Not possible with these methods. */
  notWith?: DeliveryMethod[];
}

const EXTRA_RULES: Record<Extra, ExtraRule> = {
  gift_wrap: { label: "Gift wrapping & handwritten card", description: "Linen wrap, wax seal and your message on a card.", priceCents: 45_00 },
  assembly: { label: "Assembly in your home", description: "A craftsperson assembles and levels every piece.", priceCents: 120_00, includedWith: ["white_glove"], notWith: ["pickup"] },
  removal: { label: "Take away old furniture", description: "We collect up to two pieces you no longer want and donate them.", priceCents: 150_00, notWith: ["pickup"] },
  insurance: { label: "Full transit insurance", description: "Every piece insured for its full value until it is in your home.", percent: 1.5 },
  floor_protection: { label: "Floor & wall protection", description: "Protective sheets and corner guards during delivery.", priceCents: 30_00, includedWith: ["white_glove"], notWith: ["pickup"] },
};

export const SLOTS = ["any", "morning", "afternoon", "evening"] as const;
const SLOT_LABELS: Record<(typeof SLOTS)[number], string> = {
  any: "Any time",
  morning: "Morning · 8–12",
  afternoon: "Afternoon · 12–17",
  evening: "Evening · 17–20",
};

// Promotion codes (demo): percent off the pieces, or a fixed amount off from a minimum.
const PROMOS: Record<string, { label: string; percent?: number; amountCents?: number; minCents?: number }> = {
  AMY10: { label: "10% off the pieces", percent: 10 },
  MAISON250: { label: "250 TND off from 2 500 TND", amountCents: 250_00, minCents: 2500_00 },
  WELCOME: { label: "Delivery offered", percent: 0 }, // handled below: free delivery
};

export const deliveryInput = z.object({
  country: z.string().trim().min(2).max(60),
  method: z.enum(DELIVERY_METHODS).default("standard"),
  extras: z.array(z.enum(EXTRAS)).max(EXTRAS.length).default([]),
  slot: z.enum(SLOTS).default("any"),
  giftMessage: z.string().trim().max(300).optional(),
  promoCode: z.string().trim().toUpperCase().max(30).optional(),
});
export type DeliveryInput = z.infer<typeof deliveryInput>;

function zoneOf(country: string): Zone {
  const found = (Object.keys(ZONES) as Zone[]).find((z) => (ZONES[z].countries as readonly string[]).includes(country));
  if (!found) throw badRequest(`We do not deliver to ${country} yet`);
  return found;
}

function methodPrice(method: DeliveryMethod, zone: Zone, ateliers: number): number | null {
  const rule = METHODS[method];
  if (rule.perOrder) return rule.perOrder[zone] ?? null;
  const each = rule.perAtelier?.[zone];
  return each === undefined ? null : each * ateliers;
}

/** Everything the website needs to draw the delivery choices, priced for this cart and country. */
export function deliveryOptions(country: string, subtotalCents: number, ateliers: number) {
  const zone = zoneOf(country);
  return {
    zone: ZONES[zone].label,
    freeStandardFromCents: FREE_STANDARD_FROM,
    methods: DELIVERY_METHODS.map((key) => {
      let price = methodPrice(key, zone, ateliers);
      if (key === "standard" && zone === "tunisia" && subtotalCents >= FREE_STANDARD_FROM) price = 0;
      return { key, ...METHODS[key], perAtelier: undefined, perOrder: undefined, available: price !== null, priceCents: price ?? 0 };
    }),
    extras: EXTRAS.map((key) => {
      const r = EXTRA_RULES[key];
      return {
        key,
        label: r.label,
        description: r.description,
        priceCents: r.percent ? Math.round((subtotalCents * r.percent) / 100) : (r.priceCents ?? 0),
        percent: r.percent,
        includedWith: r.includedWith ?? [],
        notWith: r.notWith ?? [],
      };
    }),
    slots: SLOTS.map((key) => ({ key, label: SLOT_LABELS[key] })),
  };
}

/**
 * The full price of an order: pieces − promotion + delivery + extras.
 * Throws a clear 400 if the choice is not possible (e.g. white-glove to France).
 */
export function quote(input: DeliveryInput, subtotalCents: number, ateliers: number) {
  const zone = zoneOf(input.country);
  let deliveryCents = methodPrice(input.method, zone, ateliers);
  if (deliveryCents === null) throw badRequest(`${METHODS[input.method].label} is not offered to ${input.country}`);
  if (input.method === "standard" && zone === "tunisia" && subtotalCents >= FREE_STANDARD_FROM) deliveryCents = 0;

  const extras = [...new Set(input.extras)]
    .filter((key) => !EXTRA_RULES[key].notWith?.includes(input.method))
    .map((key) => {
      const r = EXTRA_RULES[key];
      const included = r.includedWith?.includes(input.method) ?? false;
      const priceCents = included ? 0 : r.percent ? Math.round((subtotalCents * r.percent) / 100) : (r.priceCents ?? 0);
      return { key, label: r.label, priceCents, included };
    });
  if (!extras.some((e) => e.key === "gift_wrap")) input.giftMessage = undefined;

  let discountCents = 0;
  let promo: { code: string; label: string } | undefined;
  if (input.promoCode) {
    const p = PROMOS[input.promoCode];
    if (!p) throw badRequest(`The code “${input.promoCode}” does not exist`);
    if (p.minCents && subtotalCents < p.minCents) throw badRequest(`The code ${input.promoCode} starts from ${p.minCents / 100} TND of pieces`);
    if (input.promoCode === "WELCOME") discountCents = deliveryCents;
    else discountCents = p.amountCents ?? Math.round((subtotalCents * (p.percent ?? 0)) / 100);
    promo = { code: input.promoCode, label: p.label };
  }

  const extrasCents = extras.reduce((sum, e) => sum + e.priceCents, 0);
  return {
    method: input.method,
    methodLabel: METHODS[input.method].label,
    days: METHODS[input.method].days,
    zone: ZONES[zone].label,
    slot: input.slot,
    slotLabel: SLOT_LABELS[input.slot],
    giftMessage: input.giftMessage,
    extras,
    promo,
    subtotalCents,
    deliveryCents,
    extrasCents,
    discountCents,
    totalCents: Math.max(0, subtotalCents + deliveryCents + extrasCents - discountCents),
  };
}

/** The public price list (product pages): every method with its price in each zone. */
export function deliveryRates() {
  return {
    freeStandardFromCents: FREE_STANDARD_FROM,
    zones: (Object.keys(ZONES) as Zone[]).map((z) => ({ key: z, label: ZONES[z].label, countries: ZONES[z].countries })),
    methods: DELIVERY_METHODS.map((key) => {
      const r = METHODS[key];
      return { key, label: r.label, description: r.description, days: r.days, perAtelier: r.perAtelier ?? null, perOrder: r.perOrder ?? null };
    }),
    // The extras, for the public Delivery page.
    extras: EXTRAS.map((key) => {
      const r = EXTRA_RULES[key];
      return { key, label: r.label, description: r.description, priceCents: r.priceCents ?? null, percent: r.percent ?? null, includedWith: r.includedWith ?? [] };
    }),
  };
}
