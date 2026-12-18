import { Schema, model, Types, type InferSchemaType } from "mongoose";

// requested → accepted → completed
//          ↘ declined      ↘ cancelled (by the client, before it happens)
export const APPOINTMENT_STATUSES = ["requested", "accepted", "declined", "cancelled", "completed"] as const;

const appointmentSchema = new Schema(
  {
    client: { type: Types.ObjectId, ref: "User", required: true, index: true },
    designer: { type: Types.ObjectId, ref: "User", required: true, index: true },
    // Optional: the client's project. An accepted designer can then READ it.
    project: { type: Types.ObjectId, ref: "Project" },
    startsAt: { type: Date, required: true },
    durationMinutes: { type: Number, default: 60 },
    mode: { type: String, enum: ["in_person", "video"], default: "video" },
    message: { type: String, default: "" },
    status: { type: String, enum: APPOINTMENT_STATUSES, default: "requested", index: true },
    designerNote: String,
  },
  { timestamps: true },
);

export type Appointment = InferSchemaType<typeof appointmentSchema>;
export const AppointmentModel = model("Appointment", appointmentSchema);
