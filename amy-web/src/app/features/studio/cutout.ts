// "Cut out" a piece of furniture from a photo: the background becomes transparent,
// so the piece sits on the moodboard like a sticker.
//
// It uses @imgly/background-removal: a free AI model that runs INSIDE the browser
// (no server, no account, no cost). The first time, the browser downloads the model
// (some tens of MB from img.ly's servers); afterwards it is kept in the browser cache.
// Licence: AGPL-3.0 — fine for a school project; a paid licence is needed to sell a closed app with it.

export type CutoutStep = 'preparing' | 'downloading' | 'cutting' | 'sending';

/** Photos are made smaller first (longest side 1600 px): faster, and the result stays under 8 MB. */
const MAX_SIDE = 1600;

async function loadBitmap(blob: Blob): Promise<ImageBitmap> {
  try {
    return await createImageBitmap(blob);
  } catch {
    throw new Error('This photo could not be read. Try a JPG or PNG.');
  }
}

/**
 * Shrinks a big photo (keeps small ones as they are).
 * PNG by default (keeps transparency for cut-outs); room photos use 'image/jpeg', which is much lighter.
 */
export async function shrink(file: Blob, type: 'image/png' | 'image/jpeg' = 'image/png'): Promise<Blob> {
  const bitmap = await loadBitmap(file);
  const scale = Math.min(1, MAX_SIDE / Math.max(bitmap.width, bitmap.height));
  if (scale === 1 && file.type === type) return file;
  const canvas = new OffscreenCanvas(Math.round(bitmap.width * scale), Math.round(bitmap.height * scale));
  canvas.getContext('2d')!.drawImage(bitmap, 0, 0, canvas.width, canvas.height);
  return canvas.convertToBlob({ type, quality: 0.88 });
}

/** Removes the background with the AI model. `onProgress` gets the step and a number from 0 to 1. */
export async function removeBackgroundFrom(image: Blob, onProgress: (step: CutoutStep, part: number) => void): Promise<Blob> {
  const { removeBackground } = await import('@imgly/background-removal'); // loaded only when needed
  return removeBackground(image, {
    model: 'isnet_fp16',
    output: { format: 'image/png' },
    progress: (key, current, total) => onProgress(key.startsWith('fetch') ? 'downloading' : 'cutting', total ? current / total : 0),
  });
}

/**
 * Cuts away the empty transparent border around the piece, so the sticker is exactly as big as the piece.
 * Returns the picture and its size (to give the board item the right shape).
 */
export async function trimTransparent(png: Blob): Promise<{ blob: Blob; width: number; height: number; empty: boolean }> {
  const bitmap = await loadBitmap(png);
  const { width, height } = bitmap;
  const canvas = new OffscreenCanvas(width, height);
  const ctx = canvas.getContext('2d')!;
  ctx.drawImage(bitmap, 0, 0);
  const pixels = ctx.getImageData(0, 0, width, height).data;
  let top = height, left = width, right = -1, bottom = -1;
  for (let y = 0; y < height; y++) {
    for (let x = 0; x < width; x++) {
      if (pixels[(y * width + x) * 4 + 3] > 12) {
        if (x < left) left = x;
        if (x > right) right = x;
        if (y < top) top = y;
        if (y > bottom) bottom = y;
      }
    }
  }
  if (right < 0) return { blob: png, width, height, empty: true }; // the AI found nothing to keep
  const w = right - left + 1;
  const h = bottom - top + 1;
  const out = new OffscreenCanvas(w, h);
  out.getContext('2d')!.drawImage(canvas, left, top, w, h, 0, 0, w, h);
  return { blob: await out.convertToBlob({ type: 'image/png' }), width: w, height: h, empty: false };
}

/** The size of a picture, to keep its shape on the board. */
export async function sizeOf(blob: Blob): Promise<{ width: number; height: number }> {
  const bitmap = await loadBitmap(blob);
  return { width: bitmap.width, height: bitmap.height };
}

/** The finished cut-out: a transparent PNG cropped around the piece. null = the AI found nothing to keep. */
export interface Cutout {
  blob: Blob;
  width: number;
  height: number;
}

let queue: Promise<unknown> = Promise.resolve();

/**
 * Shrink → remove the background → crop. Runs one photo at a time (the AI is heavy for the computer).
 */
export function cutOut(image: Blob, onProgress: (step: CutoutStep, part: number) => void = () => undefined): Promise<Cutout | null> {
  const job = queue.then(async () => {
    onProgress('preparing', 0);
    const small = await shrink(image);
    const png = await removeBackgroundFrom(small, onProgress);
    const trimmed = await trimTransparent(png);
    return trimmed.empty ? null : { blob: trimmed.blob, width: trimmed.width, height: trimmed.height };
  });
  queue = job.catch(() => undefined);
  return job;
}

/** Downloads a photo shown on the site (e.g. a piece from the shop) so it can be cut out. */
export async function download(url: string): Promise<Blob> {
  const response = await fetch(url).catch(() => null);
  if (!response?.ok) throw new Error('This photo could not be downloaded, so its background cannot be removed.');
  return response.blob();
}
