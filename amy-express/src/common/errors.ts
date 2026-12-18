import type { ErrorRequestHandler, RequestHandler } from "express";
import mongoose from "mongoose";
import { ZodError } from "zod";

// Throw one of these anywhere in a route; the error handler turns it into JSON.
export class HttpError extends Error {
  constructor(
    public status: number,
    public code: string,
    message: string,
    public details?: unknown,
  ) {
    super(message);
  }
}

export const badRequest = (message: string, details?: unknown) =>
  new HttpError(400, "BAD_REQUEST", message, details);
export const unauthorized = (message = "You must be logged in") =>
  new HttpError(401, "UNAUTHORIZED", message);
export const forbidden = (message = "You are not allowed to do this") =>
  new HttpError(403, "FORBIDDEN", message);
export const notFound = (what = "Resource") => new HttpError(404, "NOT_FOUND", `${what} not found`);
export const conflict = (message: string) => new HttpError(409, "CONFLICT", message);

export const notFoundRoute: RequestHandler = (req, _res, next) => {
  next(new HttpError(404, "NOT_FOUND", `No route for ${req.method} ${req.path}`));
};

// Every error answer has the same shape: { error: { status, code, message, details? } }
export const errorHandler: ErrorRequestHandler = (err, _req, res, _next) => {
  let error: HttpError;
  if (err instanceof HttpError) {
    error = err;
  } else if (err instanceof ZodError) {
    error = badRequest(
      "Some fields are invalid",
      err.issues.map((issue) => ({ field: issue.path.join("."), message: issue.message })),
    );
  } else if (err instanceof mongoose.Error.CastError) {
    error = notFound();
  } else if ((err as { code?: number }).code === 11000) {
    error = conflict("This already exists");
  } else if ((err as { name?: string }).name === "MulterError") {
    const code = (err as { code?: string }).code;
    error = badRequest(code === "LIMIT_FILE_SIZE" ? "The file is bigger than 8 MB" : "The file could not be read");
  } else if ((err as { type?: string }).type === "entity.parse.failed") {
    error = badRequest("The request body is not valid JSON");
  } else {
    console.error(err);
    error = new HttpError(500, "INTERNAL_ERROR", "Something went wrong on the server");
  }
  res.status(error.status).json({
    error: { status: error.status, code: error.code, message: error.message, details: error.details },
  });
};
