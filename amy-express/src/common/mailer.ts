import nodemailer, { type Transporter } from "nodemailer";
import { env } from "../config/env.js";

// Sends emails through any SMTP server (Gmail works, for free, with an "app password").
// Without SMTP settings in .env the email is printed in the terminal instead, so nothing breaks.

let transporter: Transporter | null | undefined;

function getTransporter(): Transporter | null {
  if (transporter !== undefined) return transporter;
  const { host, port, user, pass } = env.smtp;
  transporter = host
    ? nodemailer.createTransport({ host, port, secure: port === 465, auth: user ? { user, pass } : undefined })
    : null;
  return transporter;
}

const escapeHtml = (text: string) =>
  text.replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[c]!);

/** A simple Amy-styled email: a title, a paragraph and a button. */
export async function sendEmail(to: string, subject: string, text: string, link?: string): Promise<void> {
  if (process.env.NODE_ENV === "test") return;
  const url = link ? `${env.appUrl}${link}` : env.appUrl;
  const mailer = getTransporter();
  if (!mailer) {
    console.log(`[email → ${to}] ${subject}\n${text}\n${url}`);
    return;
  }
  const html = `
    <div style="background:#ece8e1;padding:40px 16px;font-family:Helvetica,Arial,sans-serif;color:#14120f">
      <div style="max-width:520px;margin:0 auto;background:#f6f3ee;padding:40px">
        <p style="letter-spacing:.4em;font-size:12px;margin:0 0 32px">AMY</p>
        <h1 style="font-family:Georgia,serif;font-weight:400;font-size:30px;margin:0 0 20px">${escapeHtml(subject)}</h1>
        <p style="font-size:15px;line-height:1.7;white-space:pre-line;margin:0 0 32px">${escapeHtml(text)}</p>
        <a href="${url}" style="display:inline-block;background:#14120f;color:#ece8e1;padding:16px 28px;text-decoration:none;font-size:11px;letter-spacing:.3em;text-transform:uppercase">Open Amy</a>
      </div>
    </div>`;
  try {
    await mailer.sendMail({ from: env.smtp.from, to, subject, text: `${text}\n\n${url}`, html });
  } catch (error) {
    // A failed email must never break the real action.
    console.error("Email failed:", (error as Error).message);
  }
}
