import { Router } from "express";
import { z } from "zod";
import { currentUser, requireRole } from "../../common/auth.js";
import { badRequest, notFound } from "../../common/errors.js";
import { cents, escapeRegex, objectId, paged, pageQuery, onlySent } from "../../common/validation.js";
import { env } from "../../config/env.js";
import { CategoryModel, ProductModel } from "./catalog.model.js";

// ---------------------------------------------------------------- categories
export const categoryRouter = Router();

const categoryInput = z.object({
  name: z.string().trim().min(2).max(80),
  slug: z
    .string()
    .trim()
    .toLowerCase()
    .regex(/^[a-z0-9-]+$/, "Use only lowercase letters, numbers and dashes"),
  parent: objectId.nullable().optional(),
  imageUrl: z.url().optional(),
});

// GET /api/v1/categories   (public)
categoryRouter.get("/", async (_req, res) => {
  res.json(await CategoryModel.find().sort({ name: 1 }));
});

// POST /api/v1/categories   (admin)
categoryRouter.post("/", requireRole("admin"), async (req, res) => {
  const input = categoryInput.parse(req.body);
  if (input.parent && !(await CategoryModel.exists({ _id: input.parent }))) {
    throw badRequest("Parent category does not exist");
  }
  res.status(201).json(await CategoryModel.create(input));
});

// PATCH /api/v1/categories/:id   (admin)
categoryRouter.patch("/:id", requireRole("admin"), async (req, res) => {
  const id = objectId.parse(req.params.id);
  const input = onlySent(categoryInput.partial().parse(req.body), req.body);
  if (input.parent === id) throw badRequest("A category cannot be its own parent");
  const category = await CategoryModel.findByIdAndUpdate(id, input, { returnDocument: "after", runValidators: true });
  if (!category) throw notFound("Category");
  res.json(category);
});

// DELETE /api/v1/categories/:id   (admin, only when nothing uses it)
categoryRouter.delete("/:id", requireRole("admin"), async (req, res) => {
  const id = objectId.parse(req.params.id);
  const [products, children] = await Promise.all([
    ProductModel.exists({ category: id }),
    CategoryModel.exists({ parent: id }),
  ]);
  if (products || children) throw badRequest("This category still has products or sub-categories");
  const deleted = await CategoryModel.findByIdAndDelete(id);
  if (!deleted) throw notFound("Category");
  res.status(204).end();
});

// ---------------------------------------------------------------- products
export const productRouter = Router();

const productInput = z.object({
  category: objectId,
  name: z.string().trim().min(2).max(150),
  description: z.string().max(5000).default(""),
  priceCents: cents,
  stock: z.number().int().min(0),
  imageUrls: z.array(z.url()).max(10).default([]),
  style: z.string().trim().max(50).optional(),
  material: z.string().trim().max(50).optional(),
  color: z.string().trim().max(50).optional(),
  dimensionsCm: z
    .object({ width: z.number().positive(), height: z.number().positive(), depth: z.number().positive() })
    .partial()
    .optional(),
});

const listQuery = pageQuery.extend({
  q: z.string().trim().max(100).optional(),
  category: objectId.optional(),
  atelier: objectId.optional(),
  style: z.string().trim().max(50).optional(),
  material: z.string().trim().max(50).optional(),
  color: z.string().trim().max(50).optional(),
  minPrice: z.coerce.number().int().min(0).optional(),
  maxPrice: z.coerce.number().int().min(0).optional(),
  inStock: z.enum(["true", "false"]).optional(),
  sort: z.enum(["newest", "price_asc", "price_desc", "rating"]).default("newest"),
});

const SORTS = {
  newest: { createdAt: -1 },
  price_asc: { priceCents: 1 },
  price_desc: { priceCents: -1 },
  rating: { ratingAvg: -1 },
} as const;

