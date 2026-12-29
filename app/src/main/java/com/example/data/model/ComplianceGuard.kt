package com.example.data.model

object ComplianceGuard {

    private data class Rule(
        val category: String,
        val regex: Regex,
        val explanation: String
    )

    private val RULES = listOf(
        Rule(
            category = "Medical Claim",
            regex = Regex(
                "\\b(cure[sd]?|curing|treat[s]?|treating|diagnos(e|es|ed|is)|prescription|clinically proven|fda approved|heals? disease|prevents? illness|medical grade|therapy for)\\b",
                RegexOption.IGNORE_CASE
            ),
            explanation = "Medical/health claim detected. Remove unless clearly documented and verbatim from the listing."
        ),
        Rule(
            category = "Weight-Loss Claim",
            regex = Regex(
                "\\b(lose weight|weight loss|burn fat|fat burn(er|ing)?|melt[s]? fat|drop \\d+ ?(lbs?|pounds?|kg)|slimming pill|belly fat)\\b",
                RegexOption.IGNORE_CASE
            ),
            explanation = "Weight-loss claim detected. High TikTok Shop moderation risk."
        ),
        Rule(
            category = "Income / Guarantee",
            regex = Regex(
                "\\b(make \\$\\d+|passive income|get rich|guaranteed results?|100% guaranteed|works for everyone|instant results?|overnight results?)\\b",
                RegexOption.IGNORE_CASE
            ),
            explanation = "Income or guaranteed-results claim detected."
        ),
        Rule(
            category = "Before / After",
            regex = Regex(
                "\\b(before and after|before/after|before & after|day 1 vs day \\d+)\\b",
                RegexOption.IGNORE_CASE
            ),
            explanation = "Before/after claims are restricted on TikTok Shop carousels."
        ),
        Rule(
            category = "Superlative",
            regex = Regex(
                "\\b(best in the world|#1 in the world|world'?s best|miracle|magic cure|unbeatable|number one ever)\\b",
                RegexOption.IGNORE_CASE
            ),
            explanation = "Unsubstantiated superlative claim detected."
        ),
        Rule(
            category = "Fake Urgency",
            regex = Regex(
                "\\b(only \\d+ left|last \\d+ minutes|ends in \\d+|selling out in seconds|countdown|almost gone forever|hurry before gone)\\b",
                RegexOption.IGNORE_CASE
            ),
            explanation = "Urgency/scarcity phrasing detected without verified countdown or stock count."
        )
    )

    private val DOLLAR_REGEX = Regex("\\$\\s*(\\d+(?:\\.\\d{1,2})?)")
    private val PERCENT_REGEX = Regex("(\\d{1,2})\\s*%\\s*(?:off|discount)?", RegexOption.IGNORE_CASE)

    fun scanProduct(
        extracted: ExtractedProductData,
        slides: List<CarouselSlide>,
        alternativeHooks: List<String>,
        captionPack: CaptionPack
    ): List<ComplianceWarning> {
        val warnings = mutableListOf<ComplianceWarning>()
        val sourceText = extracted.verbatimSourceText
        val allowedPrices = extractNumbers(listOf(extracted.price, extracted.originalPrice).joinToString(" "), DOLLAR_REGEX)
        val allowedPercents = extractNumbers(extracted.discountPct, PERCENT_REGEX)

        fun scanText(location: String, text: String, checkNumbers: Boolean = true) {
            if (text.isBlank()) return
            RULES.forEach { rule ->
                if (rule.category == "Fake Urgency" && extracted.hasDealBadge) {
                    // Still flag strict countdown/stock numbers
                    val strictUrgency = Regex("\\b(only \\d+ left|ends in \\d+|last \\d+ minutes)\\b", RegexOption.IGNORE_CASE)
                    strictUrgency.find(text)?.let { match ->
                        warnings.add(
                            ComplianceWarning(
                                location = location,
                                category = rule.category,
                                phrase = match.value,
                                message = "Remove invented stock or countdown timers.",
                                fromScreenshot = false
                            )
                        )
                    }
                    return@forEach
                }
                rule.regex.find(text)?.let { match ->
                    val phrase = match.value
                    val inSource = sourceText.contains(phrase.lowercase())
                    warnings.add(
                        ComplianceWarning(
                            location = location,
                            category = rule.category,
                            phrase = phrase,
                            message = if (inSource) {
                                "Appears verbatim in screenshot: \"$phrase\". Verify compliance before posting."
                            } else {
                                rule.explanation
                            },
                            fromScreenshot = inSource
                        )
                    )
                }
            }

            if (checkNumbers) {
                DOLLAR_REGEX.findAll(text).forEach { match ->
                    val number = match.groupValues[1].toDoubleOrNull()
                    if (number != null && allowedPrices.none { kotlin.math.abs(it - number) < 0.01 }) {
                        warnings.add(
                            ComplianceWarning(
                                location = location,
                                category = "Price Mismatch",
                                phrase = match.value,
                                message = if (allowedPrices.isEmpty()) {
                                    "Price \"${match.value}\" was not found in the screenshot."
                                } else {
                                    "Price \"${match.value}\" does not match extracted screenshot price (${extracted.price})."
                                },
                                fromScreenshot = false
                            )
                        )
                    }
                }
                PERCENT_REGEX.findAll(text).forEach { match ->
                    val raw = match.value.lowercase()
                    if (raw.contains("off") || raw.contains("discount")) {
                        val number = match.groupValues[1].toDoubleOrNull()
                        if (number != null && allowedPercents.none { kotlin.math.abs(it - number) < 0.5 }) {
                            warnings.add(
                                ComplianceWarning(
                                    location = location,
                                    category = "Discount Mismatch",
                                    phrase = match.value,
                                    message = "Discount \"${match.value}\" does not match screenshot discount (${extracted.discountPct.ifBlank { "none" }}).",
                                    fromScreenshot = false
                                )
                            )
                        }
                    }
                }
            }
        }

        // Flag verbatim restricted claims in extracted screenshot text itself
        RULES.forEach { rule ->
            if (rule.category != "Fake Urgency") {
                rule.regex.find(sourceText)?.let { match ->
                    warnings.add(
                        ComplianceWarning(
                            location = "Screenshot Text",
                            category = rule.category,
                            phrase = match.value,
                            message = "Screenshot contains \"${match.value}\". Double-check TikTok Shop policy before keeping it.",
                            fromScreenshot = true
                        )
                    )
                }
            }
        }

        slides.forEach { slide ->
            val loc = "Slide ${slide.index + 1} (${slide.type.label})"
            scanText(loc, listOf(slide.headline, slide.body, slide.bullets.joinToString(" ")).joinToString(" "))
        }

        alternativeHooks.forEachIndexed { i, hook ->
            scanText("Alt Hook ${i + 1}", hook)
        }

        scanText("Caption", captionPack.fullCaptionText())
        scanText("Pinned Comment", captionPack.pinnedComment, checkNumbers = false)

        return warnings.distinctBy { "${it.location}|${it.category}|${it.phrase.lowercase()}" }
    }

    private fun extractNumbers(text: String, regex: Regex): List<Double> {
        return regex.findAll(text).mapNotNull { it.groupValues[1].toDoubleOrNull() }.toList()
    }
}
