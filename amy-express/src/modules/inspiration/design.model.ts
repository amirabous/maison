import { Schema, model, Types, type InferSchemaType } from "mongoose";

// An inspiration photo/room in the "Discover" gallery, with "shop the look" product links.
const designSchema = new Schema(
  {
    author: { type: Types.ObjectId, ref: "User", required: true, index: true },
    title: { type: String, required: true, trim: true },
    description: { type: String, default: "" },
    imageUrls: { type: [String], default: [] }, // may be empty until photos are uploaded
    room: String, // "living-room", "bedroom", ...
    style: String,
    products: [{ type: Types.ObjectId, ref: "Product" }],
    status: { type: String, enum: ["published", "hidden"], default: "published", index: true },
  },
  { timestamps: true },
);

export type Design = InferSchemaType<typeof designSchema>;
export const DesignModel = model("Design", designSchema);

// A heart on a product, a design or a designer.
const favoriteSchema = new Schema(
  {
    user: { type: Types.ObjectId, ref: "User", required: true },
    targetType: { type: String, enum: ["product", "design", "designer"], required: true },
    targetId: { type: Types.ObjectId, required: true },
  },
  { timestamps: true },
);
favoriteSchema.index({ user: 1, targetType: 1, targetId: 1 }, { unique: true });

export const FavoriteModel = model("Favorite", favoriteSchema);