// GET /api/v1/products   (public shop, with filters)
productRouter.get("/", async (req, res) => {
  const query = listQuery.parse(req.query);
  const filter: Record<string, unknown> = { status: "active" };
  if (query.q) {
    // Search in the name, the story and the details: "bouclé", "walnut", "sofa"…
    const words = { $regex: escapeRegex(query.q), $options: "i" };
    filter.$or = ["name", "description", "material", "style", "color"].map((field) => ({ [field]: words }));
  }
  if (query.category) {
    // Include products from sub-categories too.
    const children = await CategoryModel.find({ parent: query.category }, { _id: 1 });
    filter.category = { $in: [query.category, ...children.map((c) => c._id)] };
  }
  if (query.atelier) filter.atelier = query.atelier;
  for (const field of ["style", "material", "color"] as const) {
    if (query[field]) filter[field] = { $regex: `^${escapeRegex(query[field])}$`, $options: "i" };
  }
  if (query.minPrice !== undefined || query.maxPrice !== undefined) {
    filter.priceCents = {
      ...(query.minPrice !== undefined && { $gte: query.minPrice }),
      ...(query.maxPrice !== undefined && { $lte: query.maxPrice }),
    };
  }
  if (query.inStock === "true") filter.stock = { $gt: 0 };

  const [items, total] = await Promise.all([
    ProductModel.find(filter)
      .sort(SORTS[query.sort])
      .skip((query.page - 1) * query.limit)
      .limit(query.limit)
      .populate("atelier", "name avatarUrl atelierProfile.shopName")
      .populate("category", "name slug"),
    ProductModel.countDocuments(filter),
  ]);
  res.json(paged(items, total, query.page, query.limit));
});

// GET /api/v1/products/mine   (atelier: my own products, including archived)
productRouter.get("/mine", requireRole("atelier"), async (req, res) => {
  const { page, limit } = pageQuery.parse(req.query);
  const filter = { atelier: currentUser(req)._id };
  const [items, total] = await Promise.all([
    ProductModel.find(filter).sort({ createdAt: -1 }).skip((page - 1) * limit).limit(limit),
    ProductModel.countDocuments(filter),
  ]);
  res.json(paged(items, total, page, limit));
});

// GET /api/v1/products/:id   (public)
productRouter.get("/:id", async (req, res) => {
  const id = objectId.parse(req.params.id);
  const product = await ProductModel.findOne({ _id: id, status: "active" })
    .populate("atelier", "name avatarUrl atelierProfile")
    .populate("category", "name slug");
  if (!product) throw notFound("Product");
  res.json(product);
});

// POST /api/v1/products   (approved atelier)
productRouter.post("/", requireRole("atelier"), async (req, res) => {
  const input = productInput.parse(req.body);
  if (!(await CategoryModel.exists({ _id: input.category }))) throw badRequest("Category does not exist");
  const product = await ProductModel.create({ ...input, atelier: currentUser(req)._id, currency: env.currency });
  res.status(201).json(product);
});

// PATCH /api/v1/products/:id   (the atelier that owns it)
productRouter.patch("/:id", requireRole("atelier"), async (req, res) => {
  const id = objectId.parse(req.params.id);
  const input = onlySent(
    productInput
      .partial()
      .extend({ status: z.enum(["active", "archived"]).optional() })
      .parse(req.body),
    req.body,
  );
  if (input.category && !(await CategoryModel.exists({ _id: input.category }))) {
    throw badRequest("Category does not exist");
  }
  // Ownership check: someone else's product looks like it does not exist (404).
  // A product hidden by an admin cannot be re-activated by its atelier.
  const product = await ProductModel.findOne({ _id: id, atelier: currentUser(req)._id, status: { $ne: "hidden" } });
  if (!product) throw notFound("Product");
  product.set(input);
  await product.save();
  res.json(product);
});

// DELETE /api/v1/products/:id   (archives it: old orders still point to it)
productRouter.delete("/:id", requireRole("atelier"), async (req, res) => {
  const id = objectId.parse(req.params.id);
  const result = await ProductModel.updateOne({ _id: id, atelier: currentUser(req)._id }, { status: "archived" });
  if (result.matchedCount === 0) throw notFound("Product");
  res.status(204).end();
});
