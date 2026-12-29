package com.example.data.local

import com.example.data.model.CaptionPack
import com.example.data.model.CarouselSlide
import com.example.data.model.ComplianceWarning
import com.example.data.model.ConfidenceLevel
import com.example.data.model.CropRegion
import com.example.data.model.ExtractedProductData
import com.example.data.model.ProductItem
import com.example.data.model.SLIDE_COUNT
import com.example.data.model.SlideType
import org.json.JSONArray
import org.json.JSONObject

object ProductJsonCodec {

    fun encodeExtracted(data: ExtractedProductData): String {
        val obj = JSONObject()
        obj.put("productName", data.productName)
        obj.put("brand", data.brand)
        obj.put("price", data.price)
        obj.put("originalPrice", data.originalPrice)
        obj.put("discountPct", data.discountPct)
        obj.put("rating", data.rating)
        obj.put("unitsSold", data.unitsSold)
        obj.put("features", JSONArray(data.features))
        obj.put("variants", JSONArray(data.variants))
        obj.put("badges", JSONArray(data.badges))
        obj.put(
            "cropRegion",
            JSONObject()
                .put("left", data.cropRegion.left.toDouble())
                .put("top", data.cropRegion.top.toDouble())
                .put("right", data.cropRegion.right.toDouble())
                .put("bottom", data.cropRegion.bottom.toDouble())
        )
        val confObj = JSONObject()
        data.confidences.forEach { (k, v) -> confObj.put(k, v.name) }
        obj.put("confidences", confObj)
        obj.put("editedFields", JSONArray(data.editedFields.toList()))
        return obj.toString()
    }

    fun decodeExtracted(raw: String): ExtractedProductData {
        if (raw.isBlank()) return ExtractedProductData()
        return runCatching {
            val obj = JSONObject(raw)
            val cropObj = obj.optJSONObject("cropRegion")
            val crop = if (cropObj != null) {
                CropRegion(
                    left = cropObj.optDouble("left", 0.05).toFloat(),
                    top = cropObj.optDouble("top", 0.06).toFloat(),
                    right = cropObj.optDouble("right", 0.95).toFloat(),
                    bottom = cropObj.optDouble("bottom", 0.56).toFloat()
                ).clamped()
            } else CropRegion()

            val confMap = mutableMapOf<String, ConfidenceLevel>()
            val confObj = obj.optJSONObject("confidences")
            if (confObj != null) {
                confObj.keys().forEach { key ->
                    val name = confObj.optString(key)
                    confMap[key] = runCatching { ConfidenceLevel.valueOf(name) }
                        .getOrElse { ConfidenceLevel.fromString(name) }
                }
            }

            ExtractedProductData(
                productName = obj.optString("productName"),
                brand = obj.optString("brand"),
                price = obj.optString("price"),
                originalPrice = obj.optString("originalPrice"),
                discountPct = obj.optString("discountPct"),
                rating = obj.optString("rating"),
                unitsSold = obj.optString("unitsSold"),
                features = obj.optJSONArray("features").toStringList(),
                variants = obj.optJSONArray("variants").toStringList(),
                badges = obj.optJSONArray("badges").toStringList(),
                cropRegion = crop,
                confidences = confMap,
                editedFields = obj.optJSONArray("editedFields").toStringList().toSet()
            )
        }.getOrDefault(ExtractedProductData())
    }

    fun encodeSlides(slides: List<CarouselSlide>): String {
        val arr = JSONArray()
        slides.forEach { s ->
            arr.put(
                JSONObject()
                    .put("index", s.index)
                    .put("type", s.type.name)
                    .put("kicker", s.kicker)
                    .put("headline", s.headline)
                    .put("body", s.body)
                    .put("bullets", JSONArray(s.bullets))
                    .put("customImagePath", s.customImagePath ?: "")
                    .put("useProductCrop", s.useProductCrop)
                    .put("hasAiImagery", s.hasAiImagery)
            )
        }
        return arr.toString()
    }

    fun decodeSlides(raw: String): List<CarouselSlide> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val parsed = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val rawType = o.optString("type")
                val safeType = runCatching { SlideType.valueOf(rawType) }
                    .getOrElse { SlideType.fromIndex(i) }
                val customPath = o.optString("customImagePath").ifBlank { null }
                CarouselSlide(
                    index = i,
                    type = safeType,
                    kicker = o.optString("kicker"),
                    headline = o.optString("headline"),
                    body = o.optString("body"),
                    bullets = o.optJSONArray("bullets").toStringList(),
                    customImagePath = customPath,
                    useProductCrop = o.optBoolean("useProductCrop", true),
                    hasAiImagery = o.optBoolean("hasAiImagery", false)
                )
            }
            // Seamlessly pad legacy 6-slide items up to 8 slides without losing edits
            if (parsed.size == SLIDE_COUNT) {
                parsed.mapIndexed { idx, s -> s.copy(index = idx, type = SlideType.fromIndex(idx)) }
            } else {
                val defaults = ProductItem.defaultEmptySlides()
                (0 until SLIDE_COUNT).map { idx ->
                    val existing = parsed.getOrNull(idx)
                    if (existing != null) existing.copy(index = idx, type = SlideType.fromIndex(idx))
                    else defaults[idx]
                }
            }
        }.getOrDefault(emptyList())
    }

    fun encodeStringList(items: List<String>): String = JSONArray(items).toString()

    fun decodeStringList(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        return runCatching { JSONArray(raw).toStringList() }.getOrDefault(emptyList())
    }

    fun encodeCaptionPack(pack: CaptionPack): String {
        return JSONObject()
            .put("hookLine", pack.hookLine)
            .put("benefitLines", JSONArray(pack.benefitLines))
            .put("ctaLine", pack.ctaLine)
            .put("hashtags", JSONArray(pack.hashtags))
            .put("pinnedComment", pack.pinnedComment)
            .put("checklistProductLink", pack.checklistProductLink)
            .put("checklistAiLabel", pack.checklistAiLabel)
            .put("checklistPinComment", pack.checklistPinComment)
            .toString()
    }

    fun decodeCaptionPack(raw: String): CaptionPack {
        if (raw.isBlank()) return CaptionPack()
        return runCatching {
            val o = JSONObject(raw)
            CaptionPack(
                hookLine = o.optString("hookLine"),
                benefitLines = o.optJSONArray("benefitLines").toStringList(),
                ctaLine = o.optString("ctaLine", "Tap the product link below."),
                hashtags = o.optJSONArray("hashtags").toStringList(),
                pinnedComment = o.optString("pinnedComment"),
                checklistProductLink = o.optBoolean("checklistProductLink", false),
                checklistAiLabel = o.optBoolean("checklistAiLabel", false),
                checklistPinComment = o.optBoolean("checklistPinComment", false)
            )
        }.getOrDefault(CaptionPack())
    }

    fun encodeWarnings(warnings: List<ComplianceWarning>): String {
        val arr = JSONArray()
        warnings.forEach { w ->
            arr.put(
                JSONObject()
                    .put("location", w.location)
                    .put("category", w.category)
                    .put("phrase", w.phrase)
                    .put("message", w.message)
                    .put("fromScreenshot", w.fromScreenshot)
            )
        }
        return arr.toString()
    }

    fun decodeWarnings(raw: String): List<ComplianceWarning> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                ComplianceWarning(
                    location = o.optString("location"),
                    category = o.optString("category"),
                    phrase = o.optString("phrase"),
                    message = o.optString("message"),
                    fromScreenshot = o.optBoolean("fromScreenshot", false)
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { idx ->
            optString(idx)?.takeIf { it.isNotBlank() }
        }
    }
}
