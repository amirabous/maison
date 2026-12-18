// All settings come from the .env file (loaded by `--env-file=../.env`).
// This file reads them once, so the rest of the code never touches process.env directly.

function list(value: string | undefined): string[] {
  return (value ?? "")
    .split(",")
    .map((item) => item.trim().toLowerCase())
    .filter(Boolean);
}

export const env = {
  port: Number(process.env.PORT ?? 8090),
  mongoUri: process.env.MONGODB_URI ?? "",
  mongoDbName: process.env.MONGODB_DB ?? "amy",
  firebaseProjectId: process.env.FIREBASE_PROJECT_ID ?? "maison-8a11f",
  // People whose email is in this list become ADMIN when they register.
  adminEmails: list(process.env.ADMIN_EMAILS),
  // Currency used for all prices (ISO code).
  currency: (process.env.CURRENCY ?? "TND").toUpperCase(),
  // The Angular site that is allowed to call the API from the browser.
  corsOrigins: list(process.env.CORS_ORIGINS ?? "http://localhost:4200"),
  // The website address, used for links inside emails.
  appUrl: (process.env.APP_URL ?? "http://localhost:4200").replace(/\/$/, ""),

  // Emails (optional). Without SMTP_HOST, emails are only printed in the terminal.
  // With Gmail: SMTP_HOST=smtp.gmail.com, SMTP_PORT=465, SMTP_USER=your address, SMTP_PASS=an "app password".
  smtp: {
    host: process.env.SMTP_HOST ?? "",
    port: Number(process.env.SMTP_PORT ?? 465),
    user: process.env.SMTP_USER ?? "",
    pass: process.env.SMTP_PASS ?? "",
    from: process.env.MAIL_FROM ?? process.env.SMTP_USER ?? "Amy <no-reply@amy.local>",
  },

  // Google Gemini (optional, free key from https://aistudio.google.com/apikey).
  // Without it, Amy uses ready-made texts instead of AI-written ones.
  gemini: {
    apiKey: process.env.GEMINI_API_KEY ?? "",
    model: process.env.GEMINI_MODEL ?? "gemini-flash-lite-latest",
  },
};
