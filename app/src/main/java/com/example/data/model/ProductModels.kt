package com.example.data.model

import androidx.annotation.FontRes
import com.example.R

enum class ProcessingStatus {
    WAITING,
    READING,
    READY,
    ERROR
}

enum class ConfidenceLevel(val label: String) {
    HIGH("High"),
    MEDIUM("Med"),
    LOW("Check"),
    NONE("Missing");

    val isLow: Boolean get() = this == LOW

    companion object {
        fun fromString(raw: String?): ConfidenceLevel {
            return when (raw?.trim()?.lowercase()) {
                "high" -> HIGH
                "medium", "med" -> MEDIUM
                "low" -> LOW
                else -> NONE
            }
        }
    }
}

enum class CarouselTheme(
    val displayName: String,
    val shortName: String,
    val bgColor: Int,
    val bgSecondaryColor: Int,
    val panelColor: Int,
    val panelBorderColor: Int,
    val accentColor: Int,
    val accentSecondaryColor: Int,
    val onAccentColor: Int,
    val textPrimaryColor: Int,
    val textSecondaryColor: Int,
    val pillBgColor: Int,
    val pillTextColor: Int,
    @FontRes val headlineFontRes: Int,
    @FontRes val bodyFontRes: Int,
    @FontRes val badgeFontRes: Int,
    val isDark: Boolean
) {
    BOLD_COMMERCE(
        displayName = "Bold Commerce",
        shortName = "Bold",
        bgColor = 0xFF0A0A0D.toInt(),
        bgSecondaryColor = 0xFF17171C.toInt(),
        panelColor = 0xEB15161B.toInt(),
        panelBorderColor = 0xFFFFD400.toInt(),
        accentColor = 0xFFFFD400.toInt(),
        accentSecondaryColor = 0xFFFF9F1C.toInt(),
        onAccentColor = 0xFF0A0A0D.toInt(),
        textPrimaryColor = 0xFFFFFFFF.toInt(),
        textSecondaryColor = 0xFFD9DCE6.toInt(),
        pillBgColor = 0xFFFFD400.toInt(),
        pillTextColor = 0xFF0A0A0D.toInt(),
        headlineFontRes = R.font.space_grotesk,
        bodyFontRes = R.font.plus_jakarta_sans,
        badgeFontRes = R.font.jetbrains_mono,
        isDark = true
    ),
    CLEAN_BEAUTY(
        displayName = "Clean Beauty",
        shortName = "Clean",
        bgColor = 0xFFFCF9F7.toInt(),
        bgSecondaryColor = 0xFFF5E6E8.toInt(),
        panelColor = 0xF0FFFFFF.toInt(),
        panelBorderColor = 0xFFE6C8CE.toInt(),
        accentColor = 0xFFD67B93.toInt(),
        accentSecondaryColor = 0xFFF0C6D0.toInt(),
        onAccentColor = 0xFFFFFFFF.toInt(),
        textPrimaryColor = 0xFF231D20.toInt(),
        textSecondaryColor = 0xFF5D5056.toInt(),
        pillBgColor = 0xFF231D20.toInt(),
        pillTextColor = 0xFFFFFFFF.toInt(),
        headlineFontRes = R.font.playfair_display,
        bodyFontRes = R.font.plus_jakarta_sans,
        badgeFontRes = R.font.jetbrains_mono,
        isDark = false
    ),
    DARK_PREMIUM(
        displayName = "Dark Premium",
        shortName = "Luxury",
        bgColor = 0xFF141519.toInt(),
        bgSecondaryColor = 0xFF201F1C.toInt(),
        panelColor = 0xED1C1D22.toInt(),
        panelBorderColor = 0xFFD8B45B.toInt(),
        accentColor = 0xFFD8B45B.toInt(),
        accentSecondaryColor = 0xFF8C7132.toInt(),
        onAccentColor = 0xFF141519.toInt(),
        textPrimaryColor = 0xFFF8F4EC.toInt(),
        textSecondaryColor = 0xFFCFC8B8.toInt(),
        pillBgColor = 0xFFD8B45B.toInt(),
        pillTextColor = 0xFF141519.toInt(),
        headlineFontRes = R.font.playfair_display,
        bodyFontRes = R.font.plus_jakarta_sans,
        badgeFontRes = R.font.jetbrains_mono,
        isDark = true
    ),
    LOUD_TIKTOK(
        displayName = "Loud TikTok",
        shortName = "Loud",
        bgColor = 0xFF070709.toInt(),
        bgSecondaryColor = 0xFF290A10.toInt(),
        panelColor = 0xF0FFFFFF.toInt(),
        panelBorderColor = 0xFFFF2442.toInt(),
        accentColor = 0xFFFF2442.toInt(),
        accentSecondaryColor = 0xFF00F2EA.toInt(),
        onAccentColor = 0xFFFFFFFF.toInt(),
        textPrimaryColor = 0xFF0B0B0D.toInt(),
        textSecondaryColor = 0xFF33333C.toInt(),
        pillBgColor = 0xFFFF2442.toInt(),
        pillTextColor = 0xFFFFFFFF.toInt(),
        headlineFontRes = R.font.oswald,
        bodyFontRes = R.font.plus_jakarta_sans,
        badgeFontRes = R.font.jetbrains_mono,
        isDark = false
    );

    companion object {
        fun fromName(name: String?): CarouselTheme {
            return entries.firstOrNull { it.name == name } ?: BOLD_COMMERCE
        }
    }
}

