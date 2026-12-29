package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.CaptionPack
import com.example.data.model.CarouselSlide
import com.example.data.model.ConfidenceLevel
import com.example.data.model.CopyTone
import com.example.data.model.CropRegion
import com.example.data.model.ExtractedProductData
import com.example.data.model.SLIDE_COUNT
import com.example.data.model.SlideType
import com.example.data.model.WORD_BUDGET_LIMIT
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
    val captionPack: CaptionPack,
    val autoShortened: Boolean = false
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
            "slideIndex" to Schema.integer(description = "0 to 7"),
            "kicker" to Schema.string(description = "Short 1-word uppercase tag (VS, PROBLEM, TWIST, 1/3, 2/3, 3/3, PROOF, SHOP)"),
            "headline" to Schema.string(description = "Ultra-short one-idea slide text matching strict word cap"),
            "body" to Schema.string(description = "Keep empty unless needed for slide 7 proof numbers")
        )
    )

    private val carouselSchema = Schema.obj(
        properties = mapOf(
            "slides" to Schema.array(
                items = slideObjectSchema,
                description = "Exactly 8 slides indexed 0 through 7"
            ),
            "alternativeHooks" to Schema.array(
                items = Schema.string(),
                description = "5 alternative comparison or shock-style hooks (max 6 words each, NO questions, NO generic claims)"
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
            "kicker" to Schema.string(description = "Short 1-word uppercase tag"),
            "headline" to Schema.string(description = "Ultra-short one-idea slide headline"),
            "body" to Schema.string(description = "Optional short line; usually empty to stay under 50 total words")
        )
    )

    private val hooksSchema = Schema.obj(
        properties = mapOf(
            "alternativeHooks" to Schema.array(
                items = Schema.string(),
                description = "Exactly 5 distinct comparison/shock hooks, max 6 words each, NO questions"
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
        buildModel(PRIMARY_MODEL, ThinkingLevel.LOW, singleSlideSchema, 2048)
    }
    private val fallbackSingleSlideModel by lazy {
        buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, singleSlideSchema, 2048)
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
        var best = requestEightSlideCarousel(extracted, tone, shortenTarget = null)
        var autoShortened = false

        // Hard rule: auto-regenerate shorter if total on-slide words >= 50
        var attempt = 0
        while (best.slides.sumOf { it.wordCount } >= WORD_BUDGET_LIMIT && attempt < 2) {
            attempt++
            val currentCount = best.slides.sumOf { it.wordCount }
            Log.w(TAG, "Generated carousel was $currentCount words (>= $WORD_BUDGET_LIMIT); auto-shortening (attempt $attempt)")
            val tighter = requestEightSlideCarousel(
                extracted = extracted,
                tone = tone,
                shortenTarget = 38 - (attempt * 4),
                previousSlides = best.slides
            )
            if (tighter.slides.sumOf { it.wordCount } < currentCount) {
                best = tighter
                autoShortened = true
            }
        }

        return best.copy(autoShortened = autoShortened)
    }

    private suspend fun requestEightSlideCarousel(
        extracted: ExtractedProductData,
        tone: CopyTone,
        shortenTarget: Int?,
        previousSlides: List<CarouselSlide>? = null
    ): GeneratedCarouselResult {
        val factSheet = buildFactSheet(extracted)
        val proofInstruction = if (extracted.hasProof) {
            "Slide 7 (index 6, PROOF): ONLY verified proof from facts (rating, units sold, discount %, or deal badge). MAX 8 words total."
        } else {
            "Slide 7 (index 6, PROOF): NO proof exists in screenshot — DO NOT invent stats. Use kicker 'FIT' and write 'Who this is for' in MAX 8 words total."
        }
        val priceNote = if (extracted.price.isNotBlank()) {
            "Include exact price ${extracted.price}."
        } else {
            "Do NOT mention any price."
        }
        val shortenDirective = if (shortenTarget != null && previousSlides != null) {
            val prev = previousSlides.joinToString("\n") { "Slide ${it.index + 1}: ${it.headline} ${it.body}".trim() }
            """
            URGENT SHORTENING PASS:
            Your previous draft exceeded 50 words on slides! Rewrite ALL 8 slides dramatically shorter so the TOTAL word count across ALL 8 slides is UNDER $shortenTarget WORDS (hard max 49 words).
            Previous draft to compress:
            $prev
            """.trimIndent()
        } else ""

        val prompt = """
            Generate a viral, high-retention 8-slide TikTok Shop photo slideshow and caption pack strictly grounded in the extracted facts below.
            TONE: ${tone.displayName} (${toneGuide(tone)})
            $shortenDirective

            EXTRACTED FACTS (ONLY SOURCE OF TRUTH — NEVER INVENT PRICES, RATINGS, SOLD COUNTS, OR DISCOUNTS):
            $factSheet

            HARD GLOBAL WORD BUDGET:
            - The SUM of ALL words in `headline` + `body` across ALL 8 slides MUST BE STRICTLY UNDER 50 WORDS (aim for 34–44 words total!).
            - Put `body` as "" on almost every slide! ONE idea per slide, ultra-punchy poster copy!
            - Caption text does NOT count toward the 50-word slide budget.

            EXACT 8-SLIDE STRUCTURE (indexed 0..7):
            - Slide 1 (0, HOOK): COMPARISON or SHOCK hook ONLY. MAX 6 words. NO questions (no '?'). NO "You need this". NO generic bold claims. Examples of the pattern: "Salon prices vs this", "I stopped paying for X", "Nobody talks about this ${extracted.price.ifBlank { "$12" }} fix".
            - Slide 2 (1, PROBLEM): One short line. MAX 8 words.
            - Slide 3 (2, TWIST): What makes this product different. MAX 8 words.
            - Slide 4 (3, FEATURE_1): Single feature #1. MAX 6 words. (Rendered with checkmark)
            - Slide 5 (4, FEATURE_2): Single feature #2. MAX 6 words. (Rendered with checkmark)
            - Slide 6 (5, FEATURE_3): Single feature #3. MAX 6 words. (Rendered with checkmark)
            - $proofInstruction
            - Slide 8 (7, CTA): "Tap the product link below" + price if visible. MAX 8 words. $priceNote No fake countdowns or scarcity.

            HOOK RULES (CRITICAL):
            - Slide 1 AND all 5 `alternativeHooks` MUST be comparison or shock style ONLY.
            - ZERO questions (never end with '?'). ZERO "You need this". ZERO generic hype claims.
            - Max 6 words per hook.

            COMPLIANCE GUARDRAILS:
            - NO medical, cure, treat, diagnose, clinical, FDA, or health claims unless verbatim in extracted facts.
            - NO weight-loss, fat-burn, income, or guaranteed-results claims.
            - NO before/after claims as results promises, NO "best in the world" / "miracle" superlatives.
            - Prices and discounts MUST match extracted facts verbatim.

            CAPTION PACK:
            - captionHook: catchy opening line
            - captionBenefits: 2-3 short benefit lines
            - captionCta: CTA pointing to product link below
            - hashtags: 6-8 hashtags mixing product, niche, and ALWAYS include #TikTokShop and #TikTokMadeMeBuyIt
            - pinnedComment: forced-choice question (A, B, or C) or harmless debate starter.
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
        val parsedSlides = (0 until SLIDE_COUNT).map { idx ->
            val sObj = findSlideJson(slidesArr, idx)
            val defaultType = SlideType.fromIndex(idx)
            val defaultKicker = when (defaultType) {
                SlideType.HOOK -> "VS"
                SlideType.FEATURE_1 -> "1/3"
                SlideType.FEATURE_2 -> "2/3"
                SlideType.FEATURE_3 -> "3/3"
                SlideType.PROOF -> if (extracted.hasProof) "PROOF" else "FIT"
                SlideType.CTA -> "SHOP"
                else -> defaultType.label
            }
            CarouselSlide(
                index = idx,
                type = defaultType,
                kicker = sObj?.optString("kicker")?.trim().orEmpty().ifBlank { defaultKicker },
                headline = sObj?.optString("headline")?.trim().orEmpty(),
                body = sObj?.optString("body")?.trim().orEmpty()
            )
        }

        val altHooks = obj.optJSONArray("alternativeHooks").toCleanList()
            .filterNot { it.contains("?") || it.lowercase().contains("you need this") }
            .ifEmpty { obj.optJSONArray("alternativeHooks").toCleanList() }
            .take(5)

        val rawTags = obj.optJSONArray("hashtags").toCleanList()
            .map { if (it.startsWith("#")) it else "#$it" }
            .toMutableList()
        if (rawTags.none { it.equals("#TikTokShop", ignoreCase = true) }) rawTags.add("#TikTokShop")
        if (rawTags.none { it.equals("#TikTokMadeMeBuyIt", ignoreCase = true) }) rawTags.add("#TikTokMadeMeBuyIt")

        val caption = CaptionPack(
            hookLine = obj.optString("captionHook").trim(),
            benefitLines = obj.optJSONArray("captionBenefits").toCleanList().take(3),
            ctaLine = obj.optString("captionCta").trim()
                .ifBlank { "Tap the product link below." },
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
            SlideType.HOOK -> "COMPARISON or SHOCK hook ONLY. MAX 6 words. NO questions, NO 'You need this', NO generic claims."
            SlideType.PROBLEM -> "One short problem line. MAX 8 words."
            SlideType.TWIST -> "What makes this different. MAX 8 words."
            SlideType.FEATURE_1, SlideType.FEATURE_2, SlideType.FEATURE_3 -> "One crisp feature ONLY. MAX 6 words."
            SlideType.PROOF -> if (extracted.hasProof) {
                "Verified proof from facts ONLY. MAX 8 words."
            } else {
                "No proof exists — write 'Who this is for' in MAX 8 words."
            }
            SlideType.CTA -> "Include 'Tap the product link below' + price if visible. MAX 8 words. No fake urgency."
        }

        val prompt = """
            Rewrite ONLY slide ${slideType.index + 1}/8 (${slideType.label}) for a TikTok Shop slideshow.
            TONE: ${tone.displayName} (${toneGuide(tone)})
            RULE: $extraRule
            Keep `body` empty unless strictly required. NO invented numbers/claims, NO medical/weight-loss/income/superlatives.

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
            bullets = emptyList()
        )
    }

    suspend fun regenerateAlternativeHooks(
        extracted: ExtractedProductData,
        tone: CopyTone
    ): List<String> {
        val prompt = """
            Generate 5 fresh COMPARISON or SHOCK-style Slide 1 hook headlines for TikTok Shop.
            RULES (STRICT):
            - MAX 6 words per hook.
            - Comparison or shock style ONLY (e.g. "Salon prices vs this", "I stopped paying for X", "Nobody talks about this ${extracted.price.ifBlank { "$12" }} fix").
            - NO questions (no '?'). NO "You need this". NO generic bold claims.
            - Strict compliance: no medical, weight-loss, income, superlatives, or invented numbers.
            TONE: ${tone.displayName}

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
        return obj.optJSONArray("alternativeHooks").toCleanList()
            .filterNot { it.contains("?") }
            .ifEmpty { obj.optJSONArray("alternativeHooks").toCleanList() }
            .take(5)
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
        CopyTone.HYPE -> "Blunt, punchy, scroll-stopping, high contrast"
        CopyTone.HONEST_REVIEW -> "Dry, candid, real buyer voice, zero fluff"
        CopyTone.FUNNY -> "Relatable, lightly sarcastic, sharp TikTok humor"
        CopyTone.PROBLEM_SOLUTION -> "Direct, surgical, stark pain-to-fix clarity"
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
