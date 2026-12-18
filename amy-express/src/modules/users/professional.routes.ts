import { Router } from "express";
import { z } from "zod";
import { notFound } from "../../common/errors.js";
import { escapeRegex, objectId, paged, pageQuery } from "../../common/validation.js";
import { toPublicProfile, UserModel } from "./user.model.js";

// Public lists (no login needed): GET /api/v1/designers and GET /api/v1/ateliers
function professionalRouter(role: "designer" | "atelier") {
  const router = Router();
  const profile = role === "designer" ? "designerProfile" : "atelierProfile";

  const listQuery = pageQuery.extend({
    q: z.string().trim().max(100).optional(),
    city: z.string().trim().max(100).optional(),
    specialty: z.string().trim().max(50).optional(),
    maxRate: z.coerce.number().int().min(0).optional(), // designers: hourly rate in cents
    sort: z.enum(["rating", "newest", "name"]).default("rating"),
  });

  router.get("/", async (req, res) => {
    const { page, limit, q, city, specialty, maxRate, sort } = listQuery.parse(req.query);
    const filter: Record<string, unknown> = { role, status: "active" };
    if (q) filter.name = { $regex: escapeRegex(q), $options: "i" };
    if (city) filter[`${profile}.city`] = { $regex: `^${escapeRegex(city)}$`, $options: "i" };
    if (specialty && role === "designer") filter["designerProfile.specialties"] = specialty;
    if (maxRate !== undefined && role === "designer") filter["designerProfile.hourlyRateCents"] = { $lte: maxRate };

    const order: Record<string, 1 | -1> =
      sort === "rating" ? { [`${profile}.ratingAvg`]: -1 } : sort === "newest" ? { createdAt: -1 } : { name: 1 };

    const [users, total] = await Promise.all([
      UserModel.find(filter).sort(order).skip((page - 1) * limit).limit(limit),
      UserModel.countDocuments(filter),
    ]);
    res.json(paged(users.map(toPublicProfile), total, page, limit));
  });

  router.get("/:id", async (req, res) => {
    const id = objectId.parse(req.params.id);
    const user = await UserModel.findOne({ _id: id, role, status: "active" });
    if (!user) throw notFound(role === "designer" ? "Designer" : "Atelier");
    res.json(toPublicProfile(user));
  });

  return router;
}

export const designerRouter = professionalRouter("designer");
export const atelierRouter = professionalRouter("atelier");
