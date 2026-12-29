package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.CaptionPack
import com.example.data.model.CarouselSlide
import com.example.data.model.ConfidenceLevel
import com.example.data.model.CopyTone
import com.example.data.model.CropRegion
import com.example.data.model.ExtractedProductData
import com.example.data.model.SlideType
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "CarouselAiService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

data class GeneratedCarouselResult(
    val slides: List<CarouselSlide>,
    val alternativeHooks: List<String>,
    val captionPack: CaptionPack
)

data class RegeneratedSlideResult(
    val kicker: String,
    val headline: String,
    val body: String,
    val bullets: List<String>
)

class CarouselAiService {

    // ---------- Schemas ----------

    private val confidenceEnum = listOf("high", "medium", "low", "none")

    private val extractionSchema = Schema.obj(
        properties = mapOf(
            "isReadableProductPage" to Schema.boolean(
                description = "True if the image is a readable product page screenshot; false if blurry, blank, or unrelated."
            ),
            "productName" to Schema.string(description = "Exact visible product title, or empty string if absent."),
            "productNameConfidence" to Schema.enumeration(confidenceEnum),
            "brand" to Schema.string(description = "Exact visible brand or store name, or empty string if absent."),
            "brandConfidence" to Schema.enumeration(confidenceEnum),
            "price" to Schema.string(description = "Exact visible current sale price with symbol (e.g. \$19.99), or empty string if absent."),
            "priceConfidence" to Schema.enumeration(confidenceEnum),
            "originalPrice" to Schema.string(description = "Exact visible strikethrough/original price with symbol, or empty string if absent."),
            "originalPriceConfidence" to Schema.enumeration(confidenceEnum),
            "discountPct" to Schema.string(description = "Exact visible discount percentage (e.g. 35% off), or empty string if absent."),
            "discountPctConfidence" to Schema.enumeration(confidenceEnum),
            "rating" to Schema.string(description = "Exact visible rating (e.g. 4.8/5 or 4.8 (1.2k)), or empty string if absent."),
            "ratingConfidence" to Schema.enumeration(confidenceEnum),
            "unitsSold" to Schema.string(description = "Exact visible units sold text (e.g. 12.4K sold), or empty string if absent."),
            "unitsSoldConfidence" to Schema.enumeration(confidenceEnum),
            "features" to Schema.array(
                items = Schema.string(),
                description = "Up to 5 short key features/claims ONLY visibly printed in the screenshot."
            ),
            "featuresConfidence" to Schema.enumeration(confidenceEnum),
            "variants" to Schema.array(
                items = Schema.string(),
                description = "Visible colors, sizes, or flavors listed on the page."
            ),
            "variantsConfidence" to Schema.enumeration(confidenceEnum),
            "badges" to Schema.array(
                items = Schema.string(),
                description = "Exact visible shipping or deal badges (e.g. Free shipping, Flash deal, Coupon). Empty if none."
            ),
            "badgesConfidence" to Schema.enumeration(confidenceEnum),
            "cropLeft" to Schema.integer(description = "Product hero photo left coordinate from 0 to 1000."),
            "cropTop" to Schema.integer(description = "Product hero photo top coordinate from 0 to 1000."),
            "cropRight" to Schema.integer(description = "Product hero photo right coordinate from 0 to 1000."),
            "cropBottom" to Schema.integer(description = "Product hero photo bottom coordinate from 0 to 1000.")
        )
    )

    private val slideObjectSchema = Schema.obj(
        properties = mapOf(
            "slideIndex" to Schema.integer(description = "0 to 5"),
            "kicker" to Schema.string(description = "Short uppercase tag, 1-3 words"),
            "headline" to Schema.string(description = "Bold slide headline"),
            "body" to Schema.string(description = "Concise high-impact body copy"),
            "bullets" to Schema.array(
                items = Schema.string(),
                description = "Short bullet lines (used for features/proof slides)"
            )
        )
    )

