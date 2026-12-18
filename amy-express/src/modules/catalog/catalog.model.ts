import { Schema, model, Types, type InferSchemaType, type HydratedDocument } from "mongoose";

// A shop category, e.g. "Living room" > "Sofas".
const categorySchema = new Schema(
  {
    name: { type: String, required: true, trim: true },
    slug: { type: String, required: true, unique: true, lowercase: true, trim: true },
    parent: { type: Types.ObjectId, ref: "Category", default: null },
    imageUrl: String,
  },
  { timestamps: true },
);

export type Category = InferSchemaType<typeof categorySchema>;
export const CategoryModel = model("Category", categorySchema);

// A piece of furniture or decor sold by an atelier.
const productSchema = new Schema(
  {
    atelier: { type: Types.ObjectId, ref: "User", required: true, index: true },
    category: { type: Types.ObjectId, ref: "Category", required: true, index: true },
    name: { type: String, required: true, trim: true },
    description: { type: String, default: "" },
    priceCents: { type: Number, required: true, min: 0 },
    currency: { type: String, required: true },
    stock: { type: Number, required: true, min: 0, default: 0 },
    imageUrls: { type: [String], default: [] },
    style: String, // e.g. "scandinavian", "boho"
    material: String, // e.g. "oak", "velvet"
    color: String,
    dimensionsCm: {
      width: Number,
      height: Number,
      depth: Number,
    },
    // active = visible in the shop · archived = removed by the atelier · hidden = removed by an admin
    status: { type: String, enum: ["active", "archived", "hidden"], default: "active", index: true },
    ratingAvg: { type: Number, default: 0 },
    ratingCount: { type: Number, default: 0 },
  },
  { timestamps: true },
);

productSchema.index({ name: "text", description: "text" });

export type Product = InferSchemaType<typeof productSchema>;
export type ProductDoc = HydratedDocument<Product>;
export const ProductModel = model("Product", productSchema);
