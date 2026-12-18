package com.amy.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File

/** Sending photos and documents chosen on the phone to the API (same rules as the website: 8 MB). */
object Uploads {
    const val MAX_BYTES = 8 * 1024 * 1024
    val IMAGE_TYPES = arrayOf("image/jpeg", "image/png", "image/webp")
    val DOCUMENT_TYPES = arrayOf("application/pdf", "image/jpeg", "image/png", "image/webp")

    /** Reads the chosen file into the "file" field of a form, like <input type="file">. */
    suspend fun part(context: Context, uri: Uri, allowed: Array<String>): MultipartBody.Part = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val type = resolver.getType(uri) ?: "application/octet-stream"
        if (type !in allowed) throw AmyError(if (allowed.contains("application/pdf")) "Choose a PDF or a photo (JPG, PNG, WEBP)." else "Choose a JPG, PNG or WEBP photo.")
        var name = "file"
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) name = c.getString(0) ?: name
        }
        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: throw AmyError("This file could not be read.")
        if (bytes.size > MAX_BYTES) throw AmyError("The file is bigger than 8 MB.")
        MultipartBody.Part.createFormData("file", name, bytes.toRequestBody(type.toMediaType()))
    }

    /** Uploads a photo and answers the link to save (in the same form the website saves it). */
    suspend fun image(context: Context, uri: Uri): String {
        val saved = Network.api.upload(part(context, uri, IMAGE_TYPES))
        return Urls.forDatabase(saved.url)
    }

    /** A photo that was sent: its link and its size in pixels (to give it the right shape on a board). */
    data class SentPhoto(val url: String, val width: Int, val height: Int)

    /** Longest side after shrinking (the website's cutout.ts uses the same number). */
    private const val MAX_SIDE = 1600

    /**
     * Makes a big phone photo smaller (longest side 1600 px, JPEG) and sends it, like the website's shrink().
     * Phone photos are often 10–20 MB, which is more than the API accepts (8 MB): after this they are a few hundred KB.
     */
    suspend fun shrunkPhoto(context: Context, uri: Uri, name: String = "photo"): SentPhoto {
        val (bytes, w, h) = withContext(Dispatchers.Default) {
            val resolver = context.contentResolver
            val type = resolver.getType(uri) ?: ""
            if (type !in IMAGE_TYPES) throw AmyError("Choose a JPG, PNG or WEBP photo.")
            // 1. Read only the size, to load a lighter version of a very big photo.
            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw AmyError("This photo could not be read. Try a JPG or PNG.")
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
            val loaded = resolver.openInputStream(uri)?.use {
                android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: throw AmyError("This photo could not be read. Try a JPG or PNG.")
            // 2. Scale it to at most 1600 px on its longest side.
            val scale = minOf(1.0, MAX_SIDE.toDouble() / maxOf(loaded.width, loaded.height))
            val bitmap = if (scale < 1.0) {
                android.graphics.Bitmap.createScaledBitmap(loaded, (loaded.width * scale).toInt(), (loaded.height * scale).toInt(), true)
            } else loaded
            // 3. Save it as a JPEG (much lighter than PNG for photos).
            val out = java.io.ByteArrayOutputStream()
            bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, out)
            Triple(out.toByteArray(), bitmap.width, bitmap.height)
        }
        if (bytes.size > MAX_BYTES) throw AmyError("The photo is bigger than 8 MB.")
        val clean = name.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80).ifBlank { "photo" }
        val part = MultipartBody.Part.createFormData("file", "$clean.jpg", bytes.toRequestBody("image/jpeg".toMediaType()))
        val saved = Network.api.upload(part)
        return SentPhoto(Urls.forDatabase(saved.url), w, h)
    }

    /** Downloads a private document (with the sign-in token) and opens it in a viewer app. */
    suspend fun openPrivate(context: Context, fileId: String, name: String) {
        val file = withContext(Dispatchers.IO) {
            val request = Request.Builder().url(com.amy.app.BuildConfig.API_URL + "files/" + fileId).build()
            Network.http.newCall(request).execute().use { res ->
                if (!res.isSuccessful) throw AmyError("This document could not be opened.")
                val dir = File(context.cacheDir, "documents").apply { mkdirs() }
                File(dir, name.replace(Regex("[^A-Za-z0-9._-]"), "_")).apply { writeBytes(res.body!!.bytes()) }
            }
        }
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val type = context.contentResolver.getType(uri) ?: "*/*"
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        runCatching { context.startActivity(Intent.createChooser(intent, name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { throw AmyError("No app on this phone can open this file.") }
    }
}
