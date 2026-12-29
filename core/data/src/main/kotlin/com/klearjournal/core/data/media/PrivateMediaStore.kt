package com.klearjournal.core.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlin.math.max
import kotlin.math.roundToInt

data class StoredMediaPhoto(
    val filePath: String,
    val sha256: String,
    val width: Int,
    val height: Int,
)

/**
 * Stores EXIF-oriented, SHA-256 deduplicated copies of attached photos in `filesDir/journal_media/`
 * so deleting items from the main gallery won't break journal entries.
 */
class PrivateMediaStore(private val context: Context) {

    val mediaDir: File
        get() = File(context.filesDir, "journal_media").apply { mkdirs() }

    suspend fun importFromUri(uri: Uri): StoredMediaPhoto? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val orientation = resolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            } ?: ExifInterface.ORIENTATION_NORMAL

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }

            var sampleSize = 1
            if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                val longest = max(bounds.outWidth, bounds.outHeight)
                while (longest / (sampleSize * 2) >= MAX_IMAGE_DIM) {
                    sampleSize *= 2
                }
            }

            val decoded = resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sampleSize })
            } ?: return@withContext null

            val oriented = applyOrientation(decoded, orientation)
            if (oriented !== decoded) decoded.recycle()

            val finalBmp = if (max(oriented.width, oriented.height) > MAX_IMAGE_DIM) {
                val scale = MAX_IMAGE_DIM.toFloat() / max(oriented.width, oriented.height).toFloat()
                val w = (oriented.width * scale).roundToInt().coerceAtLeast(1)
                val h = (oriented.height * scale).roundToInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(oriented, w, h, true).also {
                    if (it !== oriented) oriented.recycle()
                }
            } else {
                oriented
            }

            val width = finalBmp.width
            val height = finalBmp.height
            val bytes = try {
                ByteArrayOutputStream().use { baos ->
                    finalBmp.compress(Bitmap.CompressFormat.JPEG, 88, baos)
                    baos.toByteArray()
                }
            } finally {
                finalBmp.recycle()
            }

            val hash = sha256Hex(bytes)
            val dest = File(mediaDir, "$hash.jpg")
            if (!dest.exists()) {
                FileOutputStream(dest).use { it.write(bytes) }
            }

            StoredMediaPhoto(
                filePath = dest.absolutePath,
                sha256 = hash,
                width = width,
                height = height,
            )
        }.getOrNull()
    }

    fun deleteIfExists(filePath: String) {
        runCatching { File(filePath).delete() }
    }

    private fun applyOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, m, true)
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val MAX_IMAGE_DIM = 2048
    }
}
