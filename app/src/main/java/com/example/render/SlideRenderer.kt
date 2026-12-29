package com.example.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.res.ResourcesCompat
import com.example.data.local.ImageStorageManager
import com.example.data.model.AspectRatioMode
import com.example.data.model.CarouselSlide
import com.example.data.model.CarouselTheme
import com.example.data.model.ProductItem
import com.example.data.model.SLIDE_COUNT
import com.example.data.model.SlideType
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Full-resolution 1080x1350 (4:5) / 1080x1920 (9:16) Android Canvas renderer for the 8-slide
 * TikTok slideshow format.
 *
 * - Slide 1 (HOOK) & Slide 8 (CTA) use the product screenshot crop as the FULL-BLEED background visual.
 * - Hook headline >= 90px at 1080px export width.
 * - Body / feature copy >= 54px at 1080px export width.
 * - Single idea per slide, high contrast backing panels, exact preview == export parity.
 */
object SlideRenderer {

    private val typefaceCache = ConcurrentHashMap<Int, Typeface>()

    private fun getFont(context: Context, resId: Int, fallbackBold: Boolean = false): Typeface {
        typefaceCache[resId]?.let { return it }
        val loaded = runCatching { ResourcesCompat.getFont(context, resId) }.getOrNull()
            ?: if (fallbackBold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        typefaceCache[resId] = loaded
        return loaded
    }

    fun renderSlide(
        context: Context,
        imageStorage: ImageStorageManager,
        product: ProductItem,
        slideIndex: Int,
        theme: CarouselTheme,
        ratio: AspectRatioMode,
        scale: Float = 1f
    ): Bitmap {
        val logicalW = ratio.widthPx.toFloat()
        val logicalH = ratio.heightPx.toFloat()
        val outW = (logicalW * scale).roundToInt().coerceAtLeast(1)
        val outH = (logicalH * scale).roundToInt().coerceAtLeast(1)

        val bitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(scale, scale)

        val slide = product.slides.getOrNull(slideIndex)
            ?: ProductItem.defaultEmptySlides(product.displayTitle).getOrElse(slideIndex) {
                CarouselSlide(slideIndex, SlideType.fromIndex(slideIndex))
            }

        val headlineFont = getFont(context, theme.headlineFontRes, fallbackBold = true)
        val bodyFont = getFont(context, theme.bodyFontRes, fallbackBold = false)
        val badgeFont = getFont(context, theme.badgeFontRes, fallbackBold = true)

        val heroPath = when {
            !slide.customImagePath.isNullOrBlank() -> slide.customImagePath
            slide.useProductCrop && product.cropUsable -> product.cropPath
            slide.useProductCrop && (slideIndex == 0 || slideIndex == 7) -> product.screenshotPath
            else -> null
        }
        val heroBitmap = imageStorage.loadBitmapSync(
            path = heroPath,
            maxDimension = if (scale >= 0.9f) 1440 else 760
        )

        try {
            when (slide.type) {
                SlideType.HOOK -> drawFullBleedHookSlide(
                    canvas, logicalW, logicalH, product, slide, heroBitmap,
                    theme, headlineFont, bodyFont, badgeFont
                )
                SlideType.PROBLEM -> {
                    drawBackground(canvas, logicalW, logicalH, theme, slideIndex)
                    drawHeaderBar(canvas, logicalW, slideIndex, slide.kicker, theme, badgeFont)
                    drawOneIdeaSlide(
                        canvas, logicalW, logicalH, ratio, product, slide, heroBitmap,
                        theme, headlineFont, bodyFont, badgeFont, accentLead = false
                    )
                }
                SlideType.TWIST -> {
                    drawBackground(canvas, logicalW, logicalH, theme, slideIndex)
                    drawHeaderBar(canvas, logicalW, slideIndex, slide.kicker, theme, badgeFont)
                    drawOneIdeaSlide(
                        canvas, logicalW, logicalH, ratio, product, slide, heroBitmap,
                        theme, headlineFont, bodyFont, badgeFont, accentLead = true
                    )
                }
                SlideType.FEATURE_1, SlideType.FEATURE_2, SlideType.FEATURE_3 -> {
                    drawBackground(canvas, logicalW, logicalH, theme, slideIndex)
                    drawHeaderBar(canvas, logicalW, slideIndex, slide.kicker, theme, badgeFont)
                    val featureNum = slide.index - 2 // 1, 2, 3
                    drawSingleFeatureSlide(
                        canvas, logicalW, logicalH, ratio, product, slide, heroBitmap,
                        featureNum, theme, headlineFont, bodyFont, badgeFont
                    )
                }
                SlideType.PROOF -> {
                    drawBackground(canvas, logicalW, logicalH, theme, slideIndex)
                    drawHeaderBar(canvas, logicalW, slideIndex, slide.kicker, theme, badgeFont)
                    drawProofSlide(
                        canvas, logicalW, logicalH, ratio, product, slide, heroBitmap,
                        theme, headlineFont, bodyFont, badgeFont
                    )
                }
                SlideType.CTA -> drawFullBleedCtaSlide(
                    canvas, logicalW, logicalH, product, slide, heroBitmap,
                    theme, headlineFont, bodyFont, badgeFont
                )
            }

            if (slideIndex in 0 until SLIDE_COUNT - 1) {
                drawSwipeIndicator(canvas, logicalW, logicalH, slideIndex, theme, badgeFont)
            }
        } finally {
            heroBitmap?.recycle()
        }

        return bitmap
    }

    // ---------- Slide 1: FULL-BLEED COMPARISON / SHOCK HOOK ----------

    private fun drawFullBleedHookSlide(
        canvas: Canvas,
        w: Float,
        h: Float,
        product: ProductItem,
        slide: CarouselSlide,
        hero: Bitmap?,
        theme: CarouselTheme,
        headlineFont: Typeface,
        bodyFont: Typeface,
        badgeFont: Typeface
    ) {
        // Full-bleed product screenshot crop background (no flat empty panel!)
        if (hero != null) {
            drawFullBleedImage(canvas, w, h, hero)
            // High-contrast top & bottom cinematic scrims so text pops effortlessly
            val topScrim = Paint().apply {
                shader = LinearGradient(
                    0f, 0f, 0f, h * 0.24f,
                    Color.argb(190, 8, 8, 12), Color.TRANSPARENT,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, w, h * 0.24f, topScrim)

            val bottomScrim = Paint().apply {
                shader = LinearGradient(
                    0f, h * 0.42f, 0f, h,
                    Color.TRANSPARENT, Color.argb(238, 8, 8, 12),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, h * 0.42f, w, h, bottomScrim)
        } else {
            drawBackground(canvas, w, h, theme, 0)
            val emptyLbl = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = badgeFont
                textSize = 30f
                color = withAlpha(theme.accentColor, 200)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(product.displayTitle.take(28), w / 2f, h * 0.36f, emptyLbl)
        }

        // Theme top edge stripe
        val stripe = Paint().apply { color = theme.accentColor }
        canvas.drawRect(0f, 0f, w, 14f, stripe)

        drawHeaderBar(canvas, w, 0, slide.kicker.ifBlank { "VS" }, theme, badgeFont)

        // Price pill anchored cleanly above the hook panel if extracted
        val pad = 56f
        val hookText = slide.headline.ifBlank { "Old way vs this" }
            .let { if (theme == CarouselTheme.LOUD_TIKTOK) it.uppercase() else it }

        val panelTop = h * 0.57f
        val panelRect = RectF(pad, panelTop, w - pad, h - 138f)

        if (product.extracted.price.isNotBlank()) {
            drawPricePill(
                canvas = canvas,
                left = pad,
                bottom = panelRect.top - 22f,
                price = product.extracted.price,
                originalPrice = product.extracted.originalPrice,
                discountPct = product.extracted.discountPct,
                theme = theme,
                badgeFont = badgeFont
            )
        }

        drawPanelCard(canvas, panelRect, theme, emphasizeBorder = true)

        // Minimum 90px bold hook headline!
        val innerX = panelRect.left + 44f
        val innerW = (panelRect.width() - 88f).toInt()
        val layout = buildFittedLayout(
            text = hookText,
            width = innerW,
            maxHeight = panelRect.height() - 72f,
            typeface = headlineFont,
            color = theme.textPrimaryColor,
            maxTextSize = 114f,
            minTextSize = 90f, // Hard visual rule: hook headline >= 90px at export size
            lineSpacingMult = 1.02f,
            maxLines = 4
        )
        canvas.save()
        canvas.translate(innerX, panelRect.centerY() - layout.height / 2f)
        layout.draw(canvas)
        canvas.restore()
    }

    // ---------- Slide 2 (PROBLEM) & Slide 3 (TWIST) ----------

    private fun drawOneIdeaSlide(
        canvas: Canvas,
        w: Float,
        h: Float,
        ratio: AspectRatioMode,
        product: ProductItem,
        slide: CarouselSlide,
        hero: Bitmap?,
        theme: CarouselTheme,
        headlineFont: Typeface,
        bodyFont: Typeface,
        badgeFont: Typeface,
        accentLead: Boolean
    ) {
        val pad = 56f
        val isTall = ratio == AspectRatioMode.STORY_9_16
        val panelTop = if (isTall) h * 0.17f else h * 0.15f
        val panelH = if (isTall) h * 0.41f else h * 0.45f
        val panelRect = RectF(pad, panelTop, w - pad, panelTop + panelH)

        if (accentLead) {
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.accentColor }
            canvas.drawRoundRect(panelRect, 28f, 28f, fill)
        } else {
            drawPanelCard(canvas, panelRect, theme)
        }

        val textColor = if (accentLead) theme.onAccentColor else theme.textPrimaryColor
        val headline = slide.headline.ifBlank {
            if (accentLead) "One swap changes everything." else "Still overpaying every month?"
        }.let { if (theme == CarouselTheme.LOUD_TIKTOK) it.uppercase() else it }

        val innerX = panelRect.left + 48f
        val innerW = (panelRect.width() - 96f).toInt()
        val hasBody = slide.body.isNotBlank()

        val hlLayout = buildFittedLayout(
            text = headline,
            width = innerW,
            maxHeight = panelRect.height() - (if (hasBody) 170f else 84f),
            typeface = headlineFont,
            color = textColor,
            maxTextSize = 96f,
            minTextSize = 66f,
            lineSpacingMult = 1.06f,
            maxLines = 4
        )
        val contentH = hlLayout.height + if (hasBody) 92f else 0f
        var curY = panelRect.centerY() - contentH / 2f
        canvas.save()
        canvas.translate(innerX, curY)
        hlLayout.draw(canvas)
        canvas.restore()

        if (hasBody) {
            curY += hlLayout.height + 28f
            val bodyLayout = buildFittedLayout(
                text = slide.body,
                width = innerW,
                maxHeight = panelRect.bottom - curY - 28f,
                typeface = bodyFont,
                color = if (accentLead) withAlpha(theme.onAccentColor, 225) else theme.textSecondaryColor,
                maxTextSize = 60f,
                minTextSize = 54f, // Hard visual rule: body >= 54px
                lineSpacingMult = 1.12f,
                maxLines = 2
            )
            canvas.save()
            canvas.translate(innerX, curY)
            bodyLayout.draw(canvas)
            canvas.restore()
        }

        // Framed product peek below
        val imgRect = RectF(pad, panelRect.bottom + 30f, w - pad, h - 140f)
        if (imgRect.height() >= 200f) {
            drawHeroImageCard(canvas, imgRect, hero, product.displayTitle, theme, headlineFont)
        }
    }

    // ---------- Slides 4, 5, 6: SINGLE FEATURE + CHECKMARK ----------

    private fun drawSingleFeatureSlide(
        canvas: Canvas,
        w: Float,
        h: Float,
        ratio: AspectRatioMode,
        product: ProductItem,
        slide: CarouselSlide,
        hero: Bitmap?,
        featureNum: Int,
        theme: CarouselTheme,
        headlineFont: Typeface,
        bodyFont: Typeface,
        badgeFont: Typeface
    ) {
        val pad = 56f
        val isTall = ratio == AspectRatioMode.STORY_9_16

        // Dominant product card on top
        val imgH = if (isTall) h * 0.45f else h * 0.40f
        val imgRect = RectF(pad, 152f, w - pad, 152f + imgH)
        drawHeroImageCard(canvas, imgRect, hero, product.displayTitle, theme, headlineFont)

        // Single bold checkmark feature card below
        val panelRect = RectF(pad, imgRect.bottom + 30f, w - pad, h - 140f)
        drawPanelCard(canvas, panelRect, theme, emphasizeBorder = true)

        val badgeCx = panelRect.left + 84f
        val badgeCy = panelRect.top + 88f
        val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.accentColor }
        canvas.drawCircle(badgeCx, badgeCy, 42f, circlePaint)
        drawCheckmark(canvas, badgeCx, badgeCy, 26f, theme.onAccentColor)

        val numPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = badgeFont
            textSize = 32f
            letterSpacing = 0.08f
            color = theme.accentColor
        }
        canvas.drawText("FEATURE 0$featureNum", badgeCx + 66f, badgeCy + 11f, numPaint)

        val headline = slide.headline.ifBlank {
            product.extracted.features.getOrNull(featureNum - 1) ?: "Feature $featureNum"
        }.let { if (theme == CarouselTheme.LOUD_TIKTOK) it.uppercase() else it }

        val innerX = panelRect.left + 44f
        val innerW = (panelRect.width() - 88f).toInt()
        val hlTop = panelRect.top + 160f
        val hasBody = slide.body.isNotBlank()

        val hlLayout = buildFittedLayout(
            text = headline,
            width = innerW,
            maxHeight = panelRect.bottom - hlTop - (if (hasBody) 120f else 40f),
            typeface = headlineFont,
            color = theme.textPrimaryColor,
            maxTextSize = 90f,
            minTextSize = 58f,
            lineSpacingMult = 1.06f,
            maxLines = 3
        )
        canvas.save()
        canvas.translate(innerX, hlTop)
        hlLayout.draw(canvas)
        canvas.restore()

        if (hasBody) {
            val by = hlTop + hlLayout.height + 24f
            if (panelRect.bottom - by >= 64f) {
                val bl = buildFittedLayout(
                    text = slide.body,
                    width = innerW,
                    maxHeight = panelRect.bottom - by - 24f,
                    typeface = bodyFont,
                    color = theme.textSecondaryColor,
                    maxTextSize = 56f,
                    minTextSize = 54f,
                    lineSpacingMult = 1.12f,
                    maxLines = 2
                )
                canvas.save()
                canvas.translate(innerX, by)
                bl.draw(canvas)
                canvas.restore()
            }
        }
    }

