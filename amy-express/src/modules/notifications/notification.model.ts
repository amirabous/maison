import { Schema, model, Types } from "mongoose";

// One message in a person's notification bell ("Your account was approved").
const notificationSchema = new Schema(
  {
    user: { type: Types.ObjectId, ref: "User", required: true },
    title: { type: String, required: true },
    body: { type: String, required: true },
    link: String, // where clicking it goes on the website, e.g. "/orders"
    read: { type: Boolean, default: false },
  },
  { timestamps: true },
);
notificationSchema.index({ user: 1, createdAt: -1 });

export const NotificationModel = model("Notification", notificationSchema);