    private val carouselSchema = Schema.obj(
        properties = mapOf(
            "slides" to Schema.array(
                items = slideObjectSchema,
                description = "Exactly 6 slides indexed 0 through 5"
            ),
            "alternativeHooks" to Schema.array(
                items = Schema.string(),
                description = "5 alternative pattern-interrupt hook headlines (each max 7 words)"
            ),
            "captionHook" to Schema.string(description = "Punchy opening line for TikTok caption"),
            "captionBenefits" to Schema.array(
                items = Schema.string(),
                description = "2 to 3 short benefit lines grounded in the screenshot facts"
            ),
            "captionCta" to Schema.string(description = "Clear CTA pointing to the product link below"),
            "hashtags" to Schema.array(
                items = Schema.string(),
                description = "6 to 8 hashtags mixing product, niche, and #TikTokShop #TikTokMadeMeBuyIt"
            ),
            "pinnedComment" to Schema.string(
                description = "A forced-choice question (A, B, or C) or harmless debate starter to spark comments"
            )
        )
    )

    private val singleSlideSchema = Schema.obj(
        properties = mapOf(
            "kicker" to Schema.string(description = "Short uppercase tag, 1-3 words"),
            "headline" to Schema.string(description = "Bold slide headline"),
            "body" to Schema.string(description = "Concise high-impact body copy"),
            "bullets" to Schema.array(items = Schema.string())
        )
    )

    private val hooksSchema = Schema.obj(
        properties = mapOf(
            "alternativeHooks" to Schema.array(
                items = Schema.string(),
                description = "Exactly 5 distinct hook headlines, max 7 words each"
            )
        )
    )

    // ---------- Lazy Models ----------

