import { Router } from "express";
import mongoose from "mongoose";
import { z } from "zod";
import { currentUser, requireRole } from "../../common/auth.js";
import { HttpError, badRequest, conflict, notFound } from "../../common/errors.js";
import { objectId, paged, pageQuery } from "../../common/validation.js";
import { env } from "../../config/env.js";
import { CartModel } from "../cart/cart.model.js";
import { cartView } from "../cart/cart.routes.js";
import { ProductModel } from "../catalog/catalog.model.js";
import { notifyUser } from "../notifications/notify.js";
import { chargeOrder, refundOrder } from "../payments/payment.js";
import { COUNTRIES, deliveryInput, deliveryOptions, deliveryRates, quote } from "./delivery.js";
import { DIARY_STEPS, OrderModel, type OrderDoc } from "./order.model.js";

export const orderRouter = Router();

// Puts the quantities of these order lines back into stock.
async function restock(order: OrderDoc, onlyItemIds?: string[]) {
  const lines = order.items.filter((i) => !onlyItemIds || onlyItemIds.includes(String(i._id)));
  await ProductModel.bulkWrite(
    lines.map((line) => ({ updateOne: { filter: { _id: line.product }, update: { $inc: { stock: line.quantity } } } })),
  );
}

const checkoutInput = z.object({
  shippingAddress: z.object({
    fullName: z.string().trim().min(2).max(100),
    phone: z.string().trim().min(6).max(30),
    line1: z.string().trim().min(3).max(200),
    line2: z.string().trim().max(200).optional(),
    city: z.string().trim().min(2).max(100),
    postalCode: z.string().trim().max(20).optional(),
    country: z.string().trim().min(2).max(60),
  }),
  // Delivery method, extras, time slot, gift message, promo code (the country comes from the address).
  delivery: deliveryInput.omit({ country: true }).default({ method: "standard", extras: [], slot: "any" }),
  // Fake payment: send "failure" to test what happens when a card is declined.
  simulatePayment: z.enum(["success", "failure"]).default("success"),
});

/** How many ateliers ship this cart (standard and express are paid per atelier). */
function atelierCount(cart: Awaited<ReturnType<typeof cartView>>) {
  return new Set(cart.items.filter((i) => i.product).map((i) => String(i.product!.atelier._id))).size || 1;
}

// GET /api/v1/orders/delivery-rates   — the public price list (no login needed)
orderRouter.get("/delivery-rates", (_req, res) => {
  res.setHeader("Cache-Control", "public, max-age=3600");
  res.json(deliveryRates());
});

// GET /api/v1/orders/delivery-options?country=Tunisia   — the choices, priced for my bag
orderRouter.get("/delivery-options", requireRole("client"), async (req, res) => {
  const { country } = z.object({ country: z.string().trim().default("Tunisia") }).parse(req.query);
  const cart = await cartView(currentUser(req)._id);
  res.json({ countries: COUNTRIES, ...deliveryOptions(country, cart.totalCents, atelierCount(cart)) });
});

// POST /api/v1/orders/quote   { country, method, extras, slot, promoCode }   — the exact total before paying
orderRouter.post("/quote", requireRole("client"), async (req, res) => {
  const input = deliveryInput.parse(req.body);
  const cart = await cartView(currentUser(req)._id);
  res.json(quote(input, cart.totalCents, atelierCount(cart)));
});

