import { Router } from "express";
import { Schema, model, Types } from "mongoose";
import { z } from "zod";
import { currentUser, requireActive } from "../../common/auth.js";
import { forbidden, notFound } from "../../common/errors.js";
import { objectId, paged, pageQuery } from "../../common/validation.js";
import { AppointmentModel } from "../appointments/appointment.model.js";
import { ProductModel } from "../catalog/catalog.model.js";
import { OrderModel } from "../orders/order.model.js";
import { UserModel } from "../users/user.model.js";

// ---------------------------------------------------------------- model
const reviewSchema = new Schema(
  {
    author: { type: Types.ObjectId, ref: "User", required: true },
    targetType: { type: String, enum: ["product", "designer"], required: true },
    targetId: { type: Types.ObjectId, required: true },
    rating: { type: Number, required: true, min: 1, max: 5 },
    title: { type: String, default: "" },
    comment: { type: String, default: "" },
    status: { type: String, enum: ["visible", "hidden"], default: "visible" },
  },
  { timestamps: true },
);
// One review per person per product/designer.
reviewSchema.index({ author: 1, targetType: 1, targetId: 1 }, { unique: true });
reviewSchema.index({ targetType: 1, targetId: 1, status: 1 });
export const ReviewModel = model("Review", reviewSchema);

type TargetType = "product" | "designer";

// Recalculates the average stars shown on the product / designer.
export async function refreshRating(targetType: TargetType, targetId: Types.ObjectId | string) {
  const [stats] = await ReviewModel.aggregate<{ avg: number; count: number }>([
    { $match: { targetType, targetId: new Types.ObjectId(String(targetId)), status: "visible" } },
    { $group: { _id: null, avg: { $avg: "$rating" }, count: { $sum: 1 } } },
  ]);
  const ratingAvg = stats ? Math.round(stats.avg * 10) / 10 : 0;
  const ratingCount = stats?.count ?? 0;
  if (targetType === "product") {
    await ProductModel.updateOne({ _id: targetId }, { ratingAvg, ratingCount });
  } else {
    await UserModel.updateOne(
      { _id: targetId },
      { "designerProfile.ratingAvg": ratingAvg, "designerProfile.ratingCount": ratingCount },
    );
  }
}

// "Verified" reviews only: you must have received the product, or finished an appointment.
async function canReview(userId: Types.ObjectId, targetType: TargetType, targetId: string) {
  if (targetType === "product") {
    return OrderModel.exists({ user: userId, items: { $elemMatch: { product: targetId, status: "delivered" } } });
  }
  return AppointmentModel.exists({ client: userId, designer: targetId, status: "completed" });
}

// ---------------------------------------------------------------- routes
export const reviewRouter = Router();
const targetTypeSchema = z.enum(["product", "designer"]);

// GET /api/v1/reviews?targetType=product&targetId=...   (public)
reviewRouter.get("/", async (req, res) => {
  const query = pageQuery.extend({ targetType: targetTypeSchema, targetId: objectId }).parse(req.query);
  const filter: Record<string, unknown> = { targetType: query.targetType, targetId: query.targetId, status: "visible" };
  const [items, total] = await Promise.all([
    ReviewModel.find(filter)
      .sort({ createdAt: -1 })
      .skip((query.page - 1) * query.limit)
      .limit(query.limit)
      .populate("author", "name avatarUrl"),
    ReviewModel.countDocuments(filter),
  ]);
  res.json(paged(items, total, query.page, query.limit));
});

const reviewInput = z.object({
  targetType: targetTypeSchema,
  targetId: objectId,
  rating: z.number().int().min(1).max(5),
  title: z.string().trim().max(120).default(""),
  comment: z.string().max(3000).default(""),
});

// POST /api/v1/reviews   — writing again updates your previous review
reviewRouter.post("/", requireActive, async (req, res) => {
  const user = currentUser(req);
  const input = reviewInput.parse(req.body);
  if (!(await canReview(user._id, input.targetType, input.targetId))) {
    throw forbidden(
      input.targetType === "product"
        ? "You can review a product after it was delivered to you"
        : "You can review a designer after a completed appointment",
    );
  }
  const review = await ReviewModel.findOneAndUpdate(
    { author: user._id, targetType: input.targetType, targetId: input.targetId },
    { rating: input.rating, title: input.title, comment: input.comment },
    { upsert: true, returnDocument: "after", runValidators: true },
  );
  await refreshRating(input.targetType, input.targetId);
  res.status(201).json(review);
});

// DELETE /api/v1/reviews/:id   — your own review
reviewRouter.delete("/:id", requireActive, async (req, res) => {
  const review = await ReviewModel.findOneAndDelete({ _id: objectId.parse(req.params.id), author: currentUser(req)._id });
  if (!review) throw notFound("Review");
  await refreshRating(review.targetType as TargetType, review.targetId);
  res.status(204).end();
});
