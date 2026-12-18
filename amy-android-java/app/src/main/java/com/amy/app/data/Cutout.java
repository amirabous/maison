package com.amy.app.data;

import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;

import com.amy.app.data.Models.UploadedFile;
import com.google.android.gms.common.moduleinstall.ModuleInstall;
import com.google.android.gms.common.moduleinstall.ModuleInstallClient;
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation;
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentationResult;
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenter;
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * "Cut out" a piece of furniture from a photo: the background becomes transparent,
 * so the piece sits on the moodboard like a sticker. The phone's version of the website's cutout.ts.
 *
 * It uses Google ML Kit "Subject Segmentation": a free AI model that runs ON THE PHONE (no server, no account, no cost).
 * The first time, Google Play services downloads the model (a few MB); afterwards it stays on the phone.
 *
 * Steps (same as the website): shrink → remove the background → crop the empty border → send the PNG.
 * Every method here is slow: run it inside Work.run(...).
 */
public final class Cutout {
    private Cutout() {}

    /** The finished cut-out, already sent to the API: its link and its size in pixels. */
    public static class Result {
        public final String url;
        public final int width;
        public final int height;

        Result(String url, int width, int height) {
            this.url = url;
            this.width = width;
            this.height = height;
        }
    }

    /** One photo at a time: the AI is heavy for the phone. */
    private static final Object queue = new Object();
    private static SubjectSegmenter segmenter;

    private static synchronized SubjectSegmenter segmenter() {
        if (segmenter == null) {
            segmenter = SubjectSegmentation.getClient(new SubjectSegmenterOptions.Builder().enableForegroundBitmap().build());
        }
        return segmenter;
    }

    /** A photo chosen on the phone. null = the AI found nothing to keep. */
    public static Result fromUri(Context context, Uri uri, String name) throws Exception {
        byte[] bytes;
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            if (in == null) throw new AmyError("This photo could not be read. Try a JPG or PNG.");
            bytes = Uploads.readAll(in);
        }
        return cut(context, Uploads.decode(bytes), name);
    }

    /** A photo already on Amy (a shop piece, or a photo on the board). null = the AI found nothing to keep. */
    public static Result fromUrl(Context context, String url, String name) throws Exception {
        byte[] bytes = null;
        String link = Urls.forPhone(url);
        try (Response res = Net.http().newCall(new Request.Builder().url(link).build()).execute()) {
            if (res.isSuccessful() && res.body() != null) bytes = res.body().bytes();
        } catch (Exception ignored) {
            // the message below
        }
        if (bytes == null) throw new AmyError("This photo could not be downloaded, so its background cannot be removed.");
        return cut(context, Uploads.decode(bytes), name);
    }

    private static Result cut(Context context, Bitmap original, String name) throws Exception {
        synchronized (queue) {
            ready(context);
            // 1. Smaller first: faster, and the result stays under 8 MB.
            Bitmap small = Uploads.shrink(original);
            // 2. The AI keeps only the main subject, on a transparent background.
            SubjectSegmentationResult result;
            try {
                result = Tasks.await(segmenter().process(InputImage.fromBitmap(small, 0)));
            } catch (Exception e) {
                throw new AmyError("The background could not be removed on this phone. Try again in a moment.");
            }
            Bitmap foreground = result.getForegroundBitmap();
            if (foreground == null) return null;
            // 3. Cut away the empty border around the piece.
            Bitmap trimmed = trimTransparent(foreground);
            if (trimmed == null) return null;
            // 4. Send it as a PNG (PNG keeps the transparency).
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            trimmed.compress(Bitmap.CompressFormat.PNG, 100, out);
            byte[] bytes = out.toByteArray();
            if (bytes.length > Uploads.MAX_BYTES) throw new AmyError("The cut-out is bigger than 8 MB.");
            MultipartBody.Part part = MultipartBody.Part.createFormData("file", Uploads.cleanName(name) + "-cutout.png", RequestBody.create(bytes, MediaType.get("image/png")));
            UploadedFile saved = Net.get(Net.api().upload(part));
            return new Result(Urls.forDatabase(saved.url), trimmed.getWidth(), trimmed.getHeight());
        }
    }

    /** The first time: asks Google Play services for the AI model and waits until it is on the phone. */
    private static void ready(Context context) throws AmyError {
        ModuleInstallClient installer = ModuleInstall.getClient(context);
        try {
            if (Tasks.await(installer.areModulesAvailable(segmenter())).areModulesAvailable()) return;
        } catch (Exception ignored) {
            // ask for it below
        }
        try {
            Tasks.await(installer.installModules(ModuleInstallRequest.newBuilder().addApi(segmenter()).build()));
        } catch (Exception e) {
            throw new AmyError("The background tool could not be downloaded. Check that this phone has Google Play and the internet.");
        }
    }

    /** Crops around the pixels that are not see-through. null = nothing left (the AI found no piece). */
    private static Bitmap trimTransparent(Bitmap bitmap) {
        int w = bitmap.getWidth();
        int h = bitmap.getHeight();
        int[] pixels = new int[w * h];
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h);
        int top = h, left = w, right = -1, bottom = -1;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if ((pixels[y * w + x] >>> 24) > 12) {
                    if (x < left) left = x;
                    if (x > right) right = x;
                    if (y < top) top = y;
                    if (y > bottom) bottom = y;
                }
            }
        }
        if (right < 0) return null;
        return Bitmap.createBitmap(bitmap, left, top, right - left + 1, bottom - top + 1);
    }
}
