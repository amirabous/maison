import { mkdir, readFile, rm, writeFile } from "node:fs/promises";
import path from "node:path";
import mongoose, { Types } from "mongoose";

// Files (photos, documents) are stored inside MongoDB with "GridFS":
// it cuts each file into small pieces. Free, and nothing else to set up.

export type FilePurpose = "image" | "verification";

export interface StoredFile {
  id: string;
  name: string;
  contentType: string;
  size: number;
}

type Id = Types.ObjectId | string;
const toId = (id: Id) => new Types.ObjectId(String(id));

function bucket() {
  return new mongoose.mongo.GridFSBucket(mongoose.connection.db!, { bucketName: "files" });
}

export async function saveFile(
  file: { originalname: string; mimetype: string; size: number; buffer: Buffer },
  owner: Types.ObjectId,
  purpose: FilePurpose,
): Promise<StoredFile> {
  // Browsers send file names as UTF-8 but multer reads them as Latin-1 ("OrÃ©a" instead of "Oréa").
  const name = Buffer.from(file.originalname, "latin1").toString("utf8");
  const upload = bucket().openUploadStream(name, {
    metadata: { owner, purpose, contentType: file.mimetype },
  });
  await new Promise<void>((resolve, reject) => {
    upload.once("finish", () => resolve());
    upload.once("error", reject);
    upload.end(file.buffer);
  });
  return { id: String(upload.id), name, contentType: file.mimetype, size: file.size };
}

export async function findFile(id: Id) {
  const [info] = await bucket().find({ _id: toId(id) }).toArray();
  return info ?? null;
}

export function openFile(id: Id) {
  return bucket().openDownloadStream(toId(id));
}

export async function deleteFile(id: Id): Promise<void> {
  forgetImage(id);
  try {
    await bucket().delete(toId(id));
  } catch {
    // already gone
  }
}

/** Deletes every file one person uploaded for this purpose (used when an account is deleted). */
export async function deleteFilesOf(owner: Types.ObjectId, purpose: FilePurpose): Promise<void> {
  const files = await bucket().find({ "metadata.owner": owner, "metadata.purpose": purpose }).toArray();
  await Promise.all(files.map((f) => deleteFile(f._id)));
}

// ── A memory cache for public photos ─────────────────────────────────────────
// Reading a photo from MongoDB Atlas takes 1–5 seconds (several round trips to the cloud).
// Photos never change once uploaded, so the server keeps a copy in memory:
// after the first read, a photo is sent in a few milliseconds.

interface CachedImage {
  buffer: Buffer;
  contentType: string;
  filename: string;
}

const MAX_CACHE_BYTES = 200 * 1024 * 1024; // 200 MB
const imageCache = new Map<string, CachedImage>();
const loading = new Map<string, Promise<CachedImage | null>>();
let cachedBytes = 0;

function remember(id: string, image: CachedImage) {
  if (imageCache.has(id)) return;
  imageCache.set(id, image);
  cachedBytes += image.buffer.length;
  // Too big: forget the oldest photos first.
  for (const [key, old] of imageCache) {
    if (cachedBytes <= MAX_CACHE_BYTES) break;
    imageCache.delete(key);
    cachedBytes -= old.buffer.length;
  }
}

// A copy of each photo is also kept on disk (amy-express/.cache/photos, ignored by git),
// so after a restart photos come from the computer instead of the cloud.
const DISK_DIR = path.resolve(".cache/photos");

async function readFromDisk(id: string): Promise<CachedImage | null> {
  try {
    const [buffer, meta] = await Promise.all([readFile(path.join(DISK_DIR, id)), readFile(path.join(DISK_DIR, `${id}.json`), "utf8")]);
    const { contentType, filename } = JSON.parse(meta) as { contentType: string; filename: string };
    return { buffer, contentType, filename };
  } catch {
    return null;
  }
}

async function saveToDisk(id: string, image: CachedImage) {
  try {
    await mkdir(DISK_DIR, { recursive: true });
    await writeFile(path.join(DISK_DIR, id), image.buffer);
    await writeFile(path.join(DISK_DIR, `${id}.json`), JSON.stringify({ contentType: image.contentType, filename: image.filename }));
  } catch {
    // the disk copy is only a speed-up
  }
}

async function readWhole(id: Types.ObjectId): Promise<Buffer> {
  const parts: Buffer[] = [];
  for await (const part of bucket().openDownloadStream(id)) parts.push(part as Buffer);
  return Buffer.concat(parts);
}

/** A public photo (from memory when possible). null = not found, or not a public photo. */
export function readPublicImage(id: Id): Promise<CachedImage | null> {
  const key = String(id);
  const hit = imageCache.get(key);
  if (hit) return Promise.resolve(hit);
  let pending = loading.get(key);
  if (!pending) {
    pending = (async () => {
      const saved = await readFromDisk(key);
      if (saved) {
        remember(key, saved);
        return saved;
      }
      const info = await findFile(key);
      const meta = (info?.metadata ?? {}) as { purpose?: string; contentType?: string };
      if (!info || meta.purpose === "verification") return null;
      const image = { buffer: await readWhole(info._id), contentType: meta.contentType ?? "application/octet-stream", filename: info.filename };
      remember(key, image);
      void saveToDisk(key, image);
      return image;
    })().finally(() => loading.delete(key));
    loading.set(key, pending);
  }
  return pending;
}

/** Forgets a photo (after it is deleted). */
export function forgetImage(id: Id) {
  void rm(path.join(DISK_DIR, String(id)), { force: true });
  void rm(path.join(DISK_DIR, `${id}.json`), { force: true });
  const old = imageCache.get(String(id));
  if (old) {
    imageCache.delete(String(id));
    cachedBytes -= old.buffer.length;
  }
}

/** Loads every public photo into memory in the background, so the first visitors don't wait. */
export async function warmImageCache(): Promise<void> {
  const files = await bucket().find({ "metadata.purpose": { $ne: "verification" } }, { projection: { _id: 1 } }).sort({ uploadDate: -1 }).toArray();
  const queue = files.map((f) => String(f._id));
  const worker = async () => {
    for (let id = queue.shift(); id; id = queue.shift()) await readPublicImage(id).catch(() => null);
  };
  await Promise.all(Array.from({ length: 6 }, worker));
  console.log(`Photo cache ready: ${imageCache.size} photos, ${(cachedBytes / 1024 / 1024).toFixed(1)} MB`);
}