    // ---------- Slide 7: PROOF (or WHO THIS IS FOR) ----------

    private fun drawProofSlide(
        canvas: Canvas,
        w: Float,
        h: Float,
        ratio: AspectRatioMode,
        product: ProductItem,
        slide: CarouselSlide,
        hero: Bitmap?,
        theme: CarouselTheme,
        headlineFont: Typeface,
        bodyFont: Typeface,
        badgeFont: Typeface
    ) {
        val pad = 56f
        val isTall = ratio == AspectRatioMode.STORY_9_16
        val hasProof = product.extracted.hasProof
        var curY = 160f

        if (hasProof) {
            val tiles = mutableListOf<Pair<String, String>>()
            if (product.extracted.rating.isNotBlank()) tiles.add("RATING" to product.extracted.rating)
            if (product.extracted.unitsSold.isNotBlank()) tiles.add("SOLD" to product.extracted.unitsSold)
            if (product.extracted.discountPct.isNotBlank()) tiles.add("DISCOUNT" to product.extracted.discountPct)
            product.extracted.badges.take(1).forEach { tiles.add("BADGE" to it) }

            val headline = slide.headline.ifBlank { "Verified stats" }
                .let { if (theme == CarouselTheme.LOUD_TIKTOK) it.uppercase() else it }
            val hlColor = if (theme == CarouselTheme.LOUD_TIKTOK) Color.WHITE else theme.textPrimaryColor
            val hl = buildFittedLayout(
                headline, (w - pad * 2).toInt(), 180f, headlineFont, hlColor,
                84f, 58f, 1.04f, 2
            )
            canvas.save()
            canvas.translate(pad, curY)
            hl.draw(canvas)
            canvas.restore()
            curY += hl.height + 34f

            val gap = 22f
            val cols = if (tiles.size == 1) 1 else 2
            val tileW = (w - pad * 2 - gap * (cols - 1)) / cols
            val tileH = if (isTall) 250f else 210f

            tiles.take(4).forEachIndexed { idx, (label, value) ->
                val col = idx % cols
                val row = idx / cols
                val tx = pad + col * (tileW + gap)
                val ty = curY + row * (tileH + gap)
                val rect = RectF(tx, ty, tx + tileW, ty + tileH)
                drawPanelCard(canvas, rect, theme, emphasizeBorder = idx == 0)

                val lp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = badgeFont
                    textSize = 26f
                    letterSpacing = 0.08f
                    color = theme.accentColor
                }
                canvas.drawText(label, rect.left + 32f, rect.top + 56f, lp)

                val vl = buildFittedLayout(
                    value, (rect.width() - 64f).toInt(), rect.height() - 90f,
                    headlineFont, theme.textPrimaryColor, 72f, 54f, 1.04f, 2
                )
                canvas.save()
                canvas.translate(rect.left + 32f, rect.top + 78f)
                vl.draw(canvas)
                canvas.restore()
            }
            val rows = ((min(tiles.size, 4) + cols - 1) / cols).coerceAtLeast(1)
            curY += rows * (tileH + gap) + 18f
        } else {
            val panelRect = RectF(pad, curY, w - pad, curY + (if (isTall) 460f else 380f))
            drawPanelCard(canvas, panelRect, theme, emphasizeBorder = true)
            val tag = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = badgeFont
                textSize = 28f
                letterSpacing = 0.08f
                color = theme.accentColor
            }
            canvas.drawText("WHO THIS IS FOR", panelRect.left + 44f, panelRect.top + 72f, tag)
            val text = slide.headline.ifBlank { "Who this is for" }
                .let { if (theme == CarouselTheme.LOUD_TIKTOK) it.uppercase() else it }
            val layout = buildFittedLayout(
                text, (panelRect.width() - 88f).toInt(), panelRect.height() - 130f,
                headlineFont, theme.textPrimaryColor, 90f, 58f, 1.06f, 3
            )
            canvas.save()
            canvas.translate(panelRect.left + 44f, panelRect.top + 104f)
            layout.draw(canvas)
            canvas.restore()
            curY = panelRect.bottom + 30f
        }

        val imgRect = RectF(pad, max(curY, h - 140f - (if (isTall) 460f else 300f)), w - pad, h - 140f)
        if (imgRect.height() >= 180f) {
            drawHeroImageCard(canvas, imgRect, hero, product.displayTitle, theme, headlineFont)
        }
    }

    // ---------- Slide 8: FULL-BLEED CTA ----------

    private fun drawFullBleedCtaSlide(
        canvas: Canvas,
        w: Float,
        h: Float,
        product: ProductItem,
        slide: CarouselSlide,
        hero: Bitmap?,
        theme: CarouselTheme,
        headlineFont: Typeface,
        bodyFont: Typeface,
        badgeFont: Typeface
    ) {
        if (hero != null) {
            drawFullBleedImage(canvas, w, h, hero)
            val topScrim = Paint().apply {
                shader = LinearGradient(
                    0f, 0f, 0f, h * 0.22f,
                    Color.argb(185, 8, 8, 12), Color.TRANSPARENT,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, w, h * 0.22f, topScrim)

            val bottomScrim = Paint().apply {
                shader = LinearGradient(
                    0f, h * 0.38f, 0f, h,
                    Color.TRANSPARENT, Color.argb(242, 8, 8, 12),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, h * 0.38f, w, h, bottomScrim)
        } else {
            drawBackground(canvas, w, h, theme, 7)
        }

        val stripe = Paint().apply { color = theme.accentColor }
        canvas.drawRect(0f, 0f, w, 14f, stripe)

        drawHeaderBar(canvas, w, 7, slide.kicker.ifBlank { "SHOP" }, theme, badgeFont)

        val pad = 56f
        val panelRect = RectF(pad, h * 0.56f, w - pad, h - 68f)
        drawPanelCard(canvas, panelRect, theme, emphasizeBorder = true)

        val innerX = panelRect.left + 44f
        val innerW = (panelRect.width() - 88f).toInt()
        var curY = panelRect.top + 42f

        if (product.extracted.price.isNotBlank()) {
            val pricePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = headlineFont
                textSize = 72f
                color = theme.accentColor
            }
            canvas.drawText(product.extracted.price, innerX, curY + 62f, pricePaint)
            val pw = pricePaint.measureText(product.extracted.price)
            if (product.extracted.originalPrice.isNotBlank()) {
                val origPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = bodyFont
                    textSize = 48f
                    color = theme.textSecondaryColor
                    isStrikeThruText = true
                }
                canvas.drawText(product.extracted.originalPrice, innerX + pw + 24f, curY + 58f, origPaint)
            }
            curY += 88f
        }

        val headline = slide.headline.ifBlank { "Tap the product link below" }
            .let { if (theme == CarouselTheme.LOUD_TIKTOK) it.uppercase() else it }

        val btnH = 108f
        val btnRect = RectF(innerX, panelRect.bottom - 38f - btnH, panelRect.right - 44f, panelRect.bottom - 38f)

        val hlLayout = buildFittedLayout(
            text = headline,
            width = innerW,
            maxHeight = (btnRect.top - curY - 24f).coerceAtLeast(90f),
            typeface = headlineFont,
            color = theme.textPrimaryColor,
            maxTextSize = 84f,
            minTextSize = 56f,
            lineSpacingMult = 1.04f,
            maxLines = 3
        )
        canvas.save()
        canvas.translate(innerX, curY)
        hlLayout.draw(canvas)
        canvas.restore()

        val btnPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.accentColor }
        canvas.drawRoundRect(btnRect, 20f, 20f, btnPaint)
        val btnText = "LINK BELOW  ↓"
        val btPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = badgeFont
            textSize = 42f
            letterSpacing = 0.06f
            color = theme.onAccentColor
        }
        drawCenteredTextY(canvas, btnText, btnRect.centerX() - btPaint.measureText(btnText) / 2f, btnRect.centerY(), btPaint)
    }

    // ---------- Shared Canvas Primitives ----------

    private fun drawBackground(canvas: Canvas, w: Float, h: Float, theme: CarouselTheme, slideIndex: Int) {
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        bgPaint.shader = LinearGradient(0f, 0f, w, h, theme.bgColor, theme.bgSecondaryColor, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        val glow = Paint(Paint.ANTI_ALIAS_FLAG)
        glow.shader = RadialGradient(
            if (slideIndex % 2 == 0) w * 0.85f else w * 0.15f, h * 0.22f, w * 0.7f,
            withAlpha(theme.accentColor, if (theme.isDark) 42 else 36), Color.TRANSPARENT, Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, glow)

        val deco = Paint(Paint.ANTI_ALIAS_FLAG)
        when (theme) {
            CarouselTheme.BOLD_COMMERCE -> {
                deco.color = theme.accentColor
                canvas.drawRect(0f, 0f, w, 14f, deco)
            }
            CarouselTheme.CLEAN_BEAUTY -> {
                deco.style = Paint.Style.STROKE
                deco.strokeWidth = 3f
                deco.color = withAlpha(theme.accentColor, 90)
                canvas.drawRoundRect(RectF(28f, 28f, w - 28f, h - 28f), 32f, 32f, deco)
            }
            CarouselTheme.DARK_PREMIUM -> {
                deco.style = Paint.Style.STROKE
                deco.strokeWidth = 2.5f
                deco.color = withAlpha(theme.accentColor, 145)
                canvas.drawRect(32f, 32f, w - 32f, h - 32f, deco)
            }
            CarouselTheme.LOUD_TIKTOK -> {
                deco.color = theme.accentSecondaryColor
                canvas.drawRect(0f, 0f, w, 12f, deco)
                deco.color = theme.accentColor
                canvas.drawRect(0f, 12f, w, 24f, deco)
            }
        }
    }

    private fun drawHeaderBar(
        canvas: Canvas,
        w: Float,
        slideIndex: Int,
        kicker: String,
        theme: CarouselTheme,
        badgeFont: Typeface
    ) {
        val topY = 58f
        val padX = 56f
        val pillH = 60f

        val kickerText = kicker.ifBlank { SlideType.fromIndex(slideIndex).label }.uppercase()
        val kPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = badgeFont
            textSize = 28f
            letterSpacing = 0.08f
            color = theme.pillTextColor
        }
        val kRect = RectF(padX, topY, padX + kPaint.measureText(kickerText) + 48f, topY + pillH)
        canvas.drawRoundRect(kRect, 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.pillBgColor })
        drawCenteredTextY(canvas, kickerText, kRect.left + 24f, kRect.centerY(), kPaint)

        val countText = "${slideIndex + 1}/$SLIDE_COUNT"
        val cPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = badgeFont
            textSize = 30f
            color = Color.WHITE
        }
        val cW = cPaint.measureText(countText) + 46f
        val cRect = RectF(w - padX - cW, topY, w - padX, topY + pillH)
        canvas.drawRoundRect(cRect, 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCC0D0D12.toInt() })
        canvas.drawRoundRect(
            cRect, 14f, 14f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2f
                color = 0x55FFFFFF
            }
        )
        drawCenteredTextY(canvas, countText, cRect.left + 23f, cRect.centerY(), cPaint)
    }

    private fun drawSwipeIndicator(
        canvas: Canvas,
        w: Float,
        h: Float,
        slideIndex: Int,
        theme: CarouselTheme,
        badgeFont: Typeface
    ) {
        val text = "SWIPE  →"
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = badgeFont
            textSize = 28f
            letterSpacing = 0.09f
            color = theme.onAccentColor
        }
        val pillW = paint.measureText(text) + 52f
        val pillH = 58f
        val rect = RectF(w - 56f - pillW, h - 52f - pillH, w - 56f, h - 52f)
        canvas.drawRoundRect(rect, 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.accentColor })
        drawCenteredTextY(canvas, text, rect.left + 26f, rect.centerY(), paint)

        // 8 crisp progress dots
        val dotY = rect.centerY()
        var dotX = 64f
        for (i in 0 until SLIDE_COUNT) {
            val active = i == slideIndex
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (active) theme.accentColor else 0x66FFFFFF
            }
            if (active) {
                canvas.drawRoundRect(RectF(dotX - 6f, dotY - 7f, dotX + 18f, dotY + 7f), 7f, 7f, p)
                dotX += 36f
            } else {
                canvas.drawCircle(dotX, dotY, 6f, p)
                dotX += 26f
            }
        }
    }

    private fun drawFullBleedImage(canvas: Canvas, w: Float, h: Float, bmp: Bitmap) {
        val scale = max(w / bmp.width, h / bmp.height)
        val drawW = bmp.width * scale
        val drawH = bmp.height * scale
        val dst = RectF((w - drawW) / 2f, (h - drawH) / 2f, (w + drawW) / 2f, (h + drawH) / 2f)
        canvas.drawBitmap(bmp, null, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    }

    private fun drawPanelCard(
        canvas: Canvas,
        rect: RectF,
        theme: CarouselTheme,
        emphasizeBorder: Boolean = false
    ) {
        val radius = if (theme == CarouselTheme.DARK_PREMIUM) 14f else 28f
        canvas.drawRoundRect(rect, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.panelColor })
        canvas.drawRoundRect(
            rect, radius, radius,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = if (emphasizeBorder) 4.5f else 2.5f
                color = if (emphasizeBorder) theme.accentColor else withAlpha(theme.panelBorderColor, 180)
            }
        )
    }

    private fun drawHeroImageCard(
        canvas: Canvas,
        rect: RectF,
        hero: Bitmap?,
        productName: String,
        theme: CarouselTheme,
        headlineFont: Typeface
    ) {
        val radius = if (theme == CarouselTheme.DARK_PREMIUM) 14f else 28f
        val clip = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(clip)
        canvas.drawRect(rect, Paint().apply { color = if (theme.isDark) 0xFF1A1A22.toInt() else 0xFFF2ECEC.toInt() })

        if (hero != null && hero.width > 0 && hero.height > 0) {
            val scale = max(rect.width() / hero.width, rect.height() / hero.height)
            val dw = hero.width * scale
            val dh = hero.height * scale
            val dst = RectF(rect.centerX() - dw / 2f, rect.centerY() - dh / 2f, rect.centerX() + dw / 2f, rect.centerY() + dh / 2f)
            canvas.drawBitmap(hero, null, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        } else {
            val name = productName.ifBlank { "Product Photo" }
            val layout = buildFittedLayout(
                name, (rect.width() - 96f).toInt(), rect.height() - 60f,
                headlineFont, theme.textPrimaryColor, 58f, 44f, 1.08f, 3,
                alignment = Layout.Alignment.ALIGN_CENTER
            )
            canvas.save()
            canvas.translate(rect.left + 48f, rect.centerY() - layout.height / 2f)
            layout.draw(canvas)
            canvas.restore()
        }
        canvas.restore()

        canvas.drawRoundRect(
            rect, radius, radius,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2.5f
                color = withAlpha(theme.panelBorderColor, 175)
            }
        )
    }

    private fun drawPricePill(
        canvas: Canvas,
        left: Float,
        bottom: Float,
        price: String,
        originalPrice: String,
        discountPct: String,
        theme: CarouselTheme,
        badgeFont: Typeface
    ) {
        val pPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = badgeFont
            textSize = 54f
            color = theme.onAccentColor
        }
        val extra = if (discountPct.isNotBlank()) "  $discountPct" else ""
        val dPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = badgeFont
            textSize = 30f
            color = withAlpha(theme.onAccentColor, 220)
        }
        val w = pPaint.measureText(price) + (if (extra.isNotEmpty()) dPaint.measureText(extra) else 0f) + 60f
        val rect = RectF(left, bottom - 88f, left + w, bottom)
        canvas.drawRoundRect(rect, 16f, 16f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.accentColor })
        drawCenteredTextY(canvas, price, rect.left + 28f, rect.centerY(), pPaint)
        if (extra.isNotEmpty()) {
            drawCenteredTextY(canvas, extra, rect.left + 28f + pPaint.measureText(price), rect.centerY(), dPaint)
        }
        if (originalPrice.isNotBlank()) {
            val oPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = badgeFont
                textSize = 30f
                color = Color.WHITE
                isStrikeThruText = true
            }
            val oRect = RectF(rect.right + 16f, rect.centerY() - 28f, rect.right + 16f + oPaint.measureText(originalPrice) + 32f, rect.centerY() + 28f)
            canvas.drawRoundRect(oRect, 12f, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCC0D0D12.toInt() })
            drawCenteredTextY(canvas, originalPrice, oRect.left + 16f, oRect.centerY(), oPaint)
        }
    }

    private fun drawCheckmark(canvas: Canvas, cx: Float, cy: Float, size: Float, color: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = 8f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val path = Path().apply {
            moveTo(cx - size * 0.55f, cy + size * 0.05f)
            lineTo(cx - size * 0.12f, cy + size * 0.45f)
            lineTo(cx + size * 0.58f, cy - size * 0.42f)
        }
        canvas.drawPath(path, paint)
    }

    private fun drawCenteredTextY(canvas: Canvas, text: String, x: Float, centerY: Float, paint: Paint) {
        val fm = paint.fontMetrics
        canvas.drawText(text, x, centerY - (fm.ascent + fm.descent) / 2f, paint)
    }

    private fun buildFittedLayout(
        text: String,
        width: Int,
        maxHeight: Float,
        typeface: Typeface,
        color: Int,
        maxTextSize: Float,
        minTextSize: Float,
        lineSpacingMult: Float,
        maxLines: Int,
        alignment: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL
    ): StaticLayout {
        var size = maxTextSize
        var layout = buildStaticLayout(text, width, typeface, color, size, lineSpacingMult, maxLines, alignment)
        while (layout.height > maxHeight && size > minTextSize) {
            size = (size - 4f).coerceAtLeast(minTextSize)
            layout = buildStaticLayout(text, width, typeface, color, size, lineSpacingMult, maxLines, alignment)
        }
        return layout
    }

    private fun buildStaticLayout(
        text: String,
        width: Int,
        typeface: Typeface,
        color: Int,
        textSize: Float,
        lineSpacingMult: Float,
        maxLines: Int,
        alignment: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL
    ): StaticLayout {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            this.color = color
            this.textSize = textSize
        }
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, width.coerceAtLeast(40))
            .setAlignment(alignment)
            .setLineSpacing(0f, lineSpacingMult)
            .setIncludePad(false)
            .setMaxLines(maxLines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        return Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
    }
}
