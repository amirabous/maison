import { Router } from "express";
import { currentUser, requireUser } from "../../common/auth.js";
import { notFound } from "../../common/errors.js";
import { objectId } from "../../common/validation.js";
import { NotificationModel } from "./notification.model.js";

export const notificationRouter = Router();

// GET /api/v1/notifications   — my 30 latest, and how many are unread
notificationRouter.get("/", requireUser, async (req, res) => {
  const user = currentUser(req)._id;
  const [items, unread] = await Promise.all([
    NotificationModel.find({ user }).sort({ createdAt: -1 }).limit(30),
    NotificationModel.countDocuments({ user, read: false }),
  ]);
  res.json({ items, unread });
});

// POST /api/v1/notifications/read-all
notificationRouter.post("/read-all", requireUser, async (req, res) => {
  await NotificationModel.updateMany({ user: currentUser(req)._id, read: false }, { read: true });
  res.status(204).end();
});

// POST /api/v1/notifications/:id/read
notificationRouter.post("/:id/read", requireUser, async (req, res) => {
  const done = await NotificationModel.updateOne({ _id: objectId.parse(req.params.id), user: currentUser(req)._id }, { read: true });
  if (!done.matchedCount) throw notFound("Notification");
  res.status(204).end();
});
