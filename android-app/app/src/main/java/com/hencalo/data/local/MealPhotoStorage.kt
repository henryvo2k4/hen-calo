package com.hencalo.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.hencalo.core.preprocessMealImage
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

/**
 * Manages lightweight compressed JPEG meal photos inside app-private storage
 * (`filesDir/meal_photos/`), paired with optional Firebase Storage backup and
 * compact base64 thumbnail sharing for Family Sync.
 */
class MealPhotoStorage(context: Context) {

    private val photosDir: File = File(context.applicationContext.filesDir, "meal_photos").apply {
        if (!exists()) mkdirs()
    }

    fun saveMealPhoto(rawBytes: ByteArray, dateKey: String, createdAtMs: Long): String? {
        if (rawBytes.isEmpty()) return null
        return runCatching {
            val jpegBytes = runCatching {
                preprocessMealImage(
                    rawBytes = rawBytes,
                    maxDimension = 1024u,
                    jpegQuality = 80u.toUByte(),
                )
            }.getOrElse { rawBytes }
            val file = fileFor(dateKey, createdAtMs)
            FileOutputStream(file).use { out ->
                out.write(jpegBytes)
                out.flush()
            }
            file.absolutePath
        }.getOrNull()
    }

    /**
     * Encodes a compact JPEG thumbnail (<= 380px, ~20–35 KB) as Base64 so shared
     * family meal photos sync seamlessly even when Firebase Storage isn't enabled.
     */
    fun encodeThumbnailBase64(localPath: String?, maxDimPx: Int = 380, quality: Int = 64): String? {
        val bitmap = decodeSampledBitmap(localPath, maxDimPx = maxDimPx) ?: return null
        return runCatching {
            val scale = minOf(1f, maxDimPx.toFloat() / maxOf(bitmap.width, bitmap.height).coerceAtLeast(1))
            val scaled = if (scale < 0.95f) {
                Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * scale).toInt().coerceAtLeast(1),
                    (bitmap.height * scale).toInt().coerceAtLeast(1),
                    true,
                )
            } else {
                bitmap
            }
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
            val encoded = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            if (encoded.length <= 135_000) encoded else null
        }.getOrNull()
    }

    fun saveBase64Photo(base64: String?, dateKey: String, createdAtMs: Long): String? {
        if (base64.isNullOrBlank()) return null
        return runCatching {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            if (bytes.isEmpty()) return null
            val file = fileFor(dateKey, createdAtMs)
            FileOutputStream(file).use { out ->
                out.write(bytes)
                out.flush()
            }
            file.absolutePath
        }.getOrNull()
    }

    fun fileFor(dateKey: String, createdAtMs: Long): File {
        if (!photosDir.exists()) photosDir.mkdirs()
        return File(photosDir, "meal_${dateKey}_$createdAtMs.jpg")
    }

    fun deletePhoto(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching {
            val f = File(path)
            if (f.exists()) f.delete()
        }
    }

    companion object {
        fun decodeSampledBitmap(path: String?, maxDimPx: Int = 512): Bitmap? {
            if (path.isNullOrBlank()) return null
            val file = File(path)
            if (!file.exists()) return null
            return runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, bounds)
                var sampleSize = 1
                val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
                while ((maxSide / (sampleSize * 2)) >= maxDimPx) {
                    sampleSize *= 2
                }
                val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                BitmapFactory.decodeFile(file.absolutePath, opts)
            }.getOrNull()
        }
    }
}
