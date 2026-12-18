import { Router, type Request } from "express";
import multer from "multer";
import { z } from "zod";
import { currentUser, loadUser, requireActive, requireUser } from "../../common/auth.js";
import { badRequest, forbidden, notFound } from "../../common/errors.js";
import { objectId } from "../../common/validation.js";
import { deleteFile, findFile, openFile, readPublicImage, saveFile } from "./file.storage.js";

export const fileRouter = Router();

export const IMAGE_TYPES = ["image/jpeg", "image/png", "image/webp"];
export const DOCUMENT_TYPES = [...IMAGE_TYPES, "application/pdf"];
const MAX_SIZE = 8 * 1024 * 1024; // 8 MB

// Reads one file called "file" from a multipart form, kept in memory (max 8 MB).
export const oneFile = multer({ storage: multer.memoryStorage(), limits: { fileSize: MAX_SIZE, files: 1 } }).single("file");

/** Checks the uploaded file is there and of an allowed type. */
export function uploadedFile(req: Request, allowed: string[]) {
  if (!req.file) throw badRequest('Send the file in a form field called "file"');
  if (!allowed.includes(req.file.mimetype)) {
    throw badRequest(`This kind of file is not accepted (${allowed.map((t) => t.split("/")[1]).join(", ")} only)`);
  }
  return req.file;
}

// POST /api/v1/files   (form: file)   — a photo for a piece, a look, a portfolio... (active accounts)
// Answers { id, url, name, contentType, size }. Put the url in imageUrls.
fileRouter.post("/", requireActive, oneFile, async (req, res) => {
  const file = uploadedFile(req, IMAGE_TYPES);
  const saved = await saveFile(file, currentUser(req)._id, "image");
  res.status(201).json({ ...saved, url: `${req.protocol}://${req.get("host")}/api/v1/files/${saved.id}` });
});

// GET /api/v1/files/:id   — photos are public; verification documents only for their owner and admins.
fileRouter.get("/:id", async (req, res) => {
  const id = objectId.parse(req.params.id);
  // Photos: straight from the memory cache (fast). Documents: below, with their permission check.
  const image = await readPublicImage(id);
  if (image) {
    res.setHeader("Cache-Control", "public, max-age=31536000, immutable");
    res.setHeader("Content-Type", image.contentType);
    res.setHeader("Cross-Origin-Resource-Policy", "cross-origin");
    res.setHeader("X-Content-Type-Options", "nosniff");
    res.setHeader("Content-Disposition", `inline; filename="${encodeURIComponent(image.filename)}"`);
    res.send(image.buffer);
    return;
  }
  const info = await findFile(id);
  if (!info) throw notFound("File");
  const meta = (info.metadata ?? {}) as { owner?: unknown; purpose?: string; contentType?: string };
  if (meta.purpose === "verification") {
    const user = await loadUser(req);
    if (user.role !== "admin" && String(user._id) !== String(meta.owner)) throw notFound("File");
    res.setHeader("Cache-Control", "private, no-store");
  } else {
    res.setHeader("Cache-Control", "public, max-age=31536000, immutable");
  }
  res.setHeader("Content-Type", meta.contentType ?? "application/octet-stream");
  res.setHeader("Content-Length", String(info.length));
  res.setHeader("Cross-Origin-Resource-Policy", "cross-origin"); // let the website show it
  res.setHeader("X-Content-Type-Options", "nosniff");
  res.setHeader("Content-Disposition", `inline; filename="${encodeURIComponent(info.filename)}"`);
  openFile(id).on("error", () => res.end()).pipe(res);
});

// DELETE /api/v1/files/:id   — your own photo
fileRouter.delete("/:id", requireUser, async (req, res) => {
  const id = objectId.parse(req.params.id);
  const info = await findFile(id);
  if (!info) throw notFound("File");
  const meta = (info.metadata ?? {}) as { owner?: unknown; purpose?: string };
  const user = currentUser(req);
  if (String(meta.owner) !== String(user._id) && user.role !== "admin") throw forbidden();
  if (meta.purpose === "verification") throw badRequest("Remove documents from your application page");
  await deleteFile(id);
  res.status(204).end();
});

export const fileKind = z.enum(["id", "business", "work", "other"]);
