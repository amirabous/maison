import { z } from "zod";

// A MongoDB id is 24 hexadecimal characters.
export const objectId = z.string().regex(/^[a-f\d]{24}$/i, "Invalid id");

// ?page=1&limit=20 → numbers we can use for skip/limit.
export const pageQuery = z.object({
  page: z.coerce.number().int().min(1).default(1),
  limit: z.coerce.number().int().min(1).max(100).default(20),
});

export function paged<T>(items: T[], total: number, page: number, limit: number) {
  return { items, page, limit, total, totalPages: Math.ceil(total / limit) };
}

// Money is stored in cents (1999 = 19.99) so we never get rounding errors.
export const cents = z.number().int().min(0);

// Makes user text safe to use inside a MongoDB $regex search.
export function escapeRegex(text: string): string {
  return text.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
}

/**
 * For PATCH: keep only the fields the request really sent.
 * (zod fills in `.default()` values even in `.partial()`, which would erase fields the client did not touch.)
 */
export function onlySent<T extends object>(input: T, body: unknown): Partial<T> {
  const sent = body && typeof body === "object" ? body : {};
  return Object.fromEntries(Object.entries(input).filter(([key]) => key in sent)) as Partial<T>;
}
