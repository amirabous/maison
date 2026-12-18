import { Schema, model, Types, type InferSchemaType, type HydratedDocument } from "mongoose";

export const MOODBOARD_TYPES = ["furniture", "image", "color", "material", "note"] as const;

// One thing placed on the moodboard canvas (like a sticker on a board).
const moodboardItemSchema = new Schema({
  type: { type: String, enum: MOODBOARD_TYPES, required: true },
  product: { type: Types.ObjectId, ref: "Product" }, // type "furniture"
  design: { type: Types.ObjectId, ref: "Design" }, // type "image" from the gallery
  imageUrl: String, // type "image" / "material"
  colorHex: String, // type "color"
  label: String,
  text: String, // type "note"
  // position and size on the canvas (pixels), and which item is on top (z)
  x: { type: Number, default: 0 },
  y: { type: Number, default: 0 },
  width: { type: Number, default: 200 },
  height: { type: Number, default: 200 },
  z: { type: Number, default: 0 },
  rotation: { type: Number, default: 0 }, // degrees, clockwise
  flipped: { type: Boolean, default: false }, // mirrored left-right
});

const expenseSchema = new Schema(
  {
    label: { type: String, required: true },
    category: { type: String, default: "other" }, // furniture, paint, labor, decor, other
    amountCents: { type: Number, required: true, min: 0 },
    paid: { type: Boolean, default: false },
    date: { type: Date, default: Date.now },
  },
  { timestamps: true },
);

// A client's decoration project ("My living room makeover").
const projectSchema = new Schema(
  {
    owner: { type: Types.ObjectId, ref: "User", required: true, index: true },
    name: { type: String, required: true, trim: true },
    room: String,
    style: String,
    description: { type: String, default: "" },
    budgetCents: { type: Number, default: 0, min: 0 },
    currency: { type: String, required: true },
    status: { type: String, enum: ["planning", "in_progress", "done"], default: "planning" },
    moodboard: { type: [moodboardItemSchema], default: [] },
    expenses: { type: [expenseSchema], default: [] },
  },
  { timestamps: true },
);

export type Project = InferSchemaType<typeof projectSchema>;
export type ProjectDoc = HydratedDocument<Project>;
export const ProjectModel = model("Project", projectSchema);
