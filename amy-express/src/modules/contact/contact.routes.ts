import { Router } from "express";
import { Schema, model } from "mongoose";
import { z } from "zod";
import { HttpError } from "../../common/errors.js";
import { notifyAdmins } from "../notifications/notify.js";

// Messages sent from the public Contact page. Kept in the database, and every admin is notified.
const contactMessageSchema = new Schema(
  {
    name: { type: String, required: true },
    email: { type: String, required: true },
    topic: { type: String, required: true },
    orderNumber: String,
    message: { type: String, required: true },
  },
  { timestamps: true },
);
export const ContactMessageModel = model("ContactMessage", contactMessageSchema);

export const TOPICS = ["order", "delivery", "returns", "designer", "atelier", "other"] as const;
const TOPIC_LABELS: Record<(typeof TOPICS)[number], string> = {
  order: "An order",
  delivery: "Delivery",
  returns: "A return",
  designer: "Working with a designer",
  atelier: "Selling as an atelier",
  other: "Something else",
};

const contactInput = z.object({
  name: z.string().trim().min(2).max(100),
  email: z.string().trim().email().max(200),
  topic: z.enum(TOPICS).default("other"),
  orderNumber: z.string().trim().max(30).optional(),
  message: z.string().trim().min(10).max(3000),
});

// A small guard against floods: at most 5 messages per hour from the same address.
const recent = new Map<string, number[]>();
function tooMany(ip: string): boolean {
  const hourAgo = Date.now() - 60 * 60 * 1000;
  const times = (recent.get(ip) ?? []).filter((t) => t > hourAgo);
  times.push(Date.now());
  recent.set(ip, times);
  return times.length > 5;
}

export const contactRouter = Router();

// POST /api/v1/contact   { name, email, topic, orderNumber?, message }   — no login needed
contactRouter.post("/", async (req, res) => {
  const input = contactInput.parse(req.body);
  if (tooMany(req.ip ?? "unknown")) throw new HttpError(429, "TOO_MANY", "Too many messages — please try again in an hour");
  const saved = await ContactMessageModel.create(input);
  void notifyAdmins({
    title: `Contact · ${TOPIC_LABELS[input.topic]}`,
    body: `${input.name} (${input.email})${input.orderNumber ? ` about ${input.orderNumber}` : ""}: ${input.message}`.slice(0, 1000),
    link: "/admin",
  });
  res.status(201).json({ id: saved.id, received: true });
});
