package com.example.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.model.CropRegion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

class ImageStorageManager(private val context: Context) {

    private val imagesDir: File
        get() = File(context.filesDir, "images").apply { if (!exists()) mkdirs() }

    suspend fun saveFromUri(uri: Uri, prefix: String, fallbackName: String): Pair<String, String> =
        withContext(Dispatchers.IO) {
            val displayName = resolveDisplayName(uri) ?: fallbackName
            val bitmap = decodeScaledBitmap(uri, maxDimension = 1800)
                ?: throw IllegalStateException("Could not decode image from device.")
            val outFile = File(imagesDir, "${prefix}.jpg")
            saveBitmapJpeg(bitmap, outFile, quality = 92)
            bitmap.recycle()
            outFile.absolutePath to displayName
        }

    suspend fun saveFromBitmap(bitmap: Bitmap, prefix: String, displayName: String): Pair<String, String> =
        withContext(Dispatchers.IO) {
            val scaled = scaleDownIfNeeded(bitmap, maxDimension = 1800)
            val outFile = File(imagesDir, "${prefix}.jpg")
            saveBitmapJpeg(scaled, outFile, quality = 92)
            if (scaled !== bitmap) scaled.recycle()
            outFile.absolutePath to displayName
        }

    suspend fun cropProductRegion(
        screenshotPath: String,
        region: CropRegion,
        productId: String
    ): Pair<String?, Boolean> = withContext(Dispatchers.IO) {
        val file = File(screenshotPath)
        if (!file.exists()) return@withContext null to false
        val safeRegion = region.clamped()
        if (!safeRegion.isValid) return@withContext null to false

        val src = BitmapFactory.decodeFile(screenshotPath) ?: return@withContext null to false
        try {
            val x = (safeRegion.left * src.width).roundToInt().coerceIn(0, src.width - 1)
            val y = (safeRegion.top * src.height).roundToInt().coerceIn(0, src.height - 1)
            val w = ((safeRegion.right - safeRegion.left) * src.width).roundToInt()
                .coerceIn(1, src.width - x)
            val h = ((safeRegion.bottom - safeRegion.top) * src.height).roundToInt()
                .coerceIn(1, src.height - y)

            // Reject tiny unusable crops
            if (w < 80 || h < 80) {
                return@withContext null to false
            }

            val cropped = Bitmap.createBitmap(src, x, y, w, h)
            val usable = !isUniformOrBlank(cropped)
            val outFile = File(imagesDir, "${productId}_crop_${System.currentTimeMillis()}.jpg")
            saveBitmapJpeg(cropped, outFile, quality = 93)
            cropped.recycle()
            outFile.absolutePath to usable
        } finally {
            src.recycle()
        }
    }

    suspend fun loadForVision(path: String, maxDimension: Int = 1280): Bitmap? =
        withContext(Dispatchers.IO) {
            val file = File(path)
            if (!file.exists()) return@withContext null
            decodeScaledFile(file, maxDimension)
        }

    fun loadBitmapSync(path: String?, maxDimension: Int = 1200): Bitmap? {
        if (path.isNullOrBlank()) return null
        val file = File(path)
        if (!file.exists()) return null
        return decodeScaledFile(file, maxDimension)
    }

    fun deleteFileQuietly(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching {
            val f = File(path)
            if (f.exists() && f.absolutePath.startsWith(imagesDir.absolutePath)) {
                f.delete()
            }
        }
    }

    fun clearAllImages() {
        runCatching {
            imagesDir.listFiles()?.forEach { it.delete() }
        }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
    }

    private fun decodeScaledBitmap(uri: Uri, maxDimension: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val sample = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        val raw = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)
        } ?: return null
        val scaled = scaleDownIfNeeded(raw, maxDimension)
        if (scaled !== raw) raw.recycle()
        return scaled
    }

    private fun decodeScaledFile(file: File, maxDimension: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val sample = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeFile(file.absolutePath, opts)
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val largest = max(bitmap.width, bitmap.height)
        if (largest <= maxDimension) return bitmap
        val ratio = maxDimension.toFloat() / largest.toFloat()
        val targetW = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    private fun computeInSampleSize(width: Int, height: Int, maxDimension: Int): Int {
        var inSampleSize = 1
        var largest = max(width, height)
        while (largest / 2 >= maxDimension) {
            inSampleSize *= 2
            largest /= 2
        }
        return inSampleSize
    }

    private fun saveBitmapJpeg(bitmap: Bitmap, outFile: File, quality: Int) {
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, fos)
            fos.flush()
        }
    }

    private fun isUniformOrBlank(bitmap: Bitmap): Boolean {
        val stepX = (bitmap.width / 10).coerceAtLeast(1)
        val stepY = (bitmap.height / 10).coerceAtLeast(1)
        var minLum = 255
        var maxLum = 0
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                val px = bitmap.getPixel(x, y)
                val r = (px shr 16) and 0xFF
                val g = (px shr 8) and 0xFF
                val b = px and 0xFF
                val lum = (r * 299 + g * 587 + b * 114) / 1000
                if (lum < minLum) minLum = lum
                if (lum > maxLum) maxLum = lum
                x += stepX
            }
            y += stepY
        }
        return (maxLum - minLum) < 18
    }
}