enum class AspectRatioMode(
    val displayName: String,
    val ratioLabel: String,
    val widthPx: Int,
    val heightPx: Int
) {
    PORTRAIT_4_5("4:5 Feed", "4:5", 1080, 1350),
    STORY_9_16("9:16 Full", "9:16", 1080, 1920);

    companion object {
        fun fromName(name: String?): AspectRatioMode {
            return entries.firstOrNull { it.name == name } ?: PORTRAIT_4_5
        }
    }
}

enum class CopyTone(val displayName: String) {
    HYPE("Hype"),
    HONEST_REVIEW("Honest Review"),
    FUNNY("Funny"),
    PROBLEM_SOLUTION("Problem/Solution");

    companion object {
        fun fromName(name: String?): CopyTone {
            return entries.firstOrNull { it.name == name } ?: HYPE
        }
    }
}

enum class SlideType(val index: Int, val label: String) {
    HOOK(0, "HOOK"),
    PROBLEM(1, "PROBLEM"),
    FEATURES(2, "FEATURES"),
    PROOF(3, "PROOF"),
    OBJECTION(4, "OBJECTION"),
    CTA(5, "CTA");

    companion object {
        fun fromIndex(index: Int): SlideType = entries.getOrElse(index) { HOOK }
    }
}

data class CropRegion(
    val left: Float = 0.05f,
    val top: Float = 0.06f,
    val right: Float = 0.95f,
    val bottom: Float = 0.56f
) {
    val isValid: Boolean
        get() = (right - left) >= 0.08f && (bottom - top) >= 0.08f

    fun clamped(): CropRegion {
        val l = left.coerceIn(0f, 0.92f)
        val t = top.coerceIn(0f, 0.92f)
        val r = right.coerceIn(l + 0.08f, 1f)
        val b = bottom.coerceIn(t + 0.08f, 1f)
        return CropRegion(l, t, r, b)
    }
}

data class ExtractedProductData(
    val productName: String = "",
    val brand: String = "",
    val price: String = "",
    val originalPrice: String = "",
    val discountPct: String = "",
    val rating: String = "",
    val unitsSold: String = "",
    val features: List<String> = emptyList(),
    val variants: List<String> = emptyList(),
    val badges: List<String> = emptyList(),
    val cropRegion: CropRegion = CropRegion(),
    val confidences: Map<String, ConfidenceLevel> = emptyMap()
) {
    fun confidenceOf(field: String): ConfidenceLevel {
        return confidences[field] ?: ConfidenceLevel.NONE
    }

    val hasProof: Boolean
        get() = rating.isNotBlank() || unitsSold.isNotBlank() || discountPct.isNotBlank() || badges.isNotEmpty()

    val hasDealBadge: Boolean
        get() = badges.any { badge ->
            val lower = badge.lowercase()
            lower.contains("deal") || lower.contains("flash") || lower.contains("sale") ||
                lower.contains("off") || lower.contains("limited") || lower.contains("coupon") ||
                lower.contains("save") || lower.contains("promo") || lower.contains("free ship")
        }

    val lowConfidenceCount: Int
        get() = confidences.values.count { it == ConfidenceLevel.LOW }

    val verbatimSourceText: String
        get() = listOf(
            productName,
            brand,
            price,
            originalPrice,
            discountPct,
            rating,
            unitsSold,
            features.joinToString(" "),
            variants.joinToString(" "),
            badges.joinToString(" ")
        ).joinToString(" ").lowercase()
}

