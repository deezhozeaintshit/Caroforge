package com.example.data.tiktok

import com.example.data.model.ProductItem
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object TikTokLimits {
    const val MAX_PHOTOS = 35
    const val MIN_PHOTOS = 1
    const val MAX_CAPTION_LENGTH = 2200
    const val MAX_TITLE_LENGTH = 90
    const val MAX_IMAGE_BYTES = 20L * 1024 * 1024
    const val DEFAULT_DAILY_POST_LIMIT = 10
    const val SCHEDULE_TIMEZONE_ID = "America/Chicago"
    const val REDIRECT_URI = "carouselforge://tiktok/callback"
    const val REQUIRED_SCOPES = "user.info.basic,video.upload,video.publish"
}

enum class TikTokPostingMode(val displayName: String) {
    DRAFT("Draft Mode"),
    DIRECT("Direct Post");

    companion object {
        fun fromName(raw: String?): TikTokPostingMode =
            entries.firstOrNull { it.name == raw } ?: DRAFT
    }
}

enum class TikTokPostStatus(val label: String) {
    QUEUED("QUEUED"),
    UPLOADING("UPLOADING"),
    IN_DRAFTS("IN DRAFTS"),
    POSTED("POSTED"),
    FAILED("FAILED");

    companion object {
        fun fromName(raw: String?): TikTokPostStatus =
            entries.firstOrNull { it.name == raw } ?: QUEUED
    }
}

enum class TikTokAuditStatus(val label: String, val detail: String) {
    NOT_SUBMITTED(
        "Not Submitted",
        "Direct public posting requires TikTok app audit approval. Draft Mode works once OAuth is configured."
    ),
    PENDING_REVIEW(
        "Pending Audit",
        "Your TikTok developer app is under review. Posts stay private/draft until TikTok approves Direct Post."
    ),
    APPROVED(
        "Approved",
        "TikTok approved your app for public Direct Post. You can toggle Direct Post per batch."
    );

    val allowsPublicDirectPost: Boolean get() = this == APPROVED

    companion object {
        fun fromName(raw: String?): TikTokAuditStatus =
            entries.firstOrNull { it.name == raw } ?: NOT_SUBMITTED
    }
}

data class TikTokAccountState(
    val hasClientKey: Boolean = false,
    val hasClientSecret: Boolean = false,
    val hasVerifiedMediaBaseUrl: Boolean = false,
    val verifiedMediaBaseUrl: String = "",
    val isConnected: Boolean = false,
    val isTokenExpired: Boolean = false,
    val displayName: String = "",
    val username: String = "",
    val avatarUrl: String = "",
    val grantedScopes: String = "",
    val tokenExpiresAtMs: Long = 0L,
    val auditStatus: TikTokAuditStatus = TikTokAuditStatus.NOT_SUBMITTED
) {
    val isAppConfigured: Boolean get() = hasClientKey && hasClientSecret
}

data class TikTokQueueItem(
    val id: String,
    val productId: String,
    val productTitle: String,
    val scheduledAtMs: Long,
    val approvedCaption: String,
    val approvedHashtags: List<String>,
    val approvedPinnedComment: String,
    val aiContentLabel: Boolean = true,
    val productLinkChecked: Boolean = false,
    val mode: TikTokPostingMode = TikTokPostingMode.DRAFT,
    val status: TikTokPostStatus = TikTokPostStatus.QUEUED,
    val publishId: String = "",
    val errorReason: String? = null,
    val attempts: Int = 0,
    val duplicateConfirmed: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun fullApprovedCaption(): String {
        val base = approvedCaption.trim()
        val tags = approvedHashtags.joinToString(" ") { if (it.startsWith("#")) it else "#$it" }.trim()
        val combined = if (tags.isNotEmpty() && !base.contains(tags)) "$base\n\n$tags".trim() else base
        return combined.take(TikTokLimits.MAX_CAPTION_LENGTH)
    }

    fun formattedChicagoTime(): String = formatChicagoDateTime(scheduledAtMs)
}

data class TikTokLogEntry(
    val id: String,
    val timestampMs: Long,
    val productId: String,
    val productTitle: String,
    val mode: TikTokPostingMode,
    val outcomeStatus: TikTokPostStatus,
    val tiktokPostId: String = "",
    val errorReason: String = ""
)

