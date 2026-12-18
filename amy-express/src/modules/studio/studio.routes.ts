import { Router, type Request } from "express";
import { z } from "zod";
import { currentUser, requireActive, requireRole } from "../../common/auth.js";
import { badRequest, notFound } from "../../common/errors.js";
import { cents, objectId, onlySent } from "../../common/validation.js";
import { env } from "../../config/env.js";
import { AppointmentModel } from "../appointments/appointment.model.js";
import { addToCart, cartView } from "../cart/cart.routes.js";
import { ProductModel } from "../catalog/catalog.model.js";
import { MOODBOARD_TYPES, ProjectModel } from "./project.model.js";

export const projectRouter = Router();

// Finds a project the current user may see:
// - "owner": only the client who owns it
// - "read":  the owner, or a designer with an accepted/completed appointment on it
async function findProject(req: Request, access: "owner" | "read") {
  const user = currentUser(req);
  const id = objectId.parse(req.params.id);
  const project = await ProjectModel.findById(id);
  if (!project) throw notFound("Project");
  if (String(project.owner) === String(user._id)) return project;
  if (access === "read" && user.role === "designer") {
    const linked = await AppointmentModel.exists({
      project: project._id,
      designer: user._id,
      status: { $in: ["accepted", "completed"] },
    });
    if (linked) return project;
  }
  throw notFound("Project"); // not yours → it "does not exist"
}

const projectInput = z.object({
  name: z.string().trim().min(2).max(120),
  room: z.string().trim().max(50).optional(),
  style: z.string().trim().max(50).optional(),
  description: z.string().max(5000).default(""),
  budgetCents: cents.default(0),
  status: z.enum(["planning", "in_progress", "done"]).default("planning"),
});

// GET /api/v1/projects   — my projects (or, for a designer, the projects shared with me)
projectRouter.get("/", requireRole("client", "designer"), async (req, res) => {
  const user = currentUser(req);
  if (user.role === "designer") {
    const ids = await AppointmentModel.distinct("project", {
      designer: user._id,
      status: { $in: ["accepted", "completed"] },
      project: { $ne: null },
    });
    res.json(await ProjectModel.find({ _id: { $in: ids } }, { expenses: 0 }).sort({ updatedAt: -1 }));
    return;
  }
  res.json(await ProjectModel.find({ owner: user._id }, { moodboard: 0 }).sort({ updatedAt: -1 }));
});

// POST /api/v1/projects   (clients)
projectRouter.post("/", requireRole("client"), async (req, res) => {
  const input = projectInput.parse(req.body);
  const project = await ProjectModel.create({ ...input, owner: currentUser(req)._id, currency: env.currency });
  res.status(201).json(project);
});

// GET /api/v1/projects/:id   (with furniture details on the moodboard)
projectRouter.get("/:id", requireActive, async (req, res) => {
  const project = await findProject(req, "read");
  await project.populate("moodboard.product", "name priceCents currency imageUrls stock status");
  await project.populate("moodboard.design", "title imageUrls");
  res.json(project);
});

// PATCH /api/v1/projects/:id
projectRouter.patch("/:id", requireActive, async (req, res) => {
  const project = await findProject(req, "owner");
  project.set(onlySent(projectInput.partial().parse(req.body), req.body));
  await project.save();
  res.json(project);
});

// DELETE /api/v1/projects/:id
projectRouter.delete("/:id", requireActive, async (req, res) => {
  const project = await findProject(req, "owner");
  await project.deleteOne();
  res.status(204).end();
});

