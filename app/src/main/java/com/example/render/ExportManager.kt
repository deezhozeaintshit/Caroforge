package com.example.render

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.data.local.ImageStorageManager
import com.example.data.model.AspectRatioMode
import com.example.data.model.CarouselTheme
import com.example.data.model.PostingPlanGenerator
import com.example.data.model.ProductItem
import com.example.data.model.SLIDE_COUNT
import com.example.data.model.WORD_BUDGET_LIMIT
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.coroutines.coroutineContext

data class ExportResult(
    val shareFile: File,
    val fileName: String,
    val mimeType: String,
    val savedToDownloads: Boolean,
    val itemCount: Int,
    val totalSlides: Int,
    val fileSizeBytes: Long,
    val includesPostingPlan: Boolean = false
)

object ExportManager {

    private fun exportsDir(context: Context): File =
        File(context.cacheDir, "exports").apply { if (!exists()) mkdirs() }

    fun slugify(raw: String, fallback: String = "product"): String {
        val cleaned = raw.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(42)
        return cleaned.ifBlank { fallback }
    }

    fun formatCaptionTxt(product: ProductItem): String = buildString {
        appendLine("PRODUCT: ${product.displayTitle}")
        appendLine("SLIDE WORD COUNT: ${product.totalOnSlideWords}/$WORD_BUDGET_LIMIT words")
        if (product.extracted.price.isNotBlank()) {
            append("PRICE: ${product.extracted.price}")
            if (product.extracted.originalPrice.isNotBlank()) {
                append(" (was ${product.extracted.originalPrice})")
            }
            if (product.extracted.discountPct.isNotBlank()) {
                append(" — ${product.extracted.discountPct}")
            }
            appendLine()
        }
        appendLine()
        appendLine("========== TIKTOK CAPTION ==========")
        appendLine(product.captionPack.fullCaptionText())
        appendLine()
        appendLine("========== PINNED COMMENT ==========")
        appendLine(product.captionPack.pinnedComment.ifBlank { "(Add your pinned comment here)" })
        appendLine()
        appendLine("========== POSTING CHECKLIST ==========")
        appendLine("[${if (product.captionPack.checklistProductLink) "x" else " "}] Add TikTok Shop product link")
        appendLine("[${if (product.captionPack.checklistAiLabel || product.usesAnyAiImagery) "x" else " "}] Turn ON AI-generated content label (if AI imagery was used)")
        appendLine("[${if (product.captionPack.checklistPinComment) "x" else " "}] Pin the comment after posting")
        if (product.complianceWarnings.isNotEmpty()) {
            appendLine()
            appendLine("========== COMPLIANCE WARNINGS ==========")
            product.complianceWarnings.forEach { w ->
                appendLine("! [${w.location}] ${w.category}: ${w.message}")
            }
        }
    }

    suspend fun exportSingleSlidePng(
        context: Context,
        imageStorage: ImageStorageManager,
        product: ProductItem,
        slideIndex: Int,
        theme: CarouselTheme,
        ratio: AspectRatioMode
    ): ExportResult = withContext(Dispatchers.IO) {
        val slug = slugify(product.displayTitle, "product-${product.orderIndex + 1}")
        val fileName = "${slug}-${String.format(Locale.US, "%02d", slideIndex + 1)}.png"
        val outFile = File(exportsDir(context), fileName)

        val bitmap = SlideRenderer.renderSlide(
            context = context,
            imageStorage = imageStorage,
            product = product,
            slideIndex = slideIndex,
            theme = theme,
            ratio = ratio,
            scale = 1f
        )
        try {
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
                fos.flush()
            }
        } finally {
            bitmap.recycle()
        }

