import type { NextFunction, Request, Response } from "express";

// A short memory cache for the public lists (pieces, designers, ateliers, categories).
// The cloud database can take several seconds to answer; visitors get the last answer
// instantly instead. Any change (POST, PATCH, PUT, DELETE) empties the cache, so
// what people see stays up to date.

const MAX_AGE_MS = 120_000;
const PUBLIC_LISTS = ["/api/v1/products", "/api/v1/designers", "/api/v1/ateliers", "/api/v1/categories"];
const saved = new Map<string, { at: number; status: number; body: unknown }>();

export function publicCache(req: Request, res: Response, next: NextFunction) {
  if (process.env.NODE_ENV === "test") return next();

  if (req.method !== "GET") {
    res.on("finish", () => {
      if (res.statusCode < 400) saved.clear();
    });
    return next();
  }

  // These answers are the same for everyone, except an atelier's own list ("/mine").
  const isPublic = PUBLIC_LISTS.some((p) => req.path === p || req.path.startsWith(`${p}/`));
  if (!isPublic || req.path.endsWith("/mine")) return next();

  const key = req.originalUrl;
  const hit = saved.get(key);
  if (hit && !req.headers["x-refresh-cache"] && Date.now() - hit.at < MAX_AGE_MS) {
    res.status(hit.status).json(hit.body);
    return;
  }

  const json = res.json.bind(res);
  res.json = (body: unknown) => {
    if (res.statusCode === 200) saved.set(key, { at: Date.now(), status: 200, body });
    return json(body);
  };
  next();
}

/** Refreshes the home page's lists now and every 45 seconds, so visitors never wait for them. */
export function keepHomeListsWarm(port: number) {
  const urls = [
    "/api/v1/products?sort=newest&limit=24",
    "/api/v1/designers?limit=12",
    "/api/v1/ateliers?limit=50&sort=name",
  ];
  const warm = () => {
    for (const url of urls) {
      fetch(`http://localhost:${port}${url}`, { headers: { "x-refresh-cache": "1" } }).catch(() => null);
    }
  };
  warm();
  setInterval(warm, 45_000).unref();
}