// ---------------------------------------------------------------- moodboard
const moodboardItemInput = z
  .object({
    type: z.enum(MOODBOARD_TYPES),
    product: objectId.optional(),
    design: objectId.optional(),
    imageUrl: z.url().optional(),
    colorHex: z
      .string()
      .regex(/^#[0-9a-f]{6}$/i, "Use a color like #A1B2C3")
      .optional(),
    label: z.string().max(100).optional(),
    text: z.string().max(2000).optional(),
    x: z.number().default(0),
    y: z.number().default(0),
    width: z.number().positive().max(5000).default(200),
    height: z.number().positive().max(5000).default(200),
    z: z.number().int().default(0),
    rotation: z.number().min(-360).max(360).default(0),
    flipped: z.boolean().default(false),
  })
  .refine((item) => item.type !== "furniture" || item.product, "A furniture item needs a product")
  .refine((item) => item.type !== "color" || item.colorHex, "A color item needs colorHex")
  .refine((item) => item.type !== "note" || item.text, "A note needs text")
  .refine((item) => !["image", "material"].includes(item.type) || item.imageUrl || item.design, "An image needs imageUrl or design");

// PUT /api/v1/projects/:id/moodboard   { items: [...] }
// The editor autosaves the WHOLE board every few seconds, so we simply replace it.
projectRouter.put("/:id/moodboard", requireActive, async (req, res) => {
  const project = await findProject(req, "owner");
  const { items } = z.object({ items: z.array(moodboardItemInput).max(300) }).parse(req.body);
  const productIds = [...new Set(items.filter((i) => i.product).map((i) => i.product!))];
  if (productIds.length && (await ProductModel.countDocuments({ _id: { $in: productIds } })) !== productIds.length) {
    throw badRequest("Some furniture on the board does not exist");
  }
  project.set("moodboard", items);
  await project.save();
  res.json(project.moodboard);
});

// POST /api/v1/projects/:id/moodboard/add-to-cart   — "buy this board"
projectRouter.post("/:id/moodboard/add-to-cart", requireActive, async (req, res) => {
  const project = await findProject(req, "owner");
  const productIds = project.moodboard.filter((i) => i.type === "furniture" && i.product).map((i) => String(i.product));
  const available = await ProductModel.find({ _id: { $in: productIds }, status: "active", stock: { $gt: 0 } }, { _id: 1 });
  for (const product of available) await addToCart(currentUser(req)._id, String(product._id), 1);
  res.json({ added: available.length, skipped: new Set(productIds).size - available.length, cart: await cartView(currentUser(req)._id) });
});

// ---------------------------------------------------------------- expenses & budget
const expenseInput = z.object({
  label: z.string().trim().min(1).max(150),
  category: z.enum(["furniture", "paint", "labor", "decor", "other"]).default("other"),
  amountCents: cents,
  paid: z.boolean().default(false),
  date: z.coerce.date().optional(),
});

// POST /api/v1/projects/:id/expenses
projectRouter.post("/:id/expenses", requireActive, async (req, res) => {
  const project = await findProject(req, "owner");
  project.expenses.push(expenseInput.parse(req.body));
  await project.save();
  res.status(201).json(project.expenses.at(-1));
});

// PATCH /api/v1/projects/:id/expenses/:expenseId
projectRouter.patch("/:id/expenses/:expenseId", requireActive, async (req, res) => {
  const project = await findProject(req, "owner");
  const expense = project.expenses.id(objectId.parse(req.params.expenseId));
  if (!expense) throw notFound("Expense");
  expense.set(onlySent(expenseInput.partial().parse(req.body), req.body));
  await project.save();
  res.json(expense);
});

// DELETE /api/v1/projects/:id/expenses/:expenseId
projectRouter.delete("/:id/expenses/:expenseId", requireActive, async (req, res) => {
  const project = await findProject(req, "owner");
  const expense = project.expenses.id(objectId.parse(req.params.expenseId));
  if (!expense) throw notFound("Expense");
  expense.deleteOne();
  await project.save();
  res.status(204).end();
});

// GET /api/v1/projects/:id/budget   — how much is planned, spent, paid and left
projectRouter.get("/:id/budget", requireActive, async (req, res) => {
  const project = await findProject(req, "read");
  const spentCents = project.expenses.reduce((sum, e) => sum + e.amountCents, 0);
  const paidCents = project.expenses.filter((e) => e.paid).reduce((sum, e) => sum + e.amountCents, 0);
  const byCategory: Record<string, number> = {};
  for (const e of project.expenses) byCategory[e.category] = (byCategory[e.category] ?? 0) + e.amountCents;

  // What the furniture on the moodboard would cost if bought now.
  const productIds = project.moodboard.filter((i) => i.type === "furniture" && i.product).map((i) => i.product);
  const products = await ProductModel.find({ _id: { $in: productIds } }, { priceCents: 1 });
  const moodboardFurnitureCents = products.reduce((sum, p) => sum + p.priceCents, 0);

  res.json({
    currency: project.currency,
    budgetCents: project.budgetCents,
    spentCents,
    paidCents,
    remainingCents: project.budgetCents - spentCents,
    overBudget: spentCents > project.budgetCents && project.budgetCents > 0,
    byCategory,
    moodboardFurnitureCents,
  });
});
