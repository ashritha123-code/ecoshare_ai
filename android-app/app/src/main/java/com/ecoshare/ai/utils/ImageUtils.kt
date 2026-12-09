package com.ecoshare.ai.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File

object ImageUtils {
    private val bitmapCache = object : LruCache<String, ImageBitmap>(24) {}

    fun createTempCameraUri(context: Context): Uri {
        val dir = File(context.cacheDir, "images").apply { mkdirs() }
        val file = File(dir, "ecoshare_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    fun isBase64DataUri(value: String): Boolean =
        value.startsWith("data:image", ignoreCase = true)

    fun decodeBase64ToImageBitmap(dataUriOrBase64: String, cacheKey: String? = null): ImageBitmap? {
        if (dataUriOrBase64.isBlank()) return null
        if (cacheKey != null) {
            bitmapCache.get(cacheKey)?.let { return it }
        }
        return runCatching {
            val base64Payload = dataUriOrBase64.substringAfter("base64,", dataUriOrBase64).trim()
            val bytes = Base64.decode(base64Payload, Base64.DEFAULT)
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            if (decoded != null && cacheKey != null) {
                bitmapCache.put(cacheKey, decoded)
            }
            decoded
        }.getOrNull()
    }

    /**
     * Two-pass downsampled decode to avoid OutOfMemoryError on high-megapixel phone cameras
     * (e.g. 48MP/50MP vivo camera output), returning both a ready preview [ImageBitmap] and
     * a compressed JPEG `data:image/jpeg;base64,...` string for `POST /api/items`.
     */
    fun uriToCompressedImageResult(
        context: Context,
        uri: Uri,
        maxDimension: Int = 720,
        quality: Int = 70
    ): Pair<ImageBitmap, String> {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        } ?: error("Unable to read selected image.")

        val sampleSize = calculateInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, maxDimension)
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val sampled = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: error("Unsupported image format.")

        val scale = minOf(
            1f,
            maxDimension.toFloat() / maxOf(sampled.width, sampled.height).toFloat()
        )
        val scaled = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                sampled,
                (sampled.width * scale).toInt().coerceAtLeast(1),
                (sampled.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else {
            sampled
        }

        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
        val jpegBytes = out.toByteArray()
        val previewBitmap = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size) ?: scaled

        if (scaled !== sampled) {
            sampled.recycle()
        }
        if (previewBitmap !== scaled) {
            scaled.recycle()
        }

        val encoded = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
        return previewBitmap.asImageBitmap() to "data:image/jpeg;base64,$encoded"
    }

    private fun calculateInSampleSize(width: Int, height: Int, reqMaxDim: Int): Int {
        var inSampleSize = 1
        if (width > reqMaxDim || height > reqMaxDim) {
            var halfWidth = width / 2
            var halfHeight = height / 2
            while (halfWidth / inSampleSize >= reqMaxDim && halfHeight / inSampleSize >= reqMaxDim) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }
}