        val saved = saveToDownloads(context, outFile, fileName, "image/png")
        ExportResult(
            shareFile = outFile,
            fileName = fileName,
            mimeType = "image/png",
            savedToDownloads = saved,
            itemCount = 1,
            totalSlides = 1,
            fileSizeBytes = outFile.length()
        )
    }

    suspend fun exportProductZip(
        context: Context,
        imageStorage: ImageStorageManager,
        product: ProductItem,
        theme: CarouselTheme,
        ratio: AspectRatioMode,
        onProgress: (done: Int, total: Int, label: String) -> Unit = { _, _, _ -> }
    ): ExportResult = withContext(Dispatchers.IO) {
        val slug = slugify(product.displayTitle, "product-${product.orderIndex + 1}")
        val zipName = "${slug}-carousel.zip"
        val outFile = File(exportsDir(context), zipName)

        ZipOutputStream(BufferedOutputStream(FileOutputStream(outFile))).use { zip ->
            for (slideIdx in 0 until SLIDE_COUNT) {
                coroutineContext.ensureActive()
                onProgress(slideIdx, SLIDE_COUNT, "Rendering slide ${slideIdx + 1}/$SLIDE_COUNT…")
                val bmp = SlideRenderer.renderSlide(
                    context = context,
                    imageStorage = imageStorage,
                    product = product,
                    slideIndex = slideIdx,
                    theme = theme,
                    ratio = ratio,
                    scale = 1f
                )
                try {
                    val entryName = "${slug}-${String.format(Locale.US, "%02d", slideIdx + 1)}.png"
                    zip.putNextEntry(ZipEntry(entryName))
                    val pngBytes = ByteArrayOutputStream().use { bos ->
                        bmp.compress(Bitmap.CompressFormat.PNG, 100, bos)
                        bos.toByteArray()
                    }
                    zip.write(pngBytes)
                    zip.closeEntry()
                } finally {
                    bmp.recycle()
                }
            }

            zip.putNextEntry(ZipEntry("caption.txt"))
            zip.write(formatCaptionTxt(product).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }

        onProgress(SLIDE_COUNT, SLIDE_COUNT, "Finalizing ZIP…")
        val saved = saveToDownloads(context, outFile, zipName, "application/zip")
        ExportResult(
            shareFile = outFile,
            fileName = zipName,
            mimeType = "application/zip",
            savedToDownloads = saved,
            itemCount = 1,
            totalSlides = SLIDE_COUNT,
            fileSizeBytes = outFile.length()
        )
    }

    suspend fun exportBatchZip(
        context: Context,
        imageStorage: ImageStorageManager,
        products: List<ProductItem>,
        theme: CarouselTheme,
        ratio: AspectRatioMode,
        onProgress: (done: Int, total: Int, label: String) -> Unit
    ): ExportResult = withContext(Dispatchers.IO) {
        require(products.isNotEmpty()) { "No products available to export." }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
        val zipName = "carouselforge-batch-${stamp}.zip"
        val outFile = File(exportsDir(context), zipName)
        val totalSlides = products.size * SLIDE_COUNT
        var completedSlides = 0
        val usedFolders = mutableMapOf<String, Int>()

        ZipOutputStream(BufferedOutputStream(FileOutputStream(outFile))).use { zip ->
            products.forEachIndexed { idx, product ->
                val baseSlug = slugify(product.displayTitle, "product-${idx + 1}")
                val count = (usedFolders[baseSlug] ?: 0) + 1
                usedFolders[baseSlug] = count
                val folderName = if (count == 1) baseSlug else "${baseSlug}-${count}"

                for (slideIdx in 0 until SLIDE_COUNT) {
                    coroutineContext.ensureActive()
                    onProgress(
                        completedSlides,
                        totalSlides,
                        "(${idx + 1}/${products.size}) ${product.displayTitle.take(22)} • ${slideIdx + 1}/$SLIDE_COUNT"
                    )
                    val bmp = SlideRenderer.renderSlide(
                        context = context,
                        imageStorage = imageStorage,
                        product = product,
                        slideIndex = slideIdx,
                        theme = theme,
                        ratio = ratio,
                        scale = 1f
                    )
                    try {
                        val fileName = "${folderName}-${String.format(Locale.US, "%02d", slideIdx + 1)}.png"
                        zip.putNextEntry(ZipEntry("$folderName/$fileName"))
                        val pngBytes = ByteArrayOutputStream().use { bos ->
                            bmp.compress(Bitmap.CompressFormat.PNG, 100, bos)
                            bos.toByteArray()
                        }
                        zip.write(pngBytes)
                        zip.closeEntry()
                    } finally {
                        bmp.recycle()
                    }
                    completedSlides++
                }

                zip.putNextEntry(ZipEntry("$folderName/caption.txt"))
                zip.write(formatCaptionTxt(product).toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }

            // Root weekly posting schedule file
            zip.putNextEntry(ZipEntry("posting-plan.txt"))
            zip.write(PostingPlanGenerator.formatPostingPlanTxt(products).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }

        onProgress(totalSlides, totalSlides, "ZIP complete!")
        val saved = saveToDownloads(context, outFile, zipName, "application/zip")
        ExportResult(
            shareFile = outFile,
            fileName = zipName,
            mimeType = "application/zip",
            savedToDownloads = saved,
            itemCount = products.size,
            totalSlides = totalSlides,
            fileSizeBytes = outFile.length(),
            includesPostingPlan = true
        )
    }

    suspend fun exportPostingLogCsv(
        context: Context,
        csvContent: String
    ): ExportResult = withContext(Dispatchers.IO) {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
        val fileName = "carouselforge-posting-log-${stamp}.csv"
        val outFile = File(exportsDir(context), fileName)
        outFile.writeText(csvContent, Charsets.UTF_8)
        val saved = saveToDownloads(context, outFile, fileName, "text/csv")
        ExportResult(
            shareFile = outFile,
            fileName = fileName,
            mimeType = "text/csv",
            savedToDownloads = saved,
            itemCount = 1,
            totalSlides = 0,
            fileSizeBytes = outFile.length()
        )
    }

    fun buildShareIntent(context: Context, result: ExportResult): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            result.shareFile
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = result.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, result.fileName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun saveToDownloads(
        context: Context,
        sourceFile: File,
        displayName: String,
        mimeType: String
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        return runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, displayName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/CarouselForge")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: return@runCatching false
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(out)
                }
            }
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            true
        }.getOrDefault(false)
    }
}
