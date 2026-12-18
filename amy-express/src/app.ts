import { contactRouter } from "./modules/contact/contact.routes.js";
import cors from "cors";
import express from "express";
import helmet from "helmet";
import { publicCache } from "./common/public-cache.js";
import { errorHandler, notFoundRoute } from "./common/errors.js";
import { databaseStatus } from "./config/db.js";
import { env } from "./config/env.js";
import { adminRouter } from "./modules/admin/admin.routes.js";
import { appointmentRouter } from "./modules/appointments/appointment.routes.js";
import { cartRouter } from "./modules/cart/cart.routes.js";
import { categoryRouter, productRouter } from "./modules/catalog/catalog.routes.js";
import { designRouter, favoriteRouter } from "./modules/inspiration/inspiration.routes.js";
import { fileRouter } from "./modules/files/file.routes.js";
import { notificationRouter } from "./modules/notifications/notification.routes.js";
import { orderRouter } from "./modules/orders/order.routes.js";
import { reviewRouter } from "./modules/reviews/review.js";
import { projectRouter } from "./modules/studio/studio.routes.js";
import { atelierRouter, designerRouter } from "./modules/users/professional.routes.js";
import { userRouter } from "./modules/users/user.routes.js";

// Builds the Express app (without starting it), so tests can use it too.
export function createApp() {
  const app = express();

  app.use(helmet()); // safe HTTP headers
  app.use(cors({ origin: env.corsOrigins })); // which websites may call us
  app.use(express.json({ limit: "1mb" })); // read JSON bodies
  app.use(publicCache); // instant answers for the public lists

  // A friendly welcome when someone opens http://localhost:8090 in the browser.
  app.get("/", (_req, res) => {
    res.json({
      name: "Amy API",
      message: "Welcome to Amy 👋 Everything lives under /api/v1",
      try: ["/api/v1/health", "/api/v1/products", "/api/v1/categories", "/api/v1/designers"],
    });
  });

  app.get("/api/v1/health", (_req, res) => {
    res.json({
      status: "UP",
      database: databaseStatus(),
      timestamp: new Date().toISOString(),
      message: "Welcome to Amy",
    });
  });

  // Each "module" owns its own URLs.
  app.use("/api/v1/users", userRouter);
  app.use("/api/v1/designers", designerRouter);
  app.use("/api/v1/ateliers", atelierRouter);
  app.use("/api/v1/categories", categoryRouter);
  app.use("/api/v1/products", productRouter);
  app.use("/api/v1/designs", designRouter);
  app.use("/api/v1/favorites", favoriteRouter);
  app.use("/api/v1/cart", cartRouter);
  app.use("/api/v1/orders", orderRouter);
  app.use("/api/v1/projects", projectRouter);
  app.use("/api/v1/appointments", appointmentRouter);
  app.use("/api/v1/reviews", reviewRouter);
  app.use("/api/v1/files", fileRouter);
  app.use("/api/v1/notifications", notificationRouter);
  app.use("/api/v1/admin", adminRouter);
  app.use("/api/v1/contact", contactRouter);

  app.use(notFoundRoute); // unknown URL → 404 JSON
  app.use(errorHandler); // any error → clean JSON answer
  return app;
}
