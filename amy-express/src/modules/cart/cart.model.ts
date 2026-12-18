import { Schema, model, Types, type InferSchemaType } from "mongoose";

// One cart per user.
const cartSchema = new Schema(
  {
    user: { type: Types.ObjectId, ref: "User", required: true, unique: true },
    items: [
      {
        _id: false,
        product: { type: Types.ObjectId, ref: "Product", required: true },
        quantity: { type: Number, required: true, min: 1 },
      },
    ],
  },
  { timestamps: true },
);

export type Cart = InferSchemaType<typeof cartSchema>;
export const CartModel = model("Cart", cartSchema);
