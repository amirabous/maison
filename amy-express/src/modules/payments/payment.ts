import { randomUUID } from "node:crypto";
import { Schema, model, Types } from "mongoose";

// ---------------------------------------------------------------- what we store
const paymentSchema = new Schema(
  {
    order: { type: Types.ObjectId, ref: "Order", required: true, index: true },
    user: { type: Types.ObjectId, ref: "User", required: true },
    kind: { type: String, enum: ["charge", "refund"], required: true },
    amountCents: { type: Number, required: true },
    currency: { type: String, required: true },
    provider: { type: String, required: true },
    status: { type: String, enum: ["succeeded", "failed"], required: true },
    providerReference: String,
    failureReason: String,
  },
  { timestamps: true },
);
export const PaymentModel = model("Payment", paymentSchema);

// ---------------------------------------------------------------- the gateway "plug"
// Orders never know HOW money moves. Today: a fake gateway. Later: Stripe, Konnect, Flouci...
// Swapping = one new class that follows this interface.
export interface PaymentGateway {
  name: string;
  charge(amountCents: number, currency: string, options: { simulate?: "success" | "failure" }): Promise<GatewayResult>;
  refund(reference: string, amountCents: number, currency: string): Promise<GatewayResult>;
}
export interface GatewayResult {
  ok: boolean;
  reference?: string;
  failureReason?: string;
}

export class SimulatedPaymentGateway implements PaymentGateway {
  name = "simulated";
  async charge(_amount: number, _currency: string, options: { simulate?: "success" | "failure" }) {
    if (options.simulate === "failure") return { ok: false, failureReason: "Card declined (simulated)" };
    return { ok: true, reference: `sim_${randomUUID()}` };
  }
  async refund(_reference: string) {
    return { ok: true, reference: `sim_refund_${randomUUID()}` };
  }
}

const gateway: PaymentGateway = new SimulatedPaymentGateway();

// ---------------------------------------------------------------- the service orders call
interface Payable {
  _id: Types.ObjectId;
  user: Types.ObjectId;
  totalCents: number;
  currency: string;
}

export async function chargeOrder(order: Payable, simulate?: "success" | "failure") {
  const result = await gateway.charge(order.totalCents, order.currency, { simulate });
  await PaymentModel.create({
    order: order._id,
    user: order.user,
    kind: "charge",
    amountCents: order.totalCents,
    currency: order.currency,
    provider: gateway.name,
    status: result.ok ? "succeeded" : "failed",
    providerReference: result.reference,
    failureReason: result.failureReason,
  });
  return result;
}

export async function refundOrder(order: Payable) {
  const charge = await PaymentModel.findOne({ order: order._id, kind: "charge", status: "succeeded" });
  if (!charge) return { ok: false, failureReason: "No successful payment to refund" };
  const result = await gateway.refund(charge.providerReference!, order.totalCents, order.currency);
  await PaymentModel.create({
    order: order._id,
    user: order.user,
    kind: "refund",
    amountCents: order.totalCents,
    currency: order.currency,
    provider: gateway.name,
    status: result.ok ? "succeeded" : "failed",
    providerReference: result.reference,
    failureReason: result.failureReason,
  });
  return result;
}
