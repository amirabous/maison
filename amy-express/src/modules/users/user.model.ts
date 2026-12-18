import { Schema, model, type InferSchemaType, type HydratedDocument } from "mongoose";

export const ROLES = ["client", "designer", "atelier", "admin"] as const;
export type Role = (typeof ROLES)[number];

// active    = can use everything for their role
// pending   = designer/atelier waiting for admin approval
// rejected  = admin said no (they can fix their profile and ask again)
// suspended = blocked by an admin
// closed    = the person deleted their account (name and email removed)
export const USER_STATUSES = ["active", "pending", "rejected", "suspended", "closed"] as const;
export type UserStatus = (typeof USER_STATUSES)[number];

const portfolioItemSchema = new Schema(
  {
    title: { type: String, required: true },
    description: String,
    imageUrls: { type: [String], default: [] },
  },
  { timestamps: true },
);

const designerProfileSchema = new Schema(
  {
    studioName: String,
    tagline: String, // one line under the name
    bio: String,
    city: String,
    specialties: { type: [String], default: [] },
    hourlyRateCents: Number,
    yearsOfPractice: Number,
    languages: { type: [String], default: [] },
    formats: { type: String, enum: ["both", "video", "in_person"], default: "both" },
    portfolio: { type: [portfolioItemSchema], default: [] },
    ratingAvg: { type: Number, default: 0 },
    ratingCount: { type: Number, default: 0 },
  },
  { _id: false },
);

const atelierProfileSchema = new Schema(
  {
    shopName: String,
    description: String,
    city: String,
    foundedYear: Number,
    craftspeople: Number,
    shipsTo: String,
    returnsPolicy: String,
    leadTime: String,
    ratingAvg: { type: Number, default: 0 },
    ratingCount: { type: Number, default: 0 },
  },
  { _id: false },
);

// A proof a designer or atelier sends with their application (ID, business registration, photos of work).
export const DOCUMENT_KINDS = ["id", "business", "work", "other"] as const;
const verificationDocumentSchema = new Schema({
  file: { type: Schema.Types.ObjectId, required: true }, // the file in GridFS
  name: { type: String, required: true },
  kind: { type: String, enum: DOCUMENT_KINDS, default: "other" },
  contentType: String,
  size: Number,
  uploadedAt: { type: Date, default: Date.now },
});

// What an admin needs to check an application.
const verificationSchema = new Schema(
  {
    documents: { type: [verificationDocumentSchema], default: [] },
    submittedAt: Date, // last time the applicant pressed "Send for review"
    infoRequest: String, // what the admin asked for ("Please add your business registration")
    infoRequestedAt: Date,
  },
  { _id: false },
);

const userSchema = new Schema(
  {
    // The link between Firebase (who you are) and our database (what you can do).
    firebaseUid: { type: String, required: true, unique: true },
    email: { type: String, required: true, lowercase: true, trim: true },
    name: { type: String, required: true, trim: true },
    phone: String,
    avatarUrl: String,
    role: { type: String, enum: ROLES, required: true, default: "client" },
    status: { type: String, enum: USER_STATUSES, required: true, default: "active" },
    rejectionReason: String,
    designerProfile: designerProfileSchema,
    atelierProfile: atelierProfileSchema,
    verification: { type: verificationSchema, default: () => ({}) },
    // Phone/browser ids for Firebase Cloud Messaging (push notifications).
    fcmTokens: { type: [String], default: [] },
  },
  { timestamps: true },
);

userSchema.index({ role: 1, status: 1 });

export type User = InferSchemaType<typeof userSchema>;
export type UserDoc = HydratedDocument<User>;
export const UserModel = model("User", userSchema);

// What we send back to the browser (never the internal fields like fcmTokens).
export function toUserResponse(user: UserDoc) {
  return {
    id: user.id as string,
    email: user.email,
    name: user.name,
    phone: user.phone,
    avatarUrl: user.avatarUrl,
    role: user.role,
    status: user.status,
    rejectionReason: user.rejectionReason,
    designerProfile: user.designerProfile,
    atelierProfile: user.atelierProfile,
    verification: user.role === "designer" || user.role === "atelier" ? user.verification : undefined,
    createdAt: user.createdAt,
  };
}

// The public view of a designer or atelier (no email or phone).
export function toPublicProfile(user: UserDoc) {
  return {
    id: user.id as string,
    name: user.name,
    avatarUrl: user.avatarUrl,
    role: user.role,
    designerProfile: user.role === "designer" ? user.designerProfile : undefined,
    atelierProfile: user.role === "atelier" ? user.atelierProfile : undefined,
  };
}
