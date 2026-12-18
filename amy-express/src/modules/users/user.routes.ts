import { Router } from "express";
import { z } from "zod";
import { authenticate, currentUser, requireUser } from "../../common/auth.js";
import { badRequest, conflict, forbidden, notFound } from "../../common/errors.js";
import { objectId, onlySent } from "../../common/validation.js";
import { env } from "../../config/env.js";
import { deleteFile, saveFile } from "../files/file.storage.js";
import { DOCUMENT_TYPES, fileKind, oneFile, uploadedFile } from "../files/file.routes.js";
import { notifyAdmins } from "../notifications/notify.js";
import { deleteAccount } from "./account-deletion.js";
import { toUserResponse, UserModel, type UserDoc } from "./user.model.js";

export const userRouter = Router();

const designerProfileInput = z.object({
  studioName: z.string().trim().max(100).optional(),
  tagline: z.string().trim().max(160).optional(),
  bio: z.string().max(2000).optional(),
  city: z.string().max(100).optional(),
  specialties: z.array(z.string().max(50)).max(20).optional(),
  hourlyRateCents: z.number().int().min(0).optional(),
  yearsOfPractice: z.number().int().min(0).max(80).optional(),
  languages: z.array(z.string().trim().max(40)).max(10).optional(),
  formats: z.enum(["both", "video", "in_person"]).optional(),
});

const atelierProfileInput = z.object({
  shopName: z.string().min(2).max(100).optional(),
  description: z.string().max(2000).optional(),
  city: z.string().max(100).optional(),
  foundedYear: z.number().int().min(1800).max(2100).optional(),
  craftspeople: z.number().int().min(0).max(10000).optional(),
  shipsTo: z.string().trim().max(200).optional(),
  returnsPolicy: z.string().trim().max(200).optional(),
  leadTime: z.string().trim().max(100).optional(),
});

const registerInput = z.object({
  name: z.string().trim().min(2).max(100),
  // Nobody can register as admin: admins come from ADMIN_EMAILS in .env.
  role: z.enum(["client", "designer", "atelier"]).default("client"),
  phone: z.string().max(30).optional(),
  designerProfile: designerProfileInput.optional(),
  atelierProfile: atelierProfileInput.optional(),
});

// POST /api/v1/users/register
// Called once, right after the person signs up with Firebase in the app.
userRouter.post("/register", authenticate, async (req, res) => {
  const identity = req.identity!;
  const input = registerInput.parse(req.body);
  if (!identity.email) {
    throw badRequest("Your Firebase account has no email address");
  }
  if (await UserModel.exists({ firebaseUid: identity.uid })) {
    throw conflict("You are already registered");
  }

  const isAdmin = env.adminEmails.includes(identity.email.toLowerCase());
  const role = isAdmin ? "admin" : input.role;
  // Designers and ateliers must be approved by an admin before they can sell or take bookings.
  const status = role === "designer" || role === "atelier" ? "pending" : "active";

  const user = await UserModel.create({
    firebaseUid: identity.uid,
    email: identity.email,
    name: input.name,
    phone: input.phone,
    role,
    status,
    designerProfile: role === "designer" ? (input.designerProfile ?? {}) : undefined,
    atelierProfile: role === "atelier" ? (input.atelierProfile ?? {}) : undefined,
  });
  if (status === "pending") {
    void notifyAdmins({
      title: "A new application",
      body: `${user.name} (${role}) wants to join Amy.`,
      link: "/admin/approvals",
    });
  }
  res.status(201).json(toUserResponse(user));
});

// GET /api/v1/users/me
userRouter.get("/me", requireUser, (req, res) => {
  res.json(toUserResponse(currentUser(req)));
});

const updateMeInput = z.object({
  name: z.string().trim().min(2).max(100).optional(),
  phone: z.string().max(30).optional(),
  avatarUrl: z.url().nullable().optional(), // null = remove the photo
  designerProfile: designerProfileInput.optional(),
  atelierProfile: atelierProfileInput.optional(),
});

// PATCH /api/v1/users/me
userRouter.patch("/me", requireUser, async (req, res) => {
  const user = currentUser(req);
  const input = updateMeInput.parse(req.body);

  if (input.name !== undefined) user.name = input.name;
  if (input.phone !== undefined) user.phone = input.phone;
  if (input.avatarUrl !== undefined) user.avatarUrl = input.avatarUrl ?? undefined;
  if (input.designerProfile) {
    if (user.role !== "designer") throw forbidden("Only designers have a designer profile");
    for (const [key, value] of Object.entries(input.designerProfile)) user.set(`designerProfile.${key}`, value);
  }
  if (input.atelierProfile) {
    if (user.role !== "atelier") throw forbidden("Only ateliers have an atelier profile");
    for (const [key, value] of Object.entries(input.atelierProfile)) user.set(`atelierProfile.${key}`, value);
  }
  // A rejected professional who fixes their profile goes back into the approval queue.
  if (user.status === "rejected") {
    user.status = "pending";
    user.rejectionReason = undefined;
  }
  await user.save();
  res.json(toUserResponse(user));
});

