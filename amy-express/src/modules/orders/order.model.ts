import { Schema, model, Types, type InferSchemaType, type HydratedDocument } from "mongoose";

export const ORDER_STATUSES = ["pending_payment", "paid", "payment_failed", "cancelled", "completed"] as const;
export const ITEM_STATUSES = ["pending", "shipped", "delivered", "cancelled"] as const;
// The workshop diary: what the atelier shows the client while the piece is being made.
export const DIARY_STEPS = ["started", "making", "finishing", "ready", "note"] as const;

const diaryEntrySchema = new Schema({
  step: { type: String, enum: DIARY_STEPS, required: true },
  note: { type: String, default: "" },
  imageUrl: String,
  at: { type: Date, default: Date.now },
});

// Each line keeps a COPY of the name and price at the time of purchase,
// so changing a product later never changes old orders.
const orderItemSchema = new Schema({
  product: { type: Types.ObjectId, ref: "Product", required: true },
  atelier: { type: Types.ObjectId, ref: "User", required: true, index: true },
  name: { type: String, required: true },
  imageUrl: String,
  priceCents: { type: Number, required: true },
  quantity: { type: Number, required: true, min: 1 },
  status: { type: String, enum: ITEM_STATUSES, default: "pending" },
  shippedAt: Date,
  deliveredAt: Date,
  carrier: String, // filled in by the atelier when shipping
  trackingNumber: String,
  diary: { type: [diaryEntrySchema], default: [] },
});

const orderSchema = new Schema(
  {
    user: { type: Types.ObjectId, ref: "User", required: true, index: true },
    items: { type: [orderItemSchema], required: true },
    // total = pieces − discount + delivery + extras (older orders only have totalCents)
    subtotalCents: Number,
    deliveryCents: { type: Number, default: 0 },
    extrasCents: { type: Number, default: 0 },
    discountCents: { type: Number, default: 0 },
    totalCents: { type: Number, required: true },
    delivery: {
      method: String, // standard | express | white_glove | pickup
      methodLabel: String,
      days: String,
      zone: String,
      slot: String,
      slotLabel: String,
      giftMessage: String,
      extras: [{ _id: false, key: String, label: String, priceCents: Number, included: Boolean }],
      promo: { code: String, label: String },
    },
    currency: { type: String, required: true },
    status: { type: String, enum: ORDER_STATUSES, default: "pending_payment", index: true },
    shippingAddress: {
      fullName: { type: String, required: true },
      phone: { type: String, required: true },
      line1: { type: String, required: true },
      line2: String,
      city: { type: String, required: true },
      postalCode: String,
      country: { type: String, required: true },
    },
    paidAt: Date,
    cancelledAt: Date,
    completedAt: Date,
  },
  { timestamps: true },
);

export type Order = InferSchemaType<typeof orderSchema>;
export type OrderDoc = HydratedDocument<Order>;
export const OrderModel = model("Order", orderSchema);
