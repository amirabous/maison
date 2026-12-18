import { Router } from "express";
import { z } from "zod";
import { currentUser, requireActive, requireRole } from "../../common/auth.js";
import { badRequest, notFound } from "../../common/errors.js";
import { objectId, paged, pageQuery } from "../../common/validation.js";
import { notifyUser } from "../notifications/notify.js";
import { ProjectModel } from "../studio/project.model.js";
import { UserModel } from "../users/user.model.js";
import { APPOINTMENT_STATUSES, AppointmentModel } from "./appointment.model.js";

export const appointmentRouter = Router();


/** "Thursday, 17 December 2026 at 15:30 (Tunis time)": Amy's users are in Tunisia (GMT+1). */
function tunisTime(date: Date): string {
  const opts = { timeZone: "Africa/Tunis" } as const;
  const day = date.toLocaleDateString("en-GB", { ...opts, weekday: "long", day: "numeric", month: "long", year: "numeric" });
  const time = date.toLocaleTimeString("en-GB", { ...opts, hour: "2-digit", minute: "2-digit" });
  return `${day} at ${time} (Tunis time)`;
}

const requestInput = z.object({
  designer: objectId,
  project: objectId.optional(),
  startsAt: z.coerce.date().refine((d) => d.getTime() > Date.now(), "Choose a date in the future"),
  durationMinutes: z.number().int().min(15).max(480).default(60),
  mode: z.enum(["in_person", "video"]).default("video"),
  message: z.string().max(2000).default(""),
});

// POST /api/v1/appointments   — a client asks a designer for a meeting
appointmentRouter.post("/", requireRole("client"), async (req, res) => {
  const client = currentUser(req);
  const input = requestInput.parse(req.body);
  if (!(await UserModel.exists({ _id: input.designer, role: "designer", status: "active" }))) {
    throw notFound("Designer");
  }
  if (input.project && !(await ProjectModel.exists({ _id: input.project, owner: client._id }))) {
    throw notFound("Project");
  }
  const appointment = await AppointmentModel.create({ ...input, client: client._id });
  void notifyUser(input.designer, {
    title: "New consultation request",
    body: `${client.name} would like to meet you.`,
    link: "/designer/requests",
    facts: `A client, ${client.name}, asked the recipient (an interior designer) for a ${input.mode === "video" ? "video" : "home"} consultation on ${tunisTime(appointment.startsAt)}.`,
    data: { appointmentId: appointment.id },
  });
  res.status(201).json(appointment);
});

// GET /api/v1/appointments   — mine (as client or as designer)
appointmentRouter.get("/", requireActive, async (req, res) => {
  const user = currentUser(req);
  const { page, limit, status } = pageQuery.extend({ status: z.enum(APPOINTMENT_STATUSES).optional() }).parse(req.query);
  const filter = {
    ...(user.role === "designer" ? { designer: user._id } : { client: user._id }),
    ...(status && { status }),
  };
  const [items, total] = await Promise.all([
    AppointmentModel.find(filter)
      .sort({ startsAt: 1 })
      .skip((page - 1) * limit)
      .limit(limit)
      .populate("client", "name avatarUrl")
      .populate("designer", "name avatarUrl designerProfile.city")
      .populate("project", "name room"),
    AppointmentModel.countDocuments(filter),
  ]);
  res.json(paged(items, total, page, limit));
});

// Which status changes are allowed, and who may make them.
const TRANSITIONS = {
  accept: { from: ["requested"], to: "accepted", by: "designer" },
  decline: { from: ["requested"], to: "declined", by: "designer" },
  complete: { from: ["accepted"], to: "completed", by: "designer" },
  cancel: { from: ["requested", "accepted"], to: "cancelled", by: "client" },
} as const;

// POST /api/v1/appointments/:id/accept | decline | complete | cancel
appointmentRouter.post("/:id/:action", requireActive, async (req, res) => {
  const action = z.enum(["accept", "decline", "complete", "cancel"]).parse(req.params.action);
  const rule = TRANSITIONS[action];
  const user = currentUser(req);
  const { note } = z.object({ note: z.string().max(1000).optional() }).parse(req.body ?? {});

  const appointment = await AppointmentModel.findOne({
    _id: objectId.parse(req.params.id),
    [rule.by]: user._id, // only the designer (or the client) of THIS appointment
  });
  if (!appointment) throw notFound("Appointment");
  if (!(rule.from as readonly string[]).includes(appointment.status)) {
    throw badRequest(`Cannot ${action} an appointment that is "${appointment.status}"`);
  }
  appointment.status = rule.to;
  if (note && rule.by === "designer") appointment.designerNote = note;
  await appointment.save();

  const other = rule.by === "designer" ? appointment.client : appointment.designer;
  const word = { accepted: "accepted", declined: "declined", completed: "marked as completed", cancelled: "cancelled" }[rule.to as string] ?? rule.to;
  void notifyUser(other, {
    title: "Consultation update",
    body: `${user.name} ${word} your consultation of ${tunisTime(appointment.startsAt)}.`,
    link: rule.by === "designer" ? "/appointments" : "/designer/requests",
    facts: `${user.name} (the ${rule.by}) ${word} the consultation planned on ${tunisTime(appointment.startsAt)}.${note && rule.by === "designer" ? ` Their note: ${note}` : ""}${rule.to === "completed" ? " The client can now leave a review." : ""}`,
    data: { appointmentId: appointment.id },
  });
  res.json(appointment);
});