data class CarouselSlide(
    val index: Int,
    val type: SlideType,
    val kicker: String = "",
    val headline: String = "",
    val body: String = "",
    val bullets: List<String> = emptyList(),
    val customImagePath: String? = null,
    val useProductCrop: Boolean = true,
    val hasAiImagery: Boolean = false
)

data class CaptionPack(
    val hookLine: String = "",
    val benefitLines: List<String> = emptyList(),
    val ctaLine: String = "Tap the product link below to check it out.",
    val hashtags: List<String> = listOf("#TikTokShop", "#TikTokMadeMeBuyIt"),
    val pinnedComment: String = "",
    val checklistProductLink: Boolean = false,
    val checklistAiLabel: Boolean = false,
    val checklistPinComment: Boolean = false
) {
    fun fullCaptionText(): String {
        val sb = StringBuilder()
        if (hookLine.isNotBlank()) sb.appendLine(hookLine.trim())
        if (benefitLines.isNotEmpty()) {
            sb.appendLine()
            benefitLines.filter { it.isNotBlank() }.forEach { sb.appendLine("• ${it.trim()}") }
        }
        if (ctaLine.isNotBlank()) {
            sb.appendLine()
            sb.appendLine(ctaLine.trim())
        }
        if (hashtags.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine(hashtags.joinToString(" ") { if (it.startsWith("#")) it else "#$it" })
        }
        return sb.toString().trim()
    }
}

data class ComplianceWarning(
    val location: String,
    val category: String,
    val phrase: String,
    val message: String,
    val fromScreenshot: Boolean = false
)

data class ProductItem(
    val id: String,
    val orderIndex: Int,
    val sourceFileName: String,
    val screenshotPath: String,
    val cropPath: String? = null,
    val cropUsable: Boolean = false,
    val status: ProcessingStatus = ProcessingStatus.WAITING,
    val progress: Float = 0f,
    val statusDetail: String = "Queued",
    val errorMessage: String? = null,
    val retryCount: Int = 0,
    val extracted: ExtractedProductData = ExtractedProductData(),
    val slides: List<CarouselSlide> = defaultEmptySlides(),
    val alternativeHooks: List<String> = emptyList(),
    val captionPack: CaptionPack = CaptionPack(),
    val complianceWarnings: List<ComplianceWarning> = emptyList(),
    val tone: CopyTone = CopyTone.HYPE,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val displayTitle: String
        get() = extracted.productName.ifBlank {
            sourceFileName.substringBeforeLast('.').replace('_', ' ').replace('-', ' ')
                .ifBlank { "Product ${orderIndex + 1}" }
        }

    val usesAnyAiImagery: Boolean
        get() = slides.any { it.hasAiImagery }

    companion object {
        fun defaultEmptySlides(productName: String = ""): List<CarouselSlide> {
            val label = productName.ifBlank { "Your Product" }
            return listOf(
                CarouselSlide(0, SlideType.HOOK, kicker = "TIKTOK SHOP FIND", headline = label),
                CarouselSlide(1, SlideType.PROBLEM, kicker = "THE PROBLEM", headline = "Tired of settling for less?", body = ""),
                CarouselSlide(2, SlideType.FEATURES, kicker = "KEY FEATURES", headline = "What stands out", bullets = emptyList()),
                CarouselSlide(3, SlideType.PROOF, kicker = "DETAILS", headline = "Who this is for", bullets = emptyList()),
                CarouselSlide(4, SlideType.OBJECTION, kicker = "HONEST CHECK", headline = "Worth picking up?", body = ""),
                CarouselSlide(5, SlideType.CTA, kicker = "SHOP NOW", headline = "Tap the product link below", body = "")
            )
        }
    }
}
