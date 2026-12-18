package com.amy.app.data;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.provider.OpenableColumns;

import androidx.core.content.FileProvider;

import com.amy.app.BuildConfig;
import com.amy.app.data.Models.UploadedFile;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Arrays;

import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/** Sending photos and documents chosen on the phone to the API (same rules as the website: 8 MB). Run in the background. */
public final class Uploads {
    private Uploads() {}

    public static final int MAX_BYTES = 8 * 1024 * 1024;
    public static final String[] IMAGE_TYPES = {"image/jpeg", "image/png", "image/webp"};
    public static final String[] DOCUMENT_TYPES = {"application/pdf", "image/jpeg", "image/png", "image/webp"};

    /** Longest side after shrinking (the website's cutout.ts uses the same number). */
    public static final int MAX_SIDE = 1600;

    /** A photo that was sent: its link and its size in pixels (to give it the right shape on a board). */
    public static class SentPhoto {
        public final String url;
        public final int width;
        public final int height;

        public SentPhoto(String url, int width, int height) {
            this.url = url;
            this.width = width;
            this.height = height;
        }
    }

    public static byte[] readAll(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[16 * 1024];
        int n;
        while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
        return out.toByteArray();
    }

    /** Reads the chosen file into the "file" field of a form, like <input type="file">. */
    public static MultipartBody.Part part(Context context, Uri uri, String[] allowed) throws Exception {
        String type = context.getContentResolver().getType(uri);
        if (type == null) type = "application/octet-stream";
        if (!Arrays.asList(allowed).contains(type)) {
            throw new AmyError(Arrays.asList(allowed).contains("application/pdf") ? "Choose a PDF or a photo (JPG, PNG, WEBP)." : "Choose a JPG, PNG or WEBP photo.");
        }
        String name = "file";
        try (Cursor c = context.getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst() && c.getString(0) != null) name = c.getString(0);
        }
        byte[] bytes;
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            if (in == null) throw new AmyError("This file could not be read.");
            bytes = readAll(in);
        }
        if (bytes.length > MAX_BYTES) throw new AmyError("The file is bigger than 8 MB.");
        return MultipartBody.Part.createFormData("file", name, RequestBody.create(bytes, MediaType.get(type)));
    }

    /** Uploads a photo and answers the link to save (in the same form the website saves it). */
    public static String image(Context context, Uri uri) throws Exception {
        UploadedFile saved = Net.get(Net.api().upload(part(context, uri, IMAGE_TYPES)));
        return Urls.forDatabase(saved.url);
    }

    /** Opens a chosen photo, already a little smaller when it is very big (it is shrunk again after). */
    public static Bitmap decode(byte[] bytes) throws AmyError {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw new AmyError("This photo could not be read. Try a JPG or PNG.");
        int sample = 1;
        while (Math.max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
        if (bitmap == null) throw new AmyError("This photo could not be read. Try a JPG or PNG.");
        return bitmap;
    }

    /** At most 1600 px on its longest side. */
    public static Bitmap shrink(Bitmap bitmap) {
        double scale = Math.min(1.0, (double) MAX_SIDE / Math.max(bitmap.getWidth(), bitmap.getHeight()));
        if (scale >= 1.0) return bitmap;
        return Bitmap.createScaledBitmap(bitmap, (int) (bitmap.getWidth() * scale), (int) (bitmap.getHeight() * scale), true);
    }

    public static String cleanName(String name) {
        String clean = (name == null ? "" : name).replaceAll("[^A-Za-z0-9._-]", "_");
        if (clean.length() > 80) clean = clean.substring(0, 80);
        return clean.isEmpty() ? "photo" : clean;
    }

    /**
     * Makes a big phone photo smaller (longest side 1600 px, JPEG) and sends it, like the website's shrink().
     * Phone photos are often 10–20 MB, which is more than the API accepts (8 MB): after this they are a few hundred KB.
     */
    public static SentPhoto shrunkPhoto(Context context, Uri uri, String name) throws Exception {
        String type = context.getContentResolver().getType(uri);
        if (type == null || !Arrays.asList(IMAGE_TYPES).contains(type)) throw new AmyError("Choose a JPG, PNG or WEBP photo.");
        byte[] original;
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            if (in == null) throw new AmyError("This photo could not be read. Try a JPG or PNG.");
            original = readAll(in);
        }
        Bitmap bitmap = shrink(decode(original));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out);
        byte[] bytes = out.toByteArray();
        if (bytes.length > MAX_BYTES) throw new AmyError("The photo is bigger than 8 MB.");
        MultipartBody.Part part = MultipartBody.Part.createFormData("file", cleanName(name) + ".jpg", RequestBody.create(bytes, MediaType.get("image/jpeg")));
        UploadedFile saved = Net.get(Net.api().upload(part));
        return new SentPhoto(Urls.forDatabase(saved.url), bitmap.getWidth(), bitmap.getHeight());
    }

    /** Downloads a private document (with the sign-in token) and opens it in a viewer app. Run in the background. */
    public static void openPrivate(Context context, String fileId, String name) throws Exception {
        Request request = new Request.Builder().url(BuildConfig.API_URL + "files/" + fileId).build();
        File file;
        try (Response res = Net.http().newCall(request).execute()) {
            if (!res.isSuccessful() || res.body() == null) throw new AmyError("This document could not be opened.");
            File dir = new File(context.getCacheDir(), "documents");
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
            file = new File(dir, name.replaceAll("[^A-Za-z0-9._-]", "_"));
            try (FileOutputStream out = new FileOutputStream(file)) {
                out.write(res.body().bytes());
            }
        }
        Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".files", file);
        String type = context.getContentResolver().getType(uri);
        Intent intent = new Intent(Intent.ACTION_VIEW).setDataAndType(uri, type == null ? "*/*" : type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            context.startActivity(Intent.createChooser(intent, name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (ActivityNotFoundException e) {
            throw new AmyError("No app on this phone can open this file.");
        }
    }
}
