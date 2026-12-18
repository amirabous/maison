import { Router } from "express";
import { z } from "zod";
import { currentUser, requireRole } from "../../common/auth.js";
import { badRequest, notFound } from "../../common/errors.js";
import { escapeRegex, objectId, paged, pageQuery } from "../../common/validation.js";
import { CategoryModel, ProductModel } from "../catalog/catalog.model.js";
import { AppointmentModel } from "../appointments/appointment.model.js";
import { DesignModel } from "../inspiration/design.model.js";
import { sendAdminMessage } from "../notifications/notify.js";
import { aiEnabled, draftDecisionMessage } from "../../common/ai.js";
import { OrderModel } from "../orders/order.model.js";
import { refreshRating, ReviewModel } from "../reviews/review.js";
import { ROLES, toUserResponse, USER_STATUSES, UserModel, type UserDoc } from "../users/user.model.js";

// Everything under /api/v1/admin is for admins only.
export const adminRouter = Router();
adminRouter.use(requireRole("admin"));

// ---------------------------------------------------------------- users & approvals

// GET /api/v1/admin/users?role=designer&status=pending&q=amy
adminRouter.get("/users", async (req, res) => {
  const query = pageQuery
    .extend({
      role: z.enum(ROLES).optional(),
      status: z.enum(USER_STATUSES).optional(),
      q: z.string().trim().max(100).optional(),
    })
    .parse(req.query);
  const filter: Record<string, unknown> = {};
  if (query.role) filter.role = query.role;
  // Deleted accounts only show up when asked for ("closed").
  filter.status = query.status ?? { $ne: "closed" };
  if (query.q) {
    const text = { $regex: escapeRegex(query.q), $options: "i" };
    filter.$or = [{ name: text }, { email: text }];
  }
  const [users, total] = await Promise.all([
    UserModel.find(filter).sort({ createdAt: -1 }).skip((query.page - 1) * query.limit).limit(query.limit),
    UserModel.countDocuments(filter),
  ]);
  res.json(paged(users.map(toUserResponse), total, query.page, query.limit));
});

// GET /api/v1/admin/approvals   — designers and ateliers waiting for a decision (oldest first)
adminRouter.get("/approvals", async (_req, res) => {
  const users = await UserModel.find({ status: "pending" }).sort({ createdAt: 1 });
  res.json(users.map(toUserResponse));
});

// What is missing from an application (also shown as "checks" on the admin page).
function missingFromApplication(user: UserDoc): string[] {
  const p = user.role === "atelier" ? user.atelierProfile : user.designerProfile;
  const name = user.role === "atelier" ? user.atelierProfile?.shopName : user.designerProfile?.studioName;
  const about = (user.role === "atelier" ? user.atelierProfile?.description : user.designerProfile?.bio) ?? "";
  const kinds = new Set((user.verification?.documents ?? []).map((d) => d.kind));
  const missing: string[] = [];
  if (!name) missing.push(user.role === "atelier" ? "the name of the workshop" : "the name of the studio");
  if (!p?.city) missing.push("their city");
  if (about.length < 40) missing.push("a short description of their work");
  if (!user.phone) missing.push("a phone number");
  if (!kinds.has("id")) missing.push("an identity document");
  if (user.role === "atelier" && !kinds.has("business")) missing.push("the business registration (registre de commerce)");
  if (!kinds.has("work")) missing.push("photos of finished work");
  return missing;
}

// POST /api/v1/admin/users/:id/draft-message   { kind: approve | reject | request_info, notes? }
// Gemini writes a draft of the message for the applicant. The admin edits it, then sends it with the action below.
adminRouter.post("/users/:id/draft-message", async (req, res) => {
  const { kind, notes } = z
    .object({ kind: z.enum(["approve", "reject", "request_info"]), notes: z.string().trim().max(1000).default("") })
    .parse(req.body ?? {});
  const user = await UserModel.findById(objectId.parse(req.params.id));
  if (!user) throw notFound("User");
  const city = user.role === "atelier" ? user.atelierProfile?.city : user.designerProfile?.city;
  const draft = await draftDecisionMessage(
    kind,
    { name: user.name, role: user.role === "atelier" ? "furniture atelier" : "interior designer", city: city ?? undefined, missing: kind === "approve" ? [] : missingFromApplication(user) },
    notes,
  );
  res.json({ ...draft, aiAvailable: aiEnabled() });
});

// POST /api/v1/admin/users/:id/approve | reject | request_info | suspend | reactivate   { reason? }
// "reason" is the message the person receives (in their bell and by email).
const USER_ACTIONS = {
  approve: { from: ["pending", "rejected"], to: "active", title: "Welcome to Amy", message: "Your account was approved. Welcome to Amy." },
  reject: { from: ["pending"], to: "rejected", title: "About your application", message: "Your application was not approved for now." },
  request_info: { from: ["pending"], to: "pending", title: "We need a little more", message: "Please add a few more details to your application." },
  suspend: { from: ["active", "pending", "rejected"], to: "suspended", title: "Your account was suspended", message: "Your Amy account was suspended. Reply to this email if you think this is a mistake." },
  reactivate: { from: ["suspended"], to: "active", title: "Your account is active again", message: "Your Amy account is active again." },
} as const;