// POST /api/v1/orders/checkout   — turns the cart into an order and pays it.
orderRouter.post("/checkout", requireRole("client"), async (req, res) => {
  const user = currentUser(req);
  const input = checkoutInput.parse(req.body);
  const cart = await cartView(user._id);
  if (!cart.items.length) throw badRequest("Your cart is empty");
  if (!cart.canCheckout) throw new HttpError(409, "CART_PROBLEM", "Some items are no longer available", cart.items);
  const price = quote({ ...input.delivery, country: input.shippingAddress.country }, cart.totalCents, atelierCount(cart));

  // 1) Reserve the stock and create the order in ONE transaction:
  //    either everything is saved, or nothing is (no half-orders, no negative stock).
  let order!: OrderDoc;
  const session = await mongoose.startSession();
  try {
    await session.withTransaction(async () => {
      for (const line of cart.items) {
        const reserved = await ProductModel.updateOne(
          { _id: line.productId, status: "active", stock: { $gte: line.quantity } },
          { $inc: { stock: -line.quantity } },
          { session },
        );
        if (reserved.modifiedCount === 0) throw conflict(`"${line.product!.name}" just sold out`);
      }
      [order] = await OrderModel.create(
        [
          {
            user: user._id,
            currency: env.currency,
            subtotalCents: price.subtotalCents,
            deliveryCents: price.deliveryCents,
            extrasCents: price.extrasCents,
            discountCents: price.discountCents,
            totalCents: price.totalCents,
            delivery: {
              method: price.method,
              methodLabel: price.methodLabel,
              days: price.days,
              zone: price.zone,
              slot: price.slot,
              slotLabel: price.slotLabel,
              giftMessage: price.giftMessage,
              extras: price.extras,
              promo: price.promo,
            },
            shippingAddress: input.shippingAddress,
            items: cart.items.map((line) => ({
              product: line.productId,
              atelier: line.product!.atelier._id,
              name: line.product!.name,
              imageUrl: line.product!.imageUrls[0],
              priceCents: line.product!.priceCents,
              quantity: line.quantity,
            })),
          },
        ],
        { session },
      );
    });
  } finally {
    await session.endSession();
  }

  // 2) Pay. If the payment fails, give the stock back and keep the cart.
  const payment = await chargeOrder(order, input.simulatePayment);
  if (!payment.ok) {
    await restock(order);
    order.status = "payment_failed";
    await order.save();
    res.status(402).json({ error: { status: 402, code: "PAYMENT_FAILED", message: payment.failureReason }, order });
    return;
  }

  order.status = "paid";
  order.paidAt = new Date();
  await order.save();
  await CartModel.updateOne({ user: user._id }, { $set: { items: [] } });

  const ateliers = new Set(order.items.map((i) => String(i.atelier)));
  for (const atelierId of ateliers) {
    const mine = order.items.filter((i) => String(i.atelier) === atelierId);
    void notifyUser(atelierId, {
      title: "A new order to prepare",
      body: `${mine.map((i) => `${i.quantity} × ${i.name}`).join(", ")} — paid and waiting for you.`,
      link: `/atelier/orders/${order.id}`,
      facts: `A client paid an order. Pieces from the recipient's atelier: ${mine.map((i) => `${i.quantity} × ${i.name}`).join(", ")}. Shipping city: ${order.shippingAddress?.city ?? "unknown"}. The atelier should prepare and ship them.`,
      data: { orderId: order.id },
    });
  }
  res.status(201).json(order);
});

// GET /api/v1/orders   — my orders
orderRouter.get("/", requireRole("client"), async (req, res) => {
  const { page, limit } = pageQuery.parse(req.query);
  const filter = { user: currentUser(req)._id };
  const [items, total] = await Promise.all([
    OrderModel.find(filter).sort({ createdAt: -1 }).skip((page - 1) * limit).limit(limit),
    OrderModel.countDocuments(filter),
  ]);
  res.json(paged(items, total, page, limit));
});

// GET /api/v1/orders/sales   — atelier: orders that contain my products (only my lines)
orderRouter.get("/sales", requireRole("atelier"), async (req, res) => {
  const { page, limit, status } = pageQuery
    .extend({ status: z.enum(["pending", "shipped", "delivered", "cancelled"]).optional() })
    .parse(req.query);
  const me = currentUser(req)._id;
  const filter: Record<string, unknown> = {
    status: { $in: ["paid", "completed", "cancelled"] },
    items: { $elemMatch: { atelier: me, ...(status && { status }) } },
  };
  const [orders, total] = await Promise.all([
    OrderModel.find(filter).sort({ createdAt: -1 }).skip((page - 1) * limit).limit(limit).populate("user", "name"),
    OrderModel.countDocuments(filter),
  ]);
  const items = orders.map((order) => ({
    orderId: order.id,
    orderStatus: order.status,
    customer: order.user,
    shippingAddress: order.shippingAddress,
    delivery: order.delivery, // method, time slot, gift message, extras the atelier must prepare
    createdAt: order.createdAt,
    items: order.items.filter((i) => String(i.atelier) === String(me)),
  }));
  res.json(paged(items, total, page, limit));
});

// GET /api/v1/orders/:id   — one of my orders
orderRouter.get("/:id", requireRole("client"), async (req, res) => {
  const order = await OrderModel.findOne({ _id: objectId.parse(req.params.id), user: currentUser(req)._id });
  if (!order) throw notFound("Order");
  res.json(order);
});

