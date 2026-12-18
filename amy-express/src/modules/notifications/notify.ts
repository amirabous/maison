import { cert, getApps, initializeApp } from "firebase-admin/app";
import { getMessaging } from "firebase-admin/messaging";
import { readFileSync } from "node:fs";
import type { Types } from "mongoose";
import { writeNotification } from "../../common/ai.js";
import { sendEmail } from "../../common/mailer.js";
import { UserModel } from "../users/user.model.js";
import { NotificationModel } from "./notification.model.js";

// How someone hears about something:
// 1. a message in their bell on the website (always, saved in MongoDB)
// 2. a push notification on their phone (when the Firebase service-account key is set)
// 3. an email (only for important things, when SMTP is set in .env)
// The text can be written by Gemini (when GEMINI_API_KEY is set) from the facts of the event.

export interface Notice {
  /** Ready-made texts, used as they are or when the AI is not available. */
  title: string;
  body: string;
  /** Where clicking the notification goes on the website, e.g. "/orders". */
  link?: string;
  /** Facts the AI may use to write a nicer text. Leave empty to use title/body as they are. */
  facts?: string;
  /** Also send an email. */
  email?: boolean;
  /** Extra data for the phone app. */
  data?: Record<string, string>;
}

let messagingReady: boolean | null = null;

function setupMessaging(): boolean {
  if (messagingReady !== null) return messagingReady;
  const file = process.env.FIREBASE_SERVICE_ACCOUNT_FILE;
  if (!file) return (messagingReady = false);
  try {
    const key = JSON.parse(readFileSync(file, "utf8"));
    if (!getApps().some((app) => app.name === "messaging")) {
      initializeApp({ credential: cert(key), projectId: key.project_id }, "messaging");
    }
    messagingReady = true;
  } catch (error) {
    console.error("Push notifications disabled:", (error as Error).message);
    messagingReady = false;
  }
  return messagingReady;
}

async function push(user: { _id: Types.ObjectId; fcmTokens: string[] }, title: string, body: string, data: Record<string, string>) {
  if (!user.fcmTokens.length || !setupMessaging()) return;
  const app = getApps().find((a) => a.name === "messaging")!;
  const result = await getMessaging(app).sendEachForMulticast({ tokens: user.fcmTokens, notification: { title, body }, data });
  // Forget phone ids that Firebase says are no longer valid.
  const dead = result.responses.map((r, i) => (r.success ? null : user.fcmTokens[i])).filter((t): t is string => t !== null);
  if (dead.length) await UserModel.updateOne({ _id: user._id }, { $pull: { fcmTokens: { $in: dead } } });
}

export async function notifyUser(userId: Types.ObjectId | string, notice: Notice): Promise<void> {
  try {
    const user = await UserModel.findById(userId, "fcmTokens email name");
    if (!user) return;
    const { title, body } = notice.facts
      ? await writeNotification(`Recipient: ${user.name}\n${notice.facts}`, { title: notice.title, body: notice.body })
      : notice;

    await NotificationModel.create({ user: user._id, title, body, link: notice.link });
    if (process.env.NODE_ENV !== "test") console.log(`[notification → ${user.name}] ${title}: ${body}`);
    if (notice.email) await sendEmail(user.email, title, body, notice.link);
    await push(user, title, body, { ...(notice.data ?? {}), ...(notice.link ? { link: notice.link } : {}) });
  } catch (error) {
    // A failed notification must never break the real action (order, booking...).
    console.error("Notification failed:", (error as Error).message);
  }
}

/** Tells every admin (e.g. "a new application is waiting"). */
export async function notifyAdmins(notice: Notice): Promise<void> {
  const admins = await UserModel.find({ role: "admin", status: "active" }, "_id");
  await Promise.all(admins.map((a) => notifyUser(a._id, notice)));
}

/**
 * The exact words the admin wrote to an applicant (approve / reject / ask for more).
 * Sent as written — the AI already helped draft it in the admin page — plus an email.
 */
export async function sendAdminMessage(userId: Types.ObjectId, title: string, message: string, link: string): Promise<void> {
  await notifyUser(userId, { title, body: message.slice(0, 1000), link, email: true });
}
