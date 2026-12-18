import { Router } from "express";
import type { Types } from "mongoose";
import { z } from "zod";
import { currentUser, requireRole } from "../../common/auth.js";
import { badRequest, notFound } from "../../common/errors.js";
import { objectId } from "../../common/validation.js";
import { env } from "../../config/env.js";
import { ProductModel } from "../catalog/catalog.model.js";
import { CartModel } from "./cart.model.js";

export const cartRouter = Router();
// The bag is for clients only (professionals and admins do not shop).
cartRouter.use(requireRole("client"));

// Builds the cart answer: each line with the product, its line total, and problems (sold out...).
export async function cartView(userId: Types.ObjectId) {
  const cart = await CartModel.findOne({ user: userId });
  const lines = cart?.items ?? [];
  const products = await ProductModel.find({ _id: { $in: lines.map((l) => l.product) } }).populate(
    "atelier",
    "name atelierProfile.shopName",
  );
  const byId = new Map(products.map((p) => [String(p._id), p]));

  const items = lines.map((line) => {
    const product = byId.get(String(line.product));
    const available = !!product && product.status === "active" && product.stock >= line.quantity;
    return {
      productId: line.product,
      quantity: line.quantity,
      product: product ?? null,
      lineTotalCents: product ? product.priceCents * line.quantity : 0,
      available,
      problem: !product || product.status !== "active" ? "unavailable" : available ? null : "not_enough_stock",
    };
  });
  return {
    items,
    totalCents: items.reduce((sum, i) => sum + (i.available ? i.lineTotalCents : 0), 0),
    currency: env.currency,
    canCheckout: items.length > 0 && items.every((i) => i.available),
  };
}

export async function addToCart(userId: Types.ObjectId, productId: string, quantity: number) {
  const cart = (await CartModel.findOne({ user: userId })) ?? new CartModel({ user: userId, items: [] });
  const line = cart.items.find((i) => String(i.product) === productId);
  if (line) line.quantity += quantity;
  else cart.items.push({ product: productId, quantity });
  await cart.save();
}

// GET /api/v1/cart
cartRouter.get("/", async (req, res) => {
  res.json(await cartView(currentUser(req)._id));
});

// POST /api/v1/cart/items   { productId, quantity }  — adds to what is already there
cartRouter.post("/items", async (req, res) => {
  const { productId, quantity } = z
    .object({ productId: objectId, quantity: z.number().int().min(1).max(99).default(1) })
    .parse(req.body);
  const product = await ProductModel.findOne({ _id: productId, status: "active" });
  if (!product) throw notFound("Product");
  if (product.stock < quantity) throw badRequest(`Only ${product.stock} left in stock`);
  await addToCart(currentUser(req)._id, productId, quantity);
  res.json(await cartView(currentUser(req)._id));
});

// PUT /api/v1/cart/items/:productId   { quantity }  — sets the quantity (0 removes the line)
cartRouter.put("/items/:productId", async (req, res) => {
  const productId = objectId.parse(req.params.productId);
  const { quantity } = z.object({ quantity: z.number().int().min(0).max(99) }).parse(req.body);
  const userId = currentUser(req)._id;
  if (quantity === 0) {
    await CartModel.updateOne({ user: userId }, { $pull: { items: { product: productId } } });
  } else {
    const updated = await CartModel.updateOne(
      { user: userId, "items.product": productId },
      { $set: { "items.$.quantity": quantity } },
    );
    if (updated.matchedCount === 0) throw notFound("Cart item");
  }
  res.json(await cartView(userId));
});

// DELETE /api/v1/cart/items/:productId
cartRouter.delete("/items/:productId", async (req, res) => {
  const productId = objectId.parse(req.params.productId);
  await CartModel.updateOne({ user: currentUser(req)._id }, { $pull: { items: { product: productId } } });
  res.json(await cartView(currentUser(req)._id));
});

// DELETE /api/v1/cart   — empty the cart
cartRouter.delete("/", async (req, res) => {
  await CartModel.updateOne({ user: currentUser(req)._id }, { $set: { items: [] } });
  res.status(204).end();
});