// POST /api/v1/orders/:id/cancel   — client, only before anything was shipped. Refunds + restocks.
orderRouter.post("/:id/cancel", requireRole("client"), async (req, res) => {
  const order = await OrderModel.findOne({ _id: objectId.parse(req.params.id), user: currentUser(req)._id });
  if (!order) throw notFound("Order");
  if (order.status !== "paid" || order.items.some((i) => i.status !== "pending")) {
    throw badRequest("This order can no longer be cancelled");
  }
  const refund = await refundOrder(order);
  if (!refund.ok) throw new HttpError(502, "REFUND_FAILED", refund.failureReason ?? "Refund failed");
  await restock(order);
  order.status = "cancelled";
  order.cancelledAt = new Date();
  order.items.forEach((i) => (i.status = "cancelled"));
  await order.save();
  for (const atelierId of new Set(order.items.map((i) => String(i.atelier)))) {
    void notifyUser(atelierId, {
      title: "An order was cancelled",
      body: "The client cancelled their order. There is nothing to ship.",
      link: `/atelier/orders/${order.id}`,
      data: { orderId: order.id },
    });
  }
  res.json(order);
});

// PATCH /api/v1/orders/:id/items/:itemId   { status: "shipped" | "delivered" }   — atelier fulfils its line
const NEXT_STATUS: Record<string, string> = { pending: "shipped", shipped: "delivered" };

orderRouter.patch("/:id/items/:itemId", requireRole("atelier"), async (req, res) => {
  const { status, carrier, trackingNumber } = z
    .object({
      status: z.enum(["shipped", "delivered"]),
      carrier: z.string().trim().max(100).optional(),
      trackingNumber: z.string().trim().max(100).optional(),
    })
    .parse(req.body);
  const order = await OrderModel.findOne({ _id: objectId.parse(req.params.id), status: "paid" });
  const item = order?.items.id(objectId.parse(req.params.itemId));
  if (!order || !item || String(item.atelier) !== String(currentUser(req)._id)) throw notFound("Order item");
  if (NEXT_STATUS[item.status] !== status) {
    throw badRequest(`An item that is "${item.status}" cannot become "${status}"`);
  }
  item.status = status;
  if (status === "shipped") {
    item.shippedAt = new Date();
    if (carrier) item.carrier = carrier;
    if (trackingNumber) item.trackingNumber = trackingNumber;
  }
  if (status === "delivered") item.deliveredAt = new Date();
  if (order.items.every((i) => i.status === "delivered" || i.status === "cancelled")) {
    order.status = "completed";
    order.completedAt = new Date();
  }
  await order.save();
  void notifyUser(order.user, {
    title: status === "delivered" ? "Delivered" : status === "shipped" ? "On its way" : "Order update",
    body: `“${item.name}” is ${status}.${item.trackingNumber ? ` Tracking: ${item.carrier ?? ""} ${item.trackingNumber}` : ""}`,
    link: "/orders",
    facts: `The client's piece "${item.name}" is now ${status}.${item.carrier ? ` Carrier: ${item.carrier}.` : ""}${item.trackingNumber ? ` Tracking number: ${item.trackingNumber}.` : ""}${status === "delivered" ? " They can now leave a review from their orders page." : ""}`,
    data: { orderId: order.id },
  });
  res.json(order);
});

// POST /api/v1/orders/:id/items/:itemId/diary   { step, note, imageUrl }
// The atelier shows the client how their piece is being made (until it is delivered).
const STEP_TITLES: Record<(typeof DIARY_STEPS)[number], string> = {
  started: "Work has started",
  making: "Taking shape",
  finishing: "The finishing touches",
  ready: "Ready to leave the workshop",
  note: "A word from the workshop",
};

orderRouter.post("/:id/items/:itemId/diary", requireRole("atelier"), async (req, res) => {
  const input = z
    .object({
      step: z.enum(DIARY_STEPS),
      note: z.string().trim().max(500).default(""),
      imageUrl: z.string().trim().url().max(500).optional(),
    })
    .refine((v) => v.note || v.imageUrl, { message: "Add a photo or a few words" })
    .parse(req.body);
  const order = await OrderModel.findOne({ _id: objectId.parse(req.params.id), status: "paid" });
  const item = order?.items.id(objectId.parse(req.params.itemId));
  if (!order || !item || String(item.atelier) !== String(currentUser(req)._id)) throw notFound("Order item");
  if (item.status === "delivered" || item.status === "cancelled") throw badRequest("This piece is no longer in the workshop");
  if (item.diary.length >= 20) throw badRequest("The diary is full (20 entries)");
  item.diary.push(input);
  await order.save();
  void notifyUser(order.user, {
    title: `${STEP_TITLES[input.step]} · ${item.name}`,
    body: input.note || "The workshop shared a new photo of your piece.",
    link: "/orders",
    facts: `The atelier making the client's piece "${item.name}" posted an update in the workshop diary: ${STEP_TITLES[input.step]}.${input.note ? ` Their words: "${input.note}".` : ""}${input.imageUrl ? " With a photo." : ""}`,
    data: { orderId: order.id },
  });
  res.status(201).json(order);
});