    private fun buildModel(modelName: String, level: ThinkingLevel, schema: Schema, maxTokens: Int): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
                maxOutputTokens = maxTokens
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryExtractModel by lazy {
        buildModel(PRIMARY_MODEL, ThinkingLevel.LOW, extractionSchema, 4096)
    }
    private val fallbackExtractModel by lazy {
        buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, extractionSchema, 4096)
    }

    private val primaryCarouselModel by lazy {
        buildModel(PRIMARY_MODEL, ThinkingLevel.LOW, carouselSchema, 8192)
    }
    private val fallbackCarouselModel by lazy {
        buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, carouselSchema, 8192)
    }

    private val primarySingleSlideModel by lazy {
        buildModel(PRIMARY_MODEL, ThinkingLevel.LOW, singleSlideSchema, 4096)
    }
    private val fallbackSingleSlideModel by lazy {
        buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, singleSlideSchema, 4096)
    }

    private val primaryHooksModel by lazy {
        buildModel(PRIMARY_MODEL, ThinkingLevel.LOW, hooksSchema, 2048)
    }
    private val fallbackHooksModel by lazy {
        buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, hooksSchema, 2048)
    }

    // ---------- Public API ----------

    suspend fun extractProductFromScreenshot(bitmap: Bitmap): ExtractedProductData {
        val promptText = """
            You are extracting structured product data from a TikTok Shop product page screenshot.
            STRICT GROUNDING RULES:
            - Extract ONLY what is visibly printed in this screenshot.
            - NEVER guess, infer, or invent prices, original prices, discount %, ratings, units sold, ingredients, features, or badges.
            - If a field is NOT clearly visible, return "" (or [] for arrays) and set its confidence to "none".
            - If text is blurry, truncated, or ambiguous, mark its confidence as "low".
            - For cropLeft, cropTop, cropRight, cropBottom (0 to 1000 normalized coordinates), draw a tight rectangle around the MAIN hero product photo region, excluding phone status bars, price banners, bottom buy buttons, and UI overlays where possible.
            - Set isReadableProductPage=false only if this image has no readable product listing.
        """.trimIndent()

        val input = content {
            image(bitmap)
            text(promptText)
        }

        val jsonText = runStreamWithFallback(primaryExtractModel, fallbackExtractModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(input).collect { chunk ->
                chunk.text?.let { sb.append(it) }
            }
            sb.toString()
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("Empty extraction response from Gemini.")
        }

        val obj = JSONObject(jsonText)
        if (!obj.optBoolean("isReadableProductPage", true)) {
            throw IllegalStateException("Screenshot could not be read as a product page.")
        }

        val confidences = mapOf(
            "productName" to ConfidenceLevel.fromString(obj.optString("productNameConfidence")),
            "brand" to ConfidenceLevel.fromString(obj.optString("brandConfidence")),
            "price" to ConfidenceLevel.fromString(obj.optString("priceConfidence")),
            "originalPrice" to ConfidenceLevel.fromString(obj.optString("originalPriceConfidence")),
            "discountPct" to ConfidenceLevel.fromString(obj.optString("discountPctConfidence")),
            "rating" to ConfidenceLevel.fromString(obj.optString("ratingConfidence")),
            "unitsSold" to ConfidenceLevel.fromString(obj.optString("unitsSoldConfidence")),
            "features" to ConfidenceLevel.fromString(obj.optString("featuresConfidence")),
            "variants" to ConfidenceLevel.fromString(obj.optString("variantsConfidence")),
            "badges" to ConfidenceLevel.fromString(obj.optString("badgesConfidence"))
        )

        val rawLeft = obj.optInt("cropLeft", 40) / 1000f
        val rawTop = obj.optInt("cropTop", 60) / 1000f
        val rawRight = obj.optInt("cropRight", 960) / 1000f
        val rawBottom = obj.optInt("cropBottom", 560) / 1000f

        return ExtractedProductData(
            productName = obj.optString("productName").trim(),
            brand = obj.optString("brand").trim(),
            price = obj.optString("price").trim(),
            originalPrice = obj.optString("originalPrice").trim(),
            discountPct = obj.optString("discountPct").trim(),
            rating = obj.optString("rating").trim(),
            unitsSold = obj.optString("unitsSold").trim(),
            features = obj.optJSONArray("features").toCleanList(),
            variants = obj.optJSONArray("variants").toCleanList(),
            badges = obj.optJSONArray("badges").toCleanList(),
            cropRegion = CropRegion(rawLeft, rawTop, rawRight, rawBottom).clamped(),
            confidences = confidences
        )
    }

    suspend fun generateCarouselAndCaption(
        extracted: ExtractedProductData,
        tone: CopyTone
    ): GeneratedCarouselResult {
        val factSheet = buildFactSheet(extracted)
        val proofInstruction = if (extracted.hasProof) {
            "Slide 4 (index 3) is PROOF: headline highlighting real social proof or value, body short punchy summary, bullets containing ONLY the verified rating, units sold, discount %, and/or deal badges from the fact sheet."
        } else {
            "Slide 4 (index 3) becomes WHO THIS IS FOR: because NO rating, sold count, discount, or deal badges exist in the screenshot, DO NOT invent proof. Instead give kicker 'WHO IT FITS', headline 'Built for people who...', and 3 realistic buyer-fit bullet lines grounded in the product type."
        }
        val urgencyInstruction = if (extracted.hasDealBadge) {
            "A real deal badge is present (${extracted.badges.joinToString()}), so Slide 6 may briefly reference that badge. Still NEVER invent countdown timers or fake stock counts."
        } else {
            "NO deal badge is present. Do NOT use urgency, scarcity, countdowns, or 'limited time' wording on Slide 6."
        }

        val prompt = """
            Generate a high-converting 6-slide TikTok Shop photo carousel and caption pack strictly grounded in the extracted facts below.
            TONE: ${tone.displayName} (${toneGuide(tone)})

            EXTRACTED FACTS (ONLY SOURCE OF TRUTH — NEVER INVENT FACTS, PRICES, RATINGS, SOLD COUNTS, OR DISCOUNTS):
            $factSheet

            SLIDE STRUCTURE (exactly 6 slides, indexed 0..5):
            - Slide 1 (index 0, HOOK): Big bold pattern-interrupt headline, MAXIMUM 7 WORDS. Very punchy. Kicker 2 words max. Body short 1-line hook enhancer.
            - Slide 2 (index 1, PROBLEM): Plain spoken everyday language describing the exact frustration this product addresses. Short readable sentences.
            - Slide 3 (index 2, FEATURES): Headline 'Why it stands out' (or tone variant). Put exactly 3 short, scannable feature bullets grounded in the extracted features/product type.
            - $proofInstruction
            - Slide 5 (index 4, OBJECTION): Answer the #1 skeptical reason someone hesitates before buying, honestly and directly.
            - Slide 6 (index 5, CTA): Headline MUST include "Tap the product link below". Remind the exact price ONLY if provided in facts. $urgencyInstruction

            COMPLIANCE GUARDRAILS (STRICT):
            - NO medical, cure, treat, diagnose, clinical, FDA, or health claims unless verbatim in extracted facts.
            - NO weight-loss, fat-burning, income, or guaranteed-results claims.
            - NO before/after claims. NO "best in the world", "#1", or "miracle" superlatives.
            - If mentioning any dollar price or discount %, it MUST match the extracted price/discount verbatim.
            - Keep all slide body text punchy and concise (under 24 words per slide body, under 9 words per bullet) so it renders huge (>=48px) and super readable on mobile!

            ALTERNATIVE HOOKS:
            - Provide 5 completely distinct hook headlines for Slide 1 (max 7 words each).

            CAPTION PACK:
            - captionHook: catchy opening line
            - captionBenefits: 2-3 short benefit lines
            - captionCta: CTA pointing to product link below
            - hashtags: 6-8 hashtags mixing product, niche, and ALWAYS include #TikTokShop and #TikTokMadeMeBuyIt
            - pinnedComment: a forced-choice A, B, or C question or lighthearted debate starter that gets real comments.
        """.trimIndent()

        val jsonText = runStreamWithFallback(primaryCarouselModel, fallbackCarouselModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                chunk.text?.let { sb.append(it) }
            }
            sb.toString()
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("Empty carousel response from Gemini.")
        }

        val obj = JSONObject(jsonText)
        val slidesArr = obj.optJSONArray("slides") ?: JSONArray()
        val parsedSlides = (0..5).map { idx ->
            val sObj = findSlideJson(slidesArr, idx)
            val defaultType = SlideType.fromIndex(idx)
            CarouselSlide(
                index = idx,
                type = defaultType,
                kicker = sObj?.optString("kicker")?.trim().orEmpty().ifBlank { defaultType.label },
                headline = sObj?.optString("headline")?.trim().orEmpty(),
                body = sObj?.optString("body")?.trim().orEmpty(),
                bullets = sObj?.optJSONArray("bullets").toCleanList()
            )
        }

        val altHooks = obj.optJSONArray("alternativeHooks").toCleanList().take(5)
        val rawTags = obj.optJSONArray("hashtags").toCleanList()
            .map { if (it.startsWith("#")) it else "#$it" }
            .toMutableList()
        if (rawTags.none { it.equals("#TikTokShop", ignoreCase = true) }) rawTags.add("#TikTokShop")
        if (rawTags.none { it.equals("#TikTokMadeMeBuyIt", ignoreCase = true) }) rawTags.add("#TikTokMadeMeBuyIt")

        val caption = CaptionPack(
            hookLine = obj.optString("captionHook").trim(),
            benefitLines = obj.optJSONArray("captionBenefits").toCleanList().take(3),
            ctaLine = obj.optString("captionCta").trim()
                .ifBlank { "Tap the product link below to check it out." },
            hashtags = rawTags.distinctBy { it.lowercase() }.take(8),
            pinnedComment = obj.optString("pinnedComment").trim()
        )

        return GeneratedCarouselResult(
            slides = parsedSlides,
            alternativeHooks = altHooks,
            captionPack = caption
        )
    }

    suspend fun regenerateSingleSlide(
        extracted: ExtractedProductData,
        slideType: SlideType,
        tone: CopyTone
    ): RegeneratedSlideResult {
        val extraRule = when (slideType) {
            SlideType.HOOK -> "Maximum 7 words for headline. Pattern-interrupt style."
            SlideType.FEATURES -> "Provide 3 crisp short bullets (max 8 words each)."
            SlideType.PROOF -> if (extracted.hasProof) {
                "Only cite verified proof from facts (rating, units sold, discount, badges)."
            } else {
                "No proof exists in screenshot — write 'WHO THIS IS FOR' with 3 buyer-fit bullets."
            }
            SlideType.CTA -> "Headline must direct to tap the product link below. No fake urgency."
            else -> "Keep headline punchy and body under 22 words."
        }

        val prompt = """
            Rewrite ONLY the ${slideType.label} slide (index ${slideType.index}) for a TikTok Shop carousel.
            TONE: ${tone.displayName} (${toneGuide(tone)})
            RULES: $extraRule
            NO invented prices/ratings/discounts, NO medical/weight-loss/income/before-after/superlative claims.

            EXTRACTED FACTS:
            ${buildFactSheet(extracted)}
        """.trimIndent()

        val jsonText = runStreamWithFallback(primarySingleSlideModel, fallbackSingleSlideModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                chunk.text?.let { sb.append(it) }
            }
            sb.toString()
        }

        val obj = JSONObject(jsonText)
        return RegeneratedSlideResult(
            kicker = obj.optString("kicker").trim().ifBlank { slideType.label },
            headline = obj.optString("headline").trim(),
            body = obj.optString("body").trim(),
            bullets = obj.optJSONArray("bullets").toCleanList()
        )
    }

    suspend fun regenerateAlternativeHooks(
        extracted: ExtractedProductData,
        tone: CopyTone
    ): List<String> {
        val prompt = """
            Generate 5 fresh, scroll-stopping TikTok Shop Slide 1 hook headlines.
            Each headline MUST be 7 words or fewer.
            TONE: ${tone.displayName} (${toneGuide(tone)})
            Strict compliance: no medical, weight-loss, income, before/after, superlative, or invented numbers.

            EXTRACTED FACTS:
            ${buildFactSheet(extracted)}
        """.trimIndent()

        val jsonText = runStreamWithFallback(primaryHooksModel, fallbackHooksModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                chunk.text?.let { sb.append(it) }
            }
            sb.toString()
        }

        val obj = JSONObject(jsonText)
        return obj.optJSONArray("alternativeHooks").toCleanList().take(5)
    }

    // ---------- Helpers ----------

    private fun buildFactSheet(extracted: ExtractedProductData): String = buildString {
        appendLine("Product Name: ${extracted.productName.ifBlank { "(not specified)" }}")
        appendLine("Brand/Store: ${extracted.brand.ifBlank { "(not visible)" }}")
        appendLine("Price: ${extracted.price.ifBlank { "(not visible)" }}")
        appendLine("Original Price: ${extracted.originalPrice.ifBlank { "(not visible)" }}")
        appendLine("Discount %: ${extracted.discountPct.ifBlank { "(not visible)" }}")
        appendLine("Rating: ${extracted.rating.ifBlank { "(not visible)" }}")
        appendLine("Units Sold: ${extracted.unitsSold.ifBlank { "(not visible)" }}")
        appendLine("Features shown: ${if (extracted.features.isEmpty()) "(none visible)" else extracted.features.joinToString(" | ")}")
        appendLine("Variants shown: ${if (extracted.variants.isEmpty()) "(none visible)" else extracted.variants.joinToString(" | ")}")
        appendLine("Deal/Shipping Badges: ${if (extracted.badges.isEmpty()) "(none visible)" else extracted.badges.joinToString(" | ")}")
    }

    private fun toneGuide(tone: CopyTone): String = when (tone) {
        CopyTone.HYPE -> "High-energy, punchy, scroll-stopping, enthusiastic without violating compliance"
        CopyTone.HONEST_REVIEW -> "Grounded, candid, trustworthy everyday buyer voice, balanced and real"
        CopyTone.FUNNY -> "Relatable, lightly sarcastic, witty self-aware TikTok humor"
        CopyTone.PROBLEM_SOLUTION -> "Direct, practical, sharp pain-point focus with crisp clarity"
    }

    private fun findSlideJson(arr: JSONArray, index: Int): JSONObject? {
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            if (item.optInt("slideIndex", i) == index) return item
        }
        return arr.optJSONObject(index)
    }

    private fun JSONArray?.toCleanList(): List<String> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { i ->
            optString(i)?.trim()?.takeIf { it.isNotBlank() }
        }
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runStreamWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; failing over to $FALLBACK_MODEL", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }
}