// DELETE /api/v1/users/me   — "Delete my account" (see account-deletion.ts for what is kept)
userRouter.delete("/me", requireUser, async (req, res) => {
  await deleteAccount(currentUser(req));
  res.status(204).end();
});

const portfolioInput = z.object({
  title: z.string().trim().min(2).max(150),
  description: z.string().max(2000).optional(),
  imageUrls: z.array(z.url()).max(20).default([]),
});

// POST /api/v1/users/me/portfolio   (designers, even while pending, so admins can judge their work)
userRouter.post("/me/portfolio", requireUser, async (req, res) => {
  const user = currentUser(req);
  if (user.role !== "designer") throw forbidden("Only designers have a portfolio");
  const input = portfolioInput.parse(req.body);
  if (!user.designerProfile) user.set("designerProfile", {});
  const portfolio = user.designerProfile!.portfolio;
  portfolio.push(input);
  await user.save();
  res.status(201).json(portfolio.at(-1));
});

// PATCH /api/v1/users/me/portfolio/:itemId
userRouter.patch("/me/portfolio/:itemId", requireUser, async (req, res) => {
  const user = currentUser(req);
  const item = user.designerProfile?.portfolio.id(objectId.parse(req.params.itemId));
  if (!item) throw notFound("Portfolio item");
  item.set(onlySent(portfolioInput.partial().parse(req.body), req.body));
  await user.save();
  res.json(item);
});

// DELETE /api/v1/users/me/portfolio/:itemId
userRouter.delete("/me/portfolio/:itemId", requireUser, async (req, res) => {
  const user = currentUser(req);
  const item = user.designerProfile?.portfolio.id(objectId.parse(req.params.itemId));
  if (!item) throw notFound("Portfolio item");
  item.deleteOne();
  await user.save();
  res.status(204).end();
});

// ---------------------------------------------------------------- verification (designers & ateliers)

// Only an applicant (pending or rejected) changes their proof; once approved it is locked.
function applicant(user: UserDoc): UserDoc {
  if (user.role !== "designer" && user.role !== "atelier") throw forbidden("Only designers and ateliers send documents");
  if (user.status !== "pending" && user.status !== "rejected") throw badRequest("Your application was already reviewed");
  return user;
}

// POST /api/v1/users/me/verification/documents   (form: file, kind = id | business | work | other)
userRouter.post("/me/verification/documents", requireUser, oneFile, async (req, res) => {
  const user = applicant(currentUser(req));
  const file = uploadedFile(req, DOCUMENT_TYPES);
  const kind = fileKind.parse(req.body?.kind ?? "other");
  if (user.verification!.documents.length >= 10) throw badRequest("You can send up to 10 documents");
  const saved = await saveFile(file, user._id, "verification");
  user.verification!.documents.push({ file: saved.id, name: saved.name, kind, contentType: saved.contentType, size: saved.size });
  await user.save();
  res.status(201).json(toUserResponse(user));
});

// DELETE /api/v1/users/me/verification/documents/:docId
userRouter.delete("/me/verification/documents/:docId", requireUser, async (req, res) => {
  const user = applicant(currentUser(req));
  const doc = user.verification!.documents.id(objectId.parse(req.params.docId));
  if (!doc) throw notFound("Document");
  await deleteFile(doc.file);
  doc.deleteOne();
  await user.save();
  res.json(toUserResponse(user));
});

// POST /api/v1/users/me/verification/submit   { message? }   — "Send for review"
userRouter.post("/me/verification/submit", requireUser, async (req, res) => {
  const user = applicant(currentUser(req));
  const { message } = z.object({ message: z.string().trim().max(1000).optional() }).parse(req.body ?? {});
  if (!user.verification!.documents.length) throw badRequest("Add at least one document first");
  const wasAsked = !!user.verification!.infoRequest;
  user.verification!.submittedAt = new Date();
  user.verification!.infoRequest = undefined;
  user.verification!.infoRequestedAt = undefined;
  if (user.status === "rejected") {
    user.status = "pending";
    user.rejectionReason = undefined;
  }
  await user.save();
  void notifyAdmins({
    title: wasAsked ? "An applicant answered" : "Documents to check",
    body: `${user.name} sent ${user.verification!.documents.length} document(s) for review.${message ? ` “${message.slice(0, 200)}”` : ""}`,
    link: "/admin/approvals",
  });
  res.json(toUserResponse(user));
});

const fcmInput = z.object({ token: z.string().min(10).max(4096) });

// POST /api/v1/users/me/fcm-tokens   — the app sends its push-notification id here.
userRouter.post("/me/fcm-tokens", requireUser, async (req, res) => {
  const { token } = fcmInput.parse(req.body);
  await UserModel.updateOne({ _id: currentUser(req)._id }, { $addToSet: { fcmTokens: token } });
  res.status(204).end();
});

// DELETE /api/v1/users/me/fcm-tokens   — on logout.
userRouter.delete("/me/fcm-tokens", requireUser, async (req, res) => {
  const { token } = fcmInput.parse(req.body);
  await UserModel.updateOne({ _id: currentUser(req)._id }, { $pull: { fcmTokens: token } });
  res.status(204).end();
});
