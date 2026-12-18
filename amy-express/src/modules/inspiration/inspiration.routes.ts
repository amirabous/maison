import { Router } from "express";
import { z } from "zod";
import { currentUser, requireRole } from "../../common/auth.js";
import { badRequest, notFound } from "../../common/errors.js";
import { escapeRegex, objectId, paged, pageQuery, onlySent } from "../../common/validation.js";
import { ProductModel } from "../catalog/catalog.model.js";
import { UserModel } from "../users/user.model.js";
import { DesignModel, FavoriteModel } from "./design.model.js";

// ---------------------------------------------------------------- designs (Discover gallery)
export const designRouter = Router();

const designInput = z.object({
  title: z.string().trim().min(2).max(150),
  description: z.string().max(5000).default(""),
  imageUrls: z.array(z.url()).max(20).default([]),
  room: z.string().trim().max(50).optional(),
  style: z.string().trim().max(50).optional(),
  products: z.array(objectId).max(50).default([]),
  status: z.enum(["published", "hidden"]).default("published"),
});

async function checkProducts(ids: string[] | undefined) {
  if (!ids?.length) return;
  const found = await ProductModel.countDocuments({ _id: { $in: ids }, status: "active" });
  if (found !== new Set(ids).size) throw badRequest("Some linked products do not exist");
}

// GET /api/v1/designs   (public)
designRouter.get("/", async (req, res) => {
  const query = pageQuery
    .extend({
      q: z.string().trim().max(100).optional(),
      room: z.string().trim().max(50).optional(),
      style: z.string().trim().max(50).optional(),
      author: objectId.optional(),
    })
    .parse(req.query);
  const filter: Record<string, unknown> = { status: "published" };
  if (query.q) filter.title = { $regex: escapeRegex(query.q), $options: "i" };
  if (query.room) filter.room = query.room;
  if (query.style) filter.style = query.style;
  if (query.author) filter.author = query.author;
  const [items, total] = await Promise.all([
    DesignModel.find(filter)
      .sort({ createdAt: -1 })
      .skip((query.page - 1) * query.limit)
      .limit(query.limit)
      .populate("author", "name avatarUrl role"),
    DesignModel.countDocuments(filter),
  ]);
  res.json(paged(items, total, query.page, query.limit));
});

// GET /api/v1/designs/mine   (the designer's own looks, hidden ones too, with their pieces)
designRouter.get("/mine", requireRole("designer", "admin"), async (req, res) => {
  const items = await DesignModel.find({ author: currentUser(req)._id })
    .sort({ createdAt: -1 })
    .populate({ path: "products", select: "name priceCents currency imageUrls stock status" });
  res.json(items);
});

// GET /api/v1/designs/:id   (public, with the products to "shop the look")
designRouter.get("/:id", async (req, res) => {
  const design = await DesignModel.findOne({ _id: objectId.parse(req.params.id), status: "published" })
    .populate("author", "name avatarUrl role")
    .populate({ path: "products", match: { status: "active" }, select: "name priceCents currency imageUrls stock" });
  if (!design) throw notFound("Design");
  res.json(design);
});

// POST /api/v1/designs   (approved designers and admins)
designRouter.post("/", requireRole("designer", "admin"), async (req, res) => {
  const input = designInput.parse(req.body);
  await checkProducts(input.products);
  res.status(201).json(await DesignModel.create({ ...input, author: currentUser(req)._id }));
});

// PATCH /api/v1/designs/:id   (its author)
designRouter.patch("/:id", requireRole("designer", "admin"), async (req, res) => {
  const input = onlySent(designInput.partial().parse(req.body), req.body);
  await checkProducts(input.products);
  const design = await DesignModel.findOneAndUpdate(
    { _id: objectId.parse(req.params.id), author: currentUser(req)._id },
    input,
    { returnDocument: "after", runValidators: true },
  );
  if (!design) throw notFound("Design");
  res.json(design);
});

// DELETE /api/v1/designs/:id   (its author)
designRouter.delete("/:id", requireRole("designer", "admin"), async (req, res) => {
  const deleted = await DesignModel.findOneAndDelete({ _id: objectId.parse(req.params.id), author: currentUser(req)._id });
  if (!deleted) throw notFound("Design");
  await FavoriteModel.deleteMany({ targetType: "design", targetId: deleted._id });
  res.status(204).end();
});

// ---------------------------------------------------------------- favorites
export const favoriteRouter = Router();

const targetType = z.enum(["product", "design", "designer"]);

// GET /api/v1/favorites?type=product
favoriteRouter.get("/", requireRole("client"), async (req, res) => {
  const { type } = z.object({ type: targetType.optional() }).parse(req.query);
  const favorites = await FavoriteModel.find({ user: currentUser(req)._id, ...(type && { targetType: type }) }).sort({
    createdAt: -1,
  });

  // Attach the real item to each favorite so the app can show it directly.
  const ids = (t: string) => favorites.filter((f) => f.targetType === t).map((f) => f.targetId);
  const [products, designs, designers] = await Promise.all([
    ProductModel.find({ _id: { $in: ids("product") } }, "name priceCents currency imageUrls status"),
    DesignModel.find({ _id: { $in: ids("design") } }, "title imageUrls status"),
    UserModel.find({ _id: { $in: ids("designer") } }, "name avatarUrl designerProfile.city designerProfile.ratingAvg"),
  ]);
  const byId = new Map([...products, ...designs, ...designers].map((doc) => [String(doc._id), doc]));
  res.json(
    favorites.map((f) => ({
      id: f.id,
      targetType: f.targetType,
      targetId: f.targetId,
      createdAt: f.createdAt,
      item: byId.get(String(f.targetId)) ?? null,
    })),
  );
});

async function targetExists(type: z.infer<typeof targetType>, id: string) {
  if (type === "product") return ProductModel.exists({ _id: id, status: "active" });
  if (type === "design") return DesignModel.exists({ _id: id, status: "published" });
  return UserModel.exists({ _id: id, role: "designer", status: "active" });
}

// PUT /api/v1/favorites/:type/:id   (add; doing it twice is fine)
favoriteRouter.put("/:type/:id", requireRole("client"), async (req, res) => {
  const type = targetType.parse(req.params.type);
  const id = objectId.parse(req.params.id);
  if (!(await targetExists(type, id))) throw notFound(type);
  await FavoriteModel.updateOne(
    { user: currentUser(req)._id, targetType: type, targetId: id },
    { $setOnInsert: { user: currentUser(req)._id, targetType: type, targetId: id } },
    { upsert: true },
  );
  res.status(204).end();
});

// DELETE /api/v1/favorites/:type/:id
favoriteRouter.delete("/:type/:id", requireRole("client"), async (req, res) => {
  const type = targetType.parse(req.params.type);
  const id = objectId.parse(req.params.id);
  await FavoriteModel.deleteOne({ user: currentUser(req)._id, targetType: type, targetId: id });
  res.status(204).end();
});
