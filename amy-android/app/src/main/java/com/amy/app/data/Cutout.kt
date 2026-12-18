package com.amy.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * "Cut out" a piece of furniture from a photo: the background becomes transparent,
 * so the piece sits on the moodboard like a sticker. The phone's version of the website's cutout.ts.
 *
 * It uses Google ML Kit "Subject Segmentation": a free AI model that runs ON THE PHONE (no server, no account, no cost).
 * The first time, Google Play services downloads the model (a few MB); afterwards it stays on the phone.
 *
 * Steps (same as the website): shrink → remove the background → crop the empty border → send the PNG.
 */
object Cutout {
    /** The finished cut-out, already sent to the API: its link and its size in pixels. */
    data class Result(val url: String, val width: Int, val height: Int)

    /** Longest side before cutting (the website uses the same number). */
    private const val MAX_SIDE = 1600

    /** One photo at a time: the AI is heavy for the phone. */
    private val queue = Mutex()

    private val segmenter by lazy {
        SubjectSegmentation.getClient(SubjectSegmenterOptions.Builder().enableForegroundBitmap().build())
    }

    /** A photo chosen on the phone. null = the AI found nothing to keep. */
    suspend fun fromUri(context: Context, uri: Uri, name: String): Result? {
        val bitmap = withContext(Dispatchers.IO) {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        } ?: throw AmyError("This photo could not be read. Try a JPG or PNG.")
        return cut(context, decode(bitmap), name)
    }

    /** A photo already on Amy (a shop piece, or a photo on the board). null = the AI found nothing to keep. */
    suspend fun fromUrl(context: Context, url: String, name: String): Result? {
        val bytes = withContext(Dispatchers.IO) {
            val link = Urls.forPhone(url) ?: url
            runCatching {
                Network.http.newCall(Request.Builder().url(link).build()).execute().use { res ->
                    if (res.isSuccessful) res.body?.bytes() else null
                }
            }.getOrNull()
        } ?: throw AmyError("This photo could not be downloaded, so its background cannot be removed.")
        return cut(context, decode(bytes), name)
    }

    private suspend fun cut(context: Context, original: Bitmap, name: String): Result? = queue.withLock {
        ready(context)
        // 1. Smaller first: faster, and the result stays under 8 MB.
        val small = withContext(Dispatchers.Default) { shrink(original) }
        // 2. The AI keeps only the main subject, on a transparent background.
        val result = try {
            segmenter.process(InputImage.fromBitmap(small, 0)).await()
        } catch (e: Exception) {
            throw AmyError("The background could not be removed on this phone. Try again in a moment.")
        }
        val foreground = result.foregroundBitmap ?: return@withLock null
        // 3. Cut away the empty border around the piece.
        val trimmed = withContext(Dispatchers.Default) { trimTransparent(foreground) } ?: return@withLock null
        // 4. Send it as a PNG (PNG keeps the transparency).
        val bytes = withContext(Dispatchers.Default) {
            java.io.ByteArrayOutputStream().also { trimmed.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        }
        if (bytes.size > Uploads.MAX_BYTES) throw AmyError("The cut-out is bigger than 8 MB.")
        val clean = name.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80).ifBlank { "photo" }
        val part = MultipartBody.Part.createFormData("file", "$clean-cutout.png", bytes.toRequestBody("image/png".toMediaType()))
        val saved = Network.api.upload(part)
        Result(Urls.forDatabase(saved.url), trimmed.width, trimmed.height)
    }

    /** The first time: asks Google Play services for the AI model and waits until it is on the phone. */
    private suspend fun ready(context: Context) {
        val installer = ModuleInstall.getClient(context)
        val available = runCatching { installer.areModulesAvailable(segmenter).await().areModulesAvailable() }.getOrDefault(false)
        if (available) return
        try {
            installer.installModules(ModuleInstallRequest.newBuilder().addApi(segmenter).build()).await()
        } catch (e: Exception) {
            throw AmyError("The background tool could not be downloaded. Check that this phone has Google Play and the internet.")
        }
    }

    private suspend fun decode(bytes: ByteArray): Bitmap = withContext(Dispatchers.Default) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw AmyError("This photo could not be read. Try a JPG or PNG.")
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }) ?: throw AmyError("This photo could not be read. Try a JPG or PNG.")
    }

    private fun shrink(bitmap: Bitmap): Bitmap {
        val scale = minOf(1.0, MAX_SIDE.toDouble() / maxOf(bitmap.width, bitmap.height))
        return if (scale < 1.0) Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt(), (bitmap.height * scale).toInt(), true) else bitmap
    }

    /** Crops around the pixels that are not see-through. null = nothing left (the AI found no piece). */
    private fun trimTransparent(bitmap: Bitmap): Bitmap? {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        var top = h; var left = w; var right = -1; var bottom = -1
        for (y in 0 until h) {
            for (x in 0 until w) {
                if ((pixels[y * w + x] ushr 24) > 12) {
                    if (x < left) left = x
                    if (x > right) right = x
                    if (y < top) top = y
                    if (y > bottom) bottom = y
                }
            }
        }
        if (right < 0) return null
        return Bitmap.createBitmap(bitmap, left, top, right - left + 1, bottom - top + 1)
    }
}