adminRouter.post("/users/:id/:action", async (req, res) => {
  const action = z.enum(["approve", "reject", "request_info", "suspend", "reactivate"]).parse(req.params.action);
  const { reason } = z.object({ reason: z.string().trim().max(1000).optional() }).parse(req.body ?? {});
  const rule = USER_ACTIONS[action];
  const user = await UserModel.findById(objectId.parse(req.params.id));
  if (!user) throw notFound("User");
  if (String(user._id) === String(currentUser(req)._id)) throw badRequest("You cannot change your own account");
  if (!(rule.from as readonly string[]).includes(user.status)) {
    throw badRequest(`Cannot ${action.replace("_", " ")} an account that is "${user.status}"`);
  }
  if (action === "request_info" && !reason) throw badRequest("Write what you need from them");

  user.status = rule.to;
  user.rejectionReason = action === "reject" ? reason : undefined;
  if (action === "request_info") {
    user.verification!.infoRequest = reason;
    user.verification!.infoRequestedAt = new Date();
  }
  await user.save();

  const home = { designer: "/designer", atelier: "/atelier", admin: "/admin", client: "/account" }[user.role] ?? "/account";
  const link = user.status === "pending" || user.status === "rejected" ? "/pending" : user.status === "active" ? home : "/";
  void sendAdminMessage(user._id, rule.title, reason || rule.message, link);
  res.json(toUserResponse(user));
});

// ---------------------------------------------------------------- moderation

// POST /api/v1/admin/products/:id/hide | show
adminRouter.post("/products/:id/:action", async (req, res) => {
  const action = z.enum(["hide", "show"]).parse(req.params.action);
  const product = await ProductModel.findByIdAndUpdate(
    objectId.parse(req.params.id),
    { status: action === "hide" ? "hidden" : "active" },
    { returnDocument: "after" },
  );
  if (!product) throw notFound("Product");
  res.json(product);
});

// POST /api/v1/admin/designs/:id/hide | show
adminRouter.post("/designs/:id/:action", async (req, res) => {
  const action = z.enum(["hide", "show"]).parse(req.params.action);
  const design = await DesignModel.findByIdAndUpdate(
    objectId.parse(req.params.id),
    { status: action === "hide" ? "hidden" : "published" },
    { returnDocument: "after" },
  );
  if (!design) throw notFound("Design");
  res.json(design);
});

// POST /api/v1/admin/reviews/:id/hide | show
adminRouter.post("/reviews/:id/:action", async (req, res) => {
  const action = z.enum(["hide", "show"]).parse(req.params.action);
  const review = await ReviewModel.findByIdAndUpdate(
    objectId.parse(req.params.id),
    { status: action === "hide" ? "hidden" : "visible" },
    { returnDocument: "after" },
  );
  if (!review) throw notFound("Review");
  await refreshRating(review.targetType as "product" | "designer", review.targetId);
  res.json(review);
});

// GET /api/v1/admin/orders?status=paid
adminRouter.get("/orders", async (req, res) => {
  const query = pageQuery
    .extend({ status: z.enum(["pending_payment", "paid", "payment_failed", "cancelled", "completed"]).optional() })
    .parse(req.query);
  const filter = query.status ? { status: query.status } : {};
  const [items, total] = await Promise.all([
    OrderModel.find(filter)
      .sort({ createdAt: -1 })
      .skip((query.page - 1) * query.limit)
      .limit(query.limit)
      .populate("user", "name email")
      .populate("items.atelier", "name atelierProfile.shopName"),
    OrderModel.countDocuments(filter),
  ]);
  res.json(paged(items, total, query.page, query.limit));
});

// GET /api/v1/admin/reviews?status=visible|hidden   — newest first, with who wrote it and about what
adminRouter.get("/reviews", async (req, res) => {
  const query = pageQuery.extend({ status: z.enum(["visible", "hidden"]).optional() }).parse(req.query);
  const filter = query.status ? { status: query.status } : {};
  const [reviews, total] = await Promise.all([
    ReviewModel.find(filter)
      .sort({ createdAt: -1 })
      .skip((query.page - 1) * query.limit)
      .limit(query.limit)
      .populate("author", "name email"),
    ReviewModel.countDocuments(filter),
  ]);
  // The name of what was reviewed: a piece or a designer.
  const ids = (type: string) => reviews.filter((r) => r.targetType === type).map((r) => r.targetId);
  const [products, designers] = await Promise.all([
    ProductModel.find({ _id: { $in: ids("product") } }, "name"),
    UserModel.find({ _id: { $in: ids("designer") } }, "name"),
  ]);
  const names = new Map([...products, ...designers].map((d) => [String(d._id), d.name as string]));
  const items = reviews.map((r) => ({ ...r.toObject(), targetName: names.get(String(r.targetId)) ?? "(removed)" }));
  res.json(paged(items, total, query.page, query.limit));
});

