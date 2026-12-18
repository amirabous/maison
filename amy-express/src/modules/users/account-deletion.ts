import { conflict, forbidden } from "../../common/errors.js";
import { AppointmentModel } from "../appointments/appointment.model.js";
import { CartModel } from "../cart/cart.model.js";
import { ProductModel } from "../catalog/catalog.model.js";
import { deleteFilesOf } from "../files/file.storage.js";
import { DesignModel, FavoriteModel } from "../inspiration/design.model.js";
import { NotificationModel } from "../notifications/notification.model.js";
import { OrderModel } from "../orders/order.model.js";
import { ProjectModel } from "../studio/project.model.js";
import type { UserDoc } from "./user.model.js";

// "Delete my account" (DELETE /users/me).
//
// What disappears: name, email, phone, photo, bag, favorites, Studio projects, notices,
// the private documents sent for approval, and (for clients) every photo they uploaded.
// What stays, without the name: past orders and reviews — ateliers need their sales records.
// Designers' and ateliers' public work is hidden from the site.
// The Firebase login itself is deleted by the website right after this (it needs a fresh sign-in).

/** Refuses when something is still in progress, so nobody is left waiting. */
async function checkNothingOpen(user: UserDoc): Promise<void> {
  if (user.role === "admin") throw forbidden("Admin accounts cannot be deleted from the website.");

  const openItem = { $elemMatch: { status: { $in: ["pending", "shipped"] } } };
  const openOrders = await OrderModel.countDocuments({
    status: "paid",
    $or: [
      { user: user._id, items: openItem },
      { items: { $elemMatch: { atelier: user._id, status: { $in: ["pending", "shipped"] } } } },
    ],
  });
  if (openOrders > 0) {
    throw conflict(
      user.role === "atelier"
        ? "You still have orders to send. Ship them (or cancel them) before deleting your account."
        : "You have an order on its way. You can delete your account once it has been delivered.",
    );
  }

  const openAppointments = await AppointmentModel.countDocuments({
    $or: [{ client: user._id }, { designer: user._id }],
    status: { $in: ["requested", "accepted"] },
    startsAt: { $gte: new Date() },
  });
  if (openAppointments > 0) {
    throw conflict(
      user.role === "designer"
        ? "You have upcoming consultations. Decline or complete them before deleting your account."
        : "You have an upcoming consultation. Cancel it before deleting your account.",
    );
  }
}

export async function deleteAccount(user: UserDoc): Promise<void> {
  await checkNothingOpen(user);
  const id = user._id;

  await Promise.all([
    CartModel.deleteMany({ user: id }),
    FavoriteModel.deleteMany({ user: id }),
    FavoriteModel.deleteMany({ targetType: "designer", targetId: id }),
    ProjectModel.deleteMany({ owner: id }),
    NotificationModel.deleteMany({ user: id }),
    // Their work leaves the site (kept in the database so past orders still show the piece).
    ProductModel.updateMany({ atelier: id, status: "active" }, { status: "archived" }),
    DesignModel.updateMany({ author: id }, { status: "hidden" }),
    // Private documents (ID, business registration) always go.
    deleteFilesOf(id, "verification"),
    // A client's photos are only theirs. A professional's photos may appear in clients' boards
    // and past orders, so those stay.
    user.role === "client" ? deleteFilesOf(id, "image") : Promise.resolve(),
  ]);

  // Keep the record (orders and reviews point to it) but remove everything that says who it was.
  user.set({
    name: "Deleted member",
    email: `deleted-${String(id)}@amy.invalid`,
    firebaseUid: `deleted:${String(id)}`, // nobody can sign in to it any more
    status: "closed",
    phone: undefined,
    avatarUrl: undefined,
    rejectionReason: undefined,
    designerProfile: undefined,
    atelierProfile: undefined,
    verification: {},
    fcmTokens: [],
  });
  await user.save();
}