object TikTokScheduleHelper {
    private val chicagoTz: TimeZone = TimeZone.getTimeZone(TikTokLimits.SCHEDULE_TIMEZONE_ID)

    fun formatChicagoDateTime(epochMs: Long): String {
        val fmt = SimpleDateFormat("EEE, MMM d • h:mm a z", Locale.US)
        fmt.timeZone = chicagoTz
        return fmt.format(Date(epochMs))
    }

    fun formatChicagoCsvDate(epochMs: Long): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm z", Locale.US)
        fmt.timeZone = chicagoTz
        return fmt.format(Date(epochMs))
    }

    /**
     * Generates 1-2 scheduled slots/day across 7 days in America/Chicago starting next slot.
     */
    fun generateScheduleTimestamps(count: Int, startFromMs: Long = System.currentTimeMillis()): List<Long> {
        if (count <= 0) return emptyList()
        val result = mutableListOf<Long>()
        val cal = Calendar.getInstance(chicagoTz).apply {
            timeInMillis = startFromMs
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val slotHours = listOf(12, 19) // 12:00 PM & 7:00 PM America/Chicago
        val postsPerDay = if (count <= 7) 1 else 2

        var idx = 0
        while (idx < count) {
            for (slotIdx in 0 until postsPerDay) {
                if (idx >= count) break
                cal.set(Calendar.HOUR_OF_DAY, slotHours[slotIdx])
                cal.set(Calendar.MINUTE, 0)
                result.add(cal.timeInMillis)
                idx++
            }
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return result
    }

    fun nextDayWindowMs(fromMs: Long): Long {
        val cal = Calendar.getInstance(chicagoTz).apply {
            timeInMillis = fromMs
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun adjustHourMinute(epochMs: Long, hour24: Int, minute: Int): Long {
        val cal = Calendar.getInstance(chicagoTz).apply {
            timeInMillis = epochMs
            set(Calendar.HOUR_OF_DAY, hour24.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun shiftDays(epochMs: Long, deltaDays: Int): Long {
        val cal = Calendar.getInstance(chicagoTz).apply {
            timeInMillis = epochMs
            add(Calendar.DAY_OF_YEAR, deltaDays)
        }
        return cal.timeInMillis
    }

    fun buildQueueItemsFromProducts(
        products: List<ProductItem>,
        mode: TikTokPostingMode,
        idFactory: () -> String
    ): List<TikTokQueueItem> {
        val slots = generateScheduleTimestamps(products.size)
        return products.mapIndexed { idx, p ->
            TikTokQueueItem(
                id = idFactory(),
                productId = p.id,
                productTitle = p.displayTitle,
                scheduledAtMs = slots[idx],
                approvedCaption = p.captionPack.fullCaptionText().take(TikTokLimits.MAX_CAPTION_LENGTH),
                approvedHashtags = p.captionPack.hashtags,
                approvedPinnedComment = p.captionPack.pinnedComment,
                // Always defaulted ON since CarouselForge generates AI copy (and flags AI imagery too)
                aiContentLabel = true,
                productLinkChecked = p.captionPack.checklistProductLink,
                mode = mode,
                status = TikTokPostStatus.QUEUED
            )
        }
    }

    fun exportLogsToCsv(logs: List<TikTokLogEntry>): String = buildString {
        appendLine("Date (America/Chicago),Product,Mode,Status,TikTok Post/Draft ID,Error Reason")
        logs.forEach { entry ->
            val fields = listOf(
                formatChicagoCsvDate(entry.timestampMs),
                entry.productTitle,
                entry.mode.displayName,
                entry.outcomeStatus.label,
                entry.tiktokPostId,
                entry.errorReason
            ).map { csvEscape(it) }
            appendLine(fields.joinToString(","))
        }
    }

    private fun csvEscape(value: String): String {
        val safe = value.replace("\"", "\"\"").replace("\n", " ").replace("\r", " ")
        return "\"$safe\""
    }
}

fun formatChicagoDateTime(epochMs: Long): String = TikTokScheduleHelper.formatChicagoDateTime(epochMs)
