import type { Request, RequestHandler } from "express";
import { verifyIdToken, type FirebaseIdentity } from "../config/firebase.js";
import { UserModel, type Role, type UserDoc } from "../modules/users/user.model.js";
import { HttpError, forbidden, unauthorized } from "./errors.js";

declare global {
  // eslint-disable-next-line @typescript-eslint/no-namespace
  namespace Express {
    interface Request {
      identity?: FirebaseIdentity; // who Firebase says you are
      user?: UserDoc; // your account in our database
    }
  }
}

// Step 1 — "Who are you?"  Reads "Authorization: Bearer <token>" and asks Firebase to check it.
async function identify(req: Request): Promise<FirebaseIdentity> {
  const [scheme, token] = (req.headers.authorization ?? "").split(" ");
  if (scheme !== "Bearer" || !token) throw unauthorized();
  try {
    req.identity = await verifyIdToken(token);
    return req.identity;
  } catch {
    throw unauthorized("Your login token is invalid or expired");
  }
}

// Step 2 — "Do you have an account here?"  Loads the user from MongoDB.
export async function loadUser(req: Request): Promise<UserDoc> {
  const identity = await identify(req);
  const user = await UserModel.findOne({ firebaseUid: identity.uid });
  if (!user) {
    throw new HttpError(403, "NOT_REGISTERED", "Finish registration first (POST /api/v1/users/register)");
  }
  if (user.status === "suspended") throw forbidden("Your account is suspended");
  req.user = user;
  return user;
}

// Logged in with Firebase (but maybe not registered yet). Used only by /users/register.
export const authenticate: RequestHandler = async (req, _res, next) => {
  await identify(req);
  next();
};

// Logged in AND registered (pending/rejected accounts are allowed: they can see their profile).
export const requireUser: RequestHandler = async (req, _res, next) => {
  await loadUser(req);
  next();
};

// Step 3 — "Are you allowed?"  Only ACTIVE accounts with one of these roles.
export function requireRole(...roles: Role[]): RequestHandler {
  return async (req, _res, next) => {
    const user = await loadUser(req);
    if (!roles.includes(user.role as Role)) {
      throw forbidden(`Only ${roles.join(" / ")} accounts can do this`);
    }
    if (user.status !== "active") {
      throw forbidden("Your account is waiting for admin approval");
    }
    next();
  };
}

// Any active account, whatever the role.
export const requireActive: RequestHandler = requireRole("client", "designer", "atelier", "admin");

// Use inside a route after requireUser / requireRole.
export function currentUser(req: Request): UserDoc {
  if (!req.user) throw unauthorized();
  return req.user;
}