// GET /api/v1/admin/designs?status=published|hidden   — the Discover looks, hidden ones included
adminRouter.get("/designs", async (req, res) => {
  const query = pageQuery.extend({ status: z.enum(["published", "hidden"]).optional() }).parse(req.query);
  const filter = query.status ? { status: query.status } : {};
  const [items, total] = await Promise.all([
    DesignModel.find(filter)
      .sort({ createdAt: -1 })
      .skip((query.page - 1) * query.limit)
      .limit(query.limit)
      .populate("author", "name role"),
    DesignModel.countDocuments(filter),
  ]);
  res.json(paged(items, total, query.page, query.limit));
});

// GET /api/v1/admin/catalog-usage   — how many pieces use each category and each style
adminRouter.get("/catalog-usage", async (_req, res) => {
  const [byCategory, byStyle] = await Promise.all([
    ProductModel.aggregate<{ _id: string; count: number }>([{ $group: { _id: "$category", count: { $sum: 1 } } }]),
    ProductModel.aggregate<{ _id: string; count: number }>([
      { $match: { style: { $nin: [null, ""] } } },
      { $group: { _id: "$style", count: { $sum: 1 } } },
    ]),
  ]);
  const toObject = (rows: { _id: unknown; count: number }[]) => Object.fromEntries(rows.map((r) => [String(r._id), r.count]));
  res.json({ categories: toObject(byCategory), styles: toObject(byStyle), categoryCount: await CategoryModel.countDocuments() });
});

// ---------------------------------------------------------------- dashboard numbers

// GET /api/v1/admin/stats
adminRouter.get("/stats", async (_req, res) => {
  const [usersByRole, pendingApprovals, activeProducts, ordersByStatus, revenue] = await Promise.all([
    UserModel.aggregate<{ _id: string; count: number }>([
      { $match: { status: { $ne: "closed" } } },
      { $group: { _id: "$role", count: { $sum: 1 } } },
    ]),
    UserModel.countDocuments({ status: "pending" }),
    ProductModel.countDocuments({ status: "active" }),
    OrderModel.aggregate<{ _id: string; count: number }>([{ $group: { _id: "$status", count: { $sum: 1 } } }]),
    OrderModel.aggregate<{ total: number }>([
      { $match: { status: { $in: ["paid", "completed"] } } },
      { $group: { _id: null, total: { $sum: "$totalCents" } } },
    ]),
  ]);
  const toObject = (rows: { _id: string; count: number }[]) => Object.fromEntries(rows.map((r) => [r._id, r.count]));

  // The last 30 days, and sales per week for the last 6 weeks.
  const DAY = 86_400_000;
  const since30 = new Date(Date.now() - 30 * DAY);
  const since6w = new Date(Date.now() - 42 * DAY);
  const sold = { status: { $in: ["paid", "completed"] as string[] } };
  const [last30, consultations30, newClients30, recentOrders, hiddenReviews] = await Promise.all([
    OrderModel.aggregate<{ total: number; count: number }>([
      { $match: { ...sold, createdAt: { $gte: since30 } } },
      { $group: { _id: null, total: { $sum: "$totalCents" }, count: { $sum: 1 } } },
    ]),
    AppointmentModel.countDocuments({ createdAt: { $gte: since30 } }),
    UserModel.countDocuments({ role: "client", createdAt: { $gte: since30 } }),
    OrderModel.find({ ...sold, createdAt: { $gte: since6w } } as Record<string, unknown>, "totalCents createdAt items").populate(
      "items.atelier",
      "name atelierProfile.shopName",
    ),
    ReviewModel.countDocuments({ status: "hidden" }),
  ]);
  const weeks = Array.from({ length: 6 }, (_, i) => ({ start: new Date(since6w.getTime() + i * 7 * DAY), totalCents: 0 }));
  const byAtelier = new Map<string, number>();
  for (const order of recentOrders) {
    const week = Math.min(5, Math.floor((order.createdAt.getTime() - since6w.getTime()) / (7 * DAY)));
    weeks[week].totalCents += order.totalCents;
    for (const item of order.items) {
      const atelier = item.atelier as unknown as { name?: string; atelierProfile?: { shopName?: string } } | null;
      const name = atelier?.atelierProfile?.shopName || atelier?.name || "Unknown atelier";
      byAtelier.set(name, (byAtelier.get(name) ?? 0) + item.priceCents * item.quantity);
    }
  }
  const topAteliers = [...byAtelier.entries()]
    .sort((a, b) => b[1] - a[1])
    .slice(0, 3)
    .map(([name, totalCents]) => ({ name, totalCents }));

  res.json({
    usersByRole: toObject(usersByRole),
    pendingApprovals,
    activeProducts,
    ordersByStatus: toObject(ordersByStatus),
    revenueCents: revenue[0]?.total ?? 0,
    last30: {
      salesCents: last30[0]?.total ?? 0,
      orders: last30[0]?.count ?? 0,
      consultations: consultations30,
      newClients: newClients30,
    },
    weeks,
    topAteliers,
    hiddenReviews,
  });
});
