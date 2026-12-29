package com.example.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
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
import com.example.data.model.SlideType
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * High-resolution Android Canvas slide rendering engine.
 * Used identically for live preview and full-resolution 1080px PNG exports
 * so what the user sees is pixel-exact to what downloads.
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

    /**
     * Renders a single slide bitmap at logical 1080x1350 (4:5) or 1080x1920 (9:16),
     * scaled uniformly by [scale] (1.0f = full PNG export resolution).
     */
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

        // Load hero image (custom replacement image overrides product crop)
        val heroPath = when {
            !slide.customImagePath.isNullOrBlank() -> slide.customImagePath
            slide.useProductCrop && product.cropUsable -> product.cropPath
            else -> null
        }
        val heroBitmap = imageStorage.loadBitmapSync(
            path = heroPath,
            maxDimension = if (scale >= 0.9f) 1400 else 720
        )

        try {
            drawBackground(canvas, logicalW, logicalH, theme, slideIndex)
            drawHeaderBar(canvas, logicalW, slideIndex, slide.kicker, theme, badgeFont)

            when (slide.type) {
                SlideType.HOOK -> drawHookSlide(
                    canvas, logicalW, logicalH, ratio, product, slide, heroBitmap,
                    theme, headlineFont, bodyFont, badgeFont
                )
                SlideType.PROBLEM -> drawProblemSlide(
                    canvas, logicalW, logicalH, ratio, product, slide, heroBitmap,
                    theme, headlineFont, bodyFont, badgeFont
                )
                SlideType.FEATURES -> drawFeaturesSlide(
                    canvas, logicalW, logicalH, ratio, product, slide, heroBitmap,
                    theme, headlineFont, bodyFont, badgeFont
                )
                SlideType.PROOF -> drawProofOrAudienceSlide(
                    canvas, logicalW, logicalH, ratio, product, slide, heroBitmap,
                    theme, headlineFont, bodyFont, badgeFont
                )
                SlideType.OBJECTION -> drawObjectionSlide(
                    canvas, logicalW, logicalH, ratio, product, slide, heroBitmap,
                    theme, headlineFont, bodyFont, badgeFont
                )
                SlideType.CTA -> drawCtaSlide(
                    canvas, logicalW, logicalH, ratio, product, slide, heroBitmap,
                    theme, headlineFont, bodyFont, badgeFont
                )
            }

            if (slideIndex in 0..4) {
                drawSwipeIndicator(canvas, logicalW, logicalH, slideIndex, theme, badgeFont)
            }
        } finally {
            heroBitmap?.recycle()
        }

        return bitmap
    }

    // ---------- Background & Chrome ----------

    private fun drawBackground(
        canvas: Canvas,
        w: Float,
        h: Float,
        theme: CarouselTheme,
        slideIndex: Int
    ) {
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        bgPaint.shader = LinearGradient(
            0f, 0f, w, h,
            theme.bgColor, theme.bgSecondaryColor,
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        // Subtle atmospheric glow per theme
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val cx = if (slideIndex % 2 == 0) w * 0.82f else w * 0.2f
        val cy = h * 0.22f
        glowPaint.shader = RadialGradient(
            cx, cy, w * 0.72f,
            withAlpha(theme.accentColor, if (theme.isDark) 52 else 46),
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, glowPaint)

        // Theme-specific architectural accents
        val decoPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        when (theme) {
            CarouselTheme.BOLD_COMMERCE -> {
                decoPaint.color = withAlpha(theme.accentColor, 22)
                decoPaint.strokeWidth = 3f
                var x = -h
                while (x < w + h) {
                    canvas.drawLine(x, 0f, x + h * 0.45f, h, decoPaint)
                    x += 96f
                }
                // Crisp outer bar accent
                val barPaint = Paint().apply { color = theme.accentColor }
                canvas.drawRect(0f, 0f, w, 14f, barPaint)
            }
            CarouselTheme.CLEAN_BEAUTY -> {
                // Soft organic blush ring + hairline editorial frame
                decoPaint.style = Paint.Style.STROKE
                decoPaint.strokeWidth = 3f
                decoPaint.color = withAlpha(theme.accentColor, 75)
                canvas.drawRoundRect(RectF(28f, 28f, w - 28f, h - 28f), 42f, 42f, decoPaint)
                decoPaint.style = Paint.Style.FILL
                decoPaint.color = withAlpha(theme.accentSecondaryColor, 95)
                canvas.drawCircle(w * 0.92f, h * 0.9f, 260f, decoPaint)
            }
            CarouselTheme.DARK_PREMIUM -> {
                // Luxury gold hairline frame & subtle corner diamonds
                decoPaint.style = Paint.Style.STROKE
                decoPaint.strokeWidth = 2.5f
                decoPaint.color = withAlpha(theme.accentColor, 140)
                canvas.drawRect(34f, 34f, w - 34f, h - 34f, decoPaint)
                decoPaint.strokeWidth = 1f
                decoPaint.color = withAlpha(theme.accentColor, 65)
                canvas.drawRect(48f, 48f, w - 48f, h - 48f, decoPaint)
            }
            CarouselTheme.LOUD_TIKTOK -> {
                // Chromatic cyan & crimson edge stripes
                val stripeCyan = Paint().apply { color = theme.accentSecondaryColor }
                val stripeRed = Paint().apply { color = theme.accentColor }
                canvas.drawRect(0f, 0f, w, 14f, stripeCyan)
                canvas.drawRect(0f, 14f, w, 26f, stripeRed)
                decoPaint.style = Paint.Style.FILL
                decoPaint.color = withAlpha(theme.accentColor, 38)
                canvas.drawCircle(w * 0.08f, h * 0.92f, 280f, decoPaint)
                decoPaint.color = withAlpha(theme.accentSecondaryColor, 26)
                canvas.drawCircle(w * 0.94f, h * 0.14f, 220f, decoPaint)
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
        val topY = 64f
        val padX = 64f

        // Kicker pill (left)
        val kickerText = kicker.ifBlank { SlideType.fromIndex(slideIndex).label }.uppercase()
        val kPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = badgeFont
            textSize = 28f
            letterSpacing = 0.08f
            color = theme.pillTextColor
        }
        val kWidth = kPaint.measureText(kickerText)
        val pillH = 60f
        val pillRect = RectF(padX, topY, padX + kWidth + 48f, topY + pillH)
        val pillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.pillBgColor
        }
        canvas.drawRoundRect(pillRect, 30f, 30f, pillBg)
        drawCenteredTextY(canvas, kickerText, pillRect.left + 24f, pillRect.centerY(), kPaint)

        // Slide counter pill 1/6 (right)
        val countText = "${slideIndex + 1}/6"
        val cPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = badgeFont
            textSize = 30f
            color = if (theme == CarouselTheme.LOUD_TIKTOK) Color.WHITE else theme.textPrimaryColor
        }
        val cWidth = cPaint.measureText(countText)
        val cRect = RectF(w - padX - cWidth - 48f, topY, w - padX, topY + pillH)
        val cBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (theme == CarouselTheme.LOUD_TIKTOK) {
                0xCC141418.toInt()
            } else {
                withAlpha(theme.panelColor, 225)
            }
        }
        canvas.drawRoundRect(cRect, 30f, 30f, cBg)
        val cBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            color = withAlpha(theme.panelBorderColor, 180)
        }
        canvas.drawRoundRect(cRect, 30f, 30f, cBorder)
        drawCenteredTextY(canvas, countText, cRect.left + 24f, cRect.centerY(), cPaint)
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
        val tw = paint.measureText(text)
        val pillW = tw + 52f
        val pillH = 58f
        val rect = RectF(w - 64f - pillW, h - 54f - pillH, w - 64f, h - 54f)
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.accentColor
        }
        canvas.drawRoundRect(rect, 29f, 29f, bg)
        drawCenteredTextY(canvas, text, rect.left + 26f, rect.centerY(), paint)

        // Subtle progress dots on bottom left
        val dotY = rect.centerY()
        var dotX = 72f
        for (i in 0..5) {
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (i == slideIndex) theme.accentColor else withAlpha(
                    if (theme == CarouselTheme.LOUD_TIKTOK) Color.WHITE else theme.textSecondaryColor,
                    110
                )
            }
            canvas.drawCircle(dotX, dotY, if (i == slideIndex) 9f else 6f, dotPaint)
            dotX += 28f
        }
    }

    // ---------- Slide 1: HOOK ----------

    private fun drawHookSlide(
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
        val pad = 64f
        val isTall = ratio == AspectRatioMode.STORY_9_16
        val imageTop = 152f
        val imageHeight = if (isTall) h * 0.56f else h * 0.51f
        val imageRect = RectF(pad, imageTop, w - pad, imageTop + imageHeight)

        drawHeroImageCard(canvas, imageRect, hero, product.displayTitle, theme, headlineFont)

        // Price badge overlay (ONLY if visible/extracted)
        if (product.extracted.price.isNotBlank()) {
            drawPriceBadge(
                canvas = canvas,
                anchorLeft = imageRect.left + 26f,
                anchorBottom = imageRect.bottom - 26f,
                price = product.extracted.price,
                originalPrice = product.extracted.originalPrice,
                discountPct = product.extracted.discountPct,
                theme = theme,
                badgeFont = badgeFont
            )
        }

        // High-contrast headline panel below hero
        val panelTop = imageRect.bottom + 26f
        val panelBottom = h - 134f
        val panelRect = RectF(pad, panelTop, w - pad, panelBottom)
        drawPanelCard(canvas, panelRect, theme)

        val innerX = panelRect.left + 44f
        val innerW = (panelRect.width() - 88f).toInt().coerceAtLeast(100)
        var curY = panelRect.top + 42f

        val headline = slide.headline.ifBlank { product.displayTitle }
            .let { if (theme == CarouselTheme.LOUD_TIKTOK) it.uppercase() else it }

        val hlSize = if (isTall) 92f else 78f
        val hlUsed = drawFittedTextBlock(
            canvas = canvas,
            text = headline,
            x = innerX,
            y = curY,
            width = innerW,
            maxHeight = (panelRect.bottom - curY - (if (slide.body.isNotBlank()) 110f else 24f)).coerceAtLeast(80f),
            typeface = headlineFont,
            color = theme.textPrimaryColor,
            maxTextSize = hlSize,
            minTextSize = 54f,
            lineSpacingMult = 1.04f,
            maxLines = 3
        )
        curY += hlUsed + 20f

        if (slide.body.isNotBlank() && panelRect.bottom - curY >= 56f) {
            drawFittedTextBlock(
                canvas = canvas,
                text = slide.body,
                x = innerX,
                y = curY,
                width = innerW,
                maxHeight = panelRect.bottom - curY - 24f,
                typeface = bodyFont,
                color = theme.textSecondaryColor,
                maxTextSize = 50f,
                minTextSize = 48f, // Hard requirement: min 48px body text
                lineSpacingMult = 1.15f,
                maxLines = 3
            )
        }
    }

    // ---------- Slide 2: PROBLEM ----------

    private fun drawProblemSlide(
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
        val pad = 64f
        val isTall = ratio == AspectRatioMode.STORY_9_16
        var curY = 166f

        val headline = slide.headline.ifBlank { "Here's the problem" }
            .let { if (theme == CarouselTheme.LOUD_TIKTOK) it.uppercase() else it }

        val hlColor = if (theme == CarouselTheme.LOUD_TIKTOK) Color.WHITE else theme.textPrimaryColor
        val hlUsed = drawFittedTextBlock(
            canvas, headline, pad, curY, (w - pad * 2).toInt(),
            maxHeight = if (isTall) 320f else 240f,
            typeface = headlineFont,
            color = hlColor,
            maxTextSize = if (isTall) 86f else 76f,
            minTextSize = 54f,
            lineSpacingMult = 1.06f,
            maxLines = 3
        )
        curY += hlUsed + 32f

        // Accent bar
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.accentColor }
        canvas.drawRoundRect(RectF(pad, curY, pad + 120f, curY + 12f), 6f, 6f, barPaint)
        curY += 46f

        // Main backing panel for body copy (min 48px)
        val thumbH = if (isTall) 460f else 310f
        val panelBottom = h - 146f - thumbH - 32f
        val panelRect = RectF(pad, curY, w - pad, max(curY + 340f, panelBottom))
        drawPanelCard(canvas, panelRect, theme)

        val bodyText = slide.body.ifBlank {
            "Finding a reliable option that actually fits everyday use shouldn't take hours of guessing."
        }
        drawFittedTextBlock(
            canvas = canvas,
            text = bodyText,
            x = panelRect.left + 48f,
            y = panelRect.top + 52f,
            width = (panelRect.width() - 96f).toInt(),
            maxHeight = panelRect.height() - 104f,
            typeface = bodyFont,
            color = theme.textPrimaryColor,
            maxTextSize = 56f,
            minTextSize = 48f,
            lineSpacingMult = 1.24f,
            maxLines = 7
        )

        // Framed product peek below panel
        val imgRect = RectF(pad, panelRect.bottom + 32f, w - pad, h - 140f)
        if (imgRect.height() >= 180f) {
            drawHeroImageCard(canvas, imgRect, hero, product.displayTitle, theme, headlineFont)
        }
    }

    // ---------- Slide 3: FEATURES ----------

    private fun drawFeaturesSlide(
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
        val pad = 64f
        val isTall = ratio == AspectRatioMode.STORY_9_16
        var curY = 160f

        val headline = slide.headline.ifBlank { "Key features" }
            .let { if (theme == CarouselTheme.LOUD_TIKTOK) it.uppercase() else it }
        val hlColor = if (theme == CarouselTheme.LOUD_TIKTOK) Color.WHITE else theme.textPrimaryColor

        val hlUsed = drawFittedTextBlock(
            canvas, headline, pad, curY, (w - pad * 2).toInt(),
            maxHeight = 200f,
            typeface = headlineFont,
            color = hlColor,
            maxTextSize = if (isTall) 84f else 74f,
            minTextSize = 52f,
            lineSpacingMult = 1.05f,
            maxLines = 2
        )
        curY += hlUsed + 28f

        val features = slide.bullets.ifEmpty { product.extracted.features }
            .filter { it.isNotBlank() }
            .take(3)
            .ifEmpty { listOf("Add key features in the Fields tab") }

        val cardGap = 24f
        val reservedImgH = if (isTall) 380f else 220f
        val availableListH = (h - 144f - reservedImgH - 28f - curY).coerceAtLeast(480f)
        val cardH = ((availableListH - cardGap * (features.size - 1)) / features.size).coerceIn(145f, 225f)

        features.forEach { feat ->
            val rect = RectF(pad, curY, w - pad, curY + cardH)
            drawPanelCard(canvas, rect, theme)

            // Checkmark badge circle
            val cx = rect.left + 64f
            val cy = rect.centerY()
            val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.accentColor }
            canvas.drawCircle(cx, cy, 34f, badgePaint)
            drawCheckmark(canvas, cx, cy, 22f, theme.onAccentColor)

            // Feature text (min 48px)
            val tx = rect.left + 124f
            val tw = (rect.right - 36f - tx).toInt().coerceAtLeast(100)
            val layout = buildStaticLayout(
                feat, tw, bodyFont, theme.textPrimaryColor,
                52f, 1.12f, 2
            )
            val finalLayout = if (layout.height > rect.height() - 28f) {
                buildStaticLayout(feat, tw, bodyFont, theme.textPrimaryColor, 48f, 1.08f, 3)
            } else layout
            val ty = rect.centerY() - finalLayout.height / 2f
            canvas.save()
            canvas.translate(tx, ty)
            finalLayout.draw(canvas)
            canvas.restore()

            curY += cardH + cardGap
        }

        val imgTop = max(curY + 8f, h - 140f - reservedImgH)
        val imgRect = RectF(pad, imgTop, w - pad, h - 140f)
        if (imgRect.height() >= 150f) {
            drawHeroImageCard(canvas, imgRect, hero, product.displayTitle, theme, headlineFont)
        }
    }

    // ---------- Slide 4: PROOF (or WHO THIS IS FOR) ----------

    private fun drawProofOrAudienceSlide(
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
        val pad = 64f
        val isTall = ratio == AspectRatioMode.STORY_9_16
        val hasProof = product.extracted.hasProof
        var curY = 160f

        val defaultHeadline = if (hasProof) "What buyers see" else "Who this is for"
        val headline = slide.headline.ifBlank { defaultHeadline }
            .let { if (theme == CarouselTheme.LOUD_TIKTOK) it.uppercase() else it }
        val hlColor = if (theme == CarouselTheme.LOUD_TIKTOK) Color.WHITE else theme.textPrimaryColor

        val hlUsed = drawFittedTextBlock(
            canvas, headline, pad, curY, (w - pad * 2).toInt(),
            maxHeight = 200f,
            typeface = headlineFont,
            color = hlColor,
            maxTextSize = if (isTall) 82f else 72f,
            minTextSize = 52f,
            lineSpacingMult = 1.06f,
            maxLines = 2
        )
        curY += hlUsed + 32f

        if (hasProof) {
            // Render real verified proof tiles ONLY from extracted screenshot fields
            val tiles = mutableListOf<Pair<String, String>>()
            if (product.extracted.rating.isNotBlank()) tiles.add("RATING" to product.extracted.rating)
            if (product.extracted.unitsSold.isNotBlank()) tiles.add("SOLD" to product.extracted.unitsSold)
            if (product.extracted.discountPct.isNotBlank()) tiles.add("DISCOUNT" to product.extracted.discountPct)
            product.extracted.badges.take(2).forEach { badge ->
                tiles.add("BADGE" to badge)
            }

            val cols = 2
            val gap = 24f
            val tileW = (w - pad * 2 - gap) / cols
            val tileH = if (isTall) 235f else 195f

            tiles.take(4).forEachIndexed { idx, (label, value) ->
                val col = idx % cols
                val row = idx / cols
                val tx = pad + col * (tileW + gap)
                val ty = curY + row * (tileH + gap)
                val rect = RectF(tx, ty, tx + tileW, ty + tileH)
                drawPanelCard(canvas, rect, theme, emphasizeBorder = idx == 0)

                val lblPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = badgeFont
                    textSize = 26f
                    letterSpacing = 0.08f
                    color = theme.accentColor
                }
                canvas.drawText(label, rect.left + 32f, rect.top + 56f, lblPaint)

                drawFittedTextBlock(
                    canvas = canvas,
                    text = value,
                    x = rect.left + 32f,
                    y = rect.top + 78f,
                    width = (rect.width() - 64f).toInt(),
                    maxHeight = rect.height() - 96f,
                    typeface = headlineFont,
                    color = theme.textPrimaryColor,
                    maxTextSize = 60f,
                    minTextSize = 48f,
                    lineSpacingMult = 1.04f,
                    maxLines = 2
                )
            }
            val rows = ((min(tiles.size, 4) + 1) / 2).coerceAtLeast(1)
            curY += rows * (tileH + gap) + 16f

            if (slide.body.isNotBlank()) {
                val noteRect = RectF(pad, curY, w - pad, min(curY + 210f, h - 148f - 220f))
                if (noteRect.height() >= 120f) {
                    drawPanelCard(canvas, noteRect, theme)
                    drawFittedTextBlock(
                        canvas, slide.body, noteRect.left + 38f, noteRect.top + 32f,
                        (noteRect.width() - 76f).toInt(), noteRect.height() - 64f,
                        bodyFont, theme.textPrimaryColor, 50f, 48f, 1.15f, 3
                    )
                    curY = noteRect.bottom + 24f
                }
            }
        } else {
            // NO proof extracted: cleanly render "Who this is for"
            val points = slide.bullets.filter { it.isNotBlank() }.take(3)
                .ifEmpty {
                    listOf(
                        "Shoppers comparing practical everyday options",
                        "Anyone looking for clear features before buying",
                        "Fans of ${product.displayTitle.take(28)}"
                    )
                }
            val gap = 24f
            val cardH = if (isTall) 185f else 155f
            points.forEach { point ->
                val rect = RectF(pad, curY, w - pad, curY + cardH)
                drawPanelCard(canvas, rect, theme)
                val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.accentColor }
                canvas.drawCircle(rect.left + 52f, rect.centerY(), 16f, dotPaint)
                val layout = buildStaticLayout(
                    point, (rect.width() - 126f).toInt(),
                    bodyFont, theme.textPrimaryColor, 48f, 1.12f, 2
                )
                canvas.save()
                canvas.translate(rect.left + 92f, rect.centerY() - layout.height / 2f)
                layout.draw(canvas)
                canvas.restore()
                curY += cardH + gap
            }
        }

        val imgRect = RectF(pad, max(curY + 8f, h - 140f - (if (isTall) 380f else 240f)), w - pad, h - 140f)
        if (imgRect.height() >= 150f) {
            drawHeroImageCard(canvas, imgRect, hero, product.displayTitle, theme, headlineFont)
        }
    }

    // ---------- Slide 5: OBJECTION KILLER ----------

    private fun drawObjectionSlide(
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
        val pad = 64f
        val isTall = ratio == AspectRatioMode.STORY_9_16
        var curY = 174f

        // Quote/question header card
        val qText = slide.headline.ifBlank { "Is it actually worth it?" }
            .let { if (theme == CarouselTheme.LOUD_TIKTOK) it.uppercase() else it }

        val qRect = RectF(pad, curY, w - pad, curY + (if (isTall) 340f else 270f))
        val qPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.accentColor }
        canvas.drawRoundRect(qRect, 34f, 34f, qPaint)

        val qTagPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = badgeFont
            textSize = 28f
            letterSpacing = 0.08f
            color = withAlpha(theme.onAccentColor, 210)
        }
        canvas.drawText("HONEST ANSWER", qRect.left + 44f, qRect.top + 62f, qTagPaint)

        drawFittedTextBlock(
            canvas = canvas,
            text = qText,
            x = qRect.left + 44f,
            y = qRect.top + 86f,
            width = (qRect.width() - 88f).toInt(),
            maxHeight = qRect.height() - 114f,
            typeface = headlineFont,
            color = theme.onAccentColor,
            maxTextSize = 72f,
            minTextSize = 52f,
            lineSpacingMult = 1.06f,
            maxLines = 3
        )
        curY = qRect.bottom + 36f

        // Answer panel
        val imgSpace = if (isTall) 420f else 260f
        val ansRect = RectF(pad, curY, w - pad, h - 144f - imgSpace - 30f)
        drawPanelCard(canvas, ansRect, theme)

        val bodyText = slide.body.ifBlank {
            "Check the exact product specs, variants, and buyer reviews directly on the listing before ordering."
        }
        drawFittedTextBlock(
            canvas = canvas,
            text = bodyText,
            x = ansRect.left + 48f,
            y = ansRect.top + 52f,
            width = (ansRect.width() - 96f).toInt(),
            maxHeight = ansRect.height() - 104f,
            typeface = bodyFont,
            color = theme.textPrimaryColor,
            maxTextSize = 56f,
            minTextSize = 48f,
            lineSpacingMult = 1.24f,
            maxLines = 7
        )

        val imgRect = RectF(pad, ansRect.bottom + 30f, w - pad, h - 140f)
        if (imgRect.height() >= 160f) {
            drawHeroImageCard(canvas, imgRect, hero, product.displayTitle, theme, headlineFont)
        }
    }

    // ---------- Slide 6: CTA ----------

    private fun drawCtaSlide(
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
        val pad = 64f
        val isTall = ratio == AspectRatioMode.STORY_9_16
        val imgHeight = if (isTall) h * 0.45f else h * 0.40f
        val imgRect = RectF(pad, 152f, w - pad, 152f + imgHeight)
        drawHeroImageCard(canvas, imgRect, hero, product.displayTitle, theme, headlineFont)

        // Verified deal badge strip ONLY if screenshot actually contained a deal badge
        val dealBadge = if (product.extracted.hasDealBadge) product.extracted.badges.firstOrNull() else null
        if (!dealBadge.isNullOrBlank()) {
            val dpPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = badgeFont
                textSize = 28f
                color = theme.onAccentColor
            }
            val dw = dpPaint.measureText(dealBadge.uppercase())
            val dRect = RectF(imgRect.left + 24f, imgRect.top + 24f, imgRect.left + 24f + dw + 48f, imgRect.top + 82f)
            val dBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.accentColor }
            canvas.drawRoundRect(dRect, 29f, 29f, dBg)
            drawCenteredTextY(canvas, dealBadge.uppercase(), dRect.left + 24f, dRect.centerY(), dpPaint)
        }

        val panelRect = RectF(pad, imgRect.bottom + 28f, w - pad, h - 76f)
        drawPanelCard(canvas, panelRect, theme, emphasizeBorder = true)

        var curY = panelRect.top + 44f
        val innerX = panelRect.left + 44f
        val innerW = (panelRect.width() - 88f).toInt()

        // Price reminder if extracted
        if (product.extracted.price.isNotBlank()) {
            val pricePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = headlineFont
                textSize = 68f
                color = theme.accentColor
            }
            val priceText = product.extracted.price
            canvas.drawText(priceText, innerX, curY + 58f, pricePaint)
            val pw = pricePaint.measureText(priceText)

            if (product.extracted.originalPrice.isNotBlank()) {
                val origPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = bodyFont
                    textSize = 48f
                    color = theme.textSecondaryColor
                    isStrikeThruText = true
                }
                canvas.drawText(product.extracted.originalPrice, innerX + pw + 24f, curY + 56f, origPaint)
            }
            curY += 86f
        }

        val headline = slide.headline.ifBlank { "Tap the product link below" }
            .let { if (theme == CarouselTheme.LOUD_TIKTOK) it.uppercase() else it }

        val hlUsed = drawFittedTextBlock(
            canvas, headline, innerX, curY, innerW,
            maxHeight = 220f,
            typeface = headlineFont,
            color = theme.textPrimaryColor,
            maxTextSize = 72f,
            minTextSize = 52f,
            lineSpacingMult = 1.06f,
            maxLines = 3
        )
        curY += hlUsed + 20f

        if (slide.body.isNotBlank() && panelRect.bottom - curY >= 170f) {
            drawFittedTextBlock(
                canvas, slide.body, innerX, curY, innerW,
                maxHeight = panelRect.bottom - curY - 134f,
                typeface = bodyFont,
                color = theme.textSecondaryColor,
                maxTextSize = 48f,
                minTextSize = 48f,
                lineSpacingMult = 1.15f,
                maxLines = 2
            )
        }

        // Bold CTA button visual pointing down to TikTok product link
        val btnH = 104f
        val btnRect = RectF(innerX, panelRect.bottom - 36f - btnH, panelRect.right - 44f, panelRect.bottom - 36f)
        val btnPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.accentColor }
        canvas.drawRoundRect(btnRect, 26f, 26f, btnPaint)

        val btnText = "LINK BELOW  ↓"
        val btPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = badgeFont
            textSize = 40f
            letterSpacing = 0.06f
            color = theme.onAccentColor
        }
        val btw = btPaint.measureText(btnText)
        drawCenteredTextY(canvas, btnText, btnRect.centerX() - btw / 2f, btnRect.centerY(), btPaint)
    }

    // ---------- Reusable Drawing Primitives ----------

    private fun drawPanelCard(
        canvas: Canvas,
        rect: RectF,
        theme: CarouselTheme,
        emphasizeBorder: Boolean = false
    ) {
        val radius = if (theme == CarouselTheme.DARK_PREMIUM) 16f else 34f
        // Subtle elevation shadow
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(if (theme.isDark) 80 else 28, 0, 0, 0)
        }
        canvas.drawRoundRect(
            RectF(rect.left, rect.top + 8f, rect.right, rect.bottom + 10f),
            radius, radius, shadowPaint
        )

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.panelColor }
        canvas.drawRoundRect(rect, radius, radius, fillPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = if (emphasizeBorder) 5f else 3f
            color = if (emphasizeBorder) theme.accentColor else withAlpha(theme.panelBorderColor, 175)
        }
        canvas.drawRoundRect(rect, radius, radius, borderPaint)
    }

    private fun drawHeroImageCard(
        canvas: Canvas,
        rect: RectF,
        hero: Bitmap?,
        productName: String,
        theme: CarouselTheme,
        headlineFont: Typeface
    ) {
        val radius = if (theme == CarouselTheme.DARK_PREMIUM) 16f else 36f
        val clipPath = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }

        canvas.save()
        canvas.clipPath(clipPath)

        // Neutral backing behind image
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (theme.isDark) 0xFF1E2028.toInt() else 0xFFF3EFEF.toInt()
        }
        canvas.drawRect(rect, bgPaint)

        if (hero != null && hero.width > 0 && hero.height > 0) {
            val scale = max(rect.width() / hero.width, rect.height() / hero.height)
            val drawW = hero.width * scale
            val drawH = hero.height * scale
            val left = rect.centerX() - drawW / 2f
            val top = rect.centerY() - drawH / 2f
            val dst = RectF(left, top, left + drawW, top + drawH)
            val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(hero, null, dst, imgPaint)

            // Very light bottom scrim for badge contrast
            val scrim = Paint().apply {
                shader = LinearGradient(
                    0f, rect.bottom - 140f, 0f, rect.bottom,
                    Color.TRANSPARENT, Color.argb(120, 0, 0, 0),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(rect.left, rect.bottom - 140f, rect.right, rect.bottom, scrim)
        } else {
            // Clean unusable-crop placeholder panel with product name
            val grad = Paint().apply {
                shader = LinearGradient(
                    rect.left, rect.top, rect.right, rect.bottom,
                    withAlpha(theme.accentColor, 48),
                    withAlpha(theme.panelColor, 240),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(rect, grad)

            val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = headlineFont
                textSize = 26f
                letterSpacing = 0.1f
                color = theme.accentColor
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("REPLACE IMAGE IN STUDIO", rect.centerX(), rect.centerY() - 56f, labelPaint)

            val name = productName.ifBlank { "Product Photo" }
            val layout = buildStaticLayout(
                name, (rect.width() - 96f).toInt(),
                headlineFont, theme.textPrimaryColor, 58f, 1.08f, 3,
                alignment = Layout.Alignment.ALIGN_CENTER
            )
            canvas.save()
            canvas.translate(rect.left + 48f, rect.centerY() - 24f)
            layout.draw(canvas)
            canvas.restore()
        }

        canvas.restore()

        // Crisp outer frame stroke
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = withAlpha(theme.panelBorderColor, 190)
        }
        canvas.drawRoundRect(rect, radius, radius, border)
    }

    private fun drawPriceBadge(
        canvas: Canvas,
        anchorLeft: Float,
        anchorBottom: Float,
        price: String,
        originalPrice: String,
        discountPct: String,
        theme: CarouselTheme,
        badgeFont: Typeface
    ) {
        val pPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = badgeFont
            textSize = 52f
            color = theme.onAccentColor
        }
        val pw = pPaint.measureText(price)
        val extraDiscount = if (discountPct.isNotBlank()) "  $discountPct" else ""
        val dPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = badgeFont
            textSize = 30f
            color = withAlpha(theme.onAccentColor, 220)
        }
        val dw = if (extraDiscount.isNotEmpty()) dPaint.measureText(extraDiscount) else 0f

        val badgeH = 92f
        val badgeW = pw + dw + 64f
        val rect = RectF(anchorLeft, anchorBottom - badgeH, anchorLeft + badgeW, anchorBottom)
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.accentColor }
        canvas.drawRoundRect(rect, 24f, 24f, bg)

        drawCenteredTextY(canvas, price, rect.left + 30f, rect.centerY(), pPaint)
        if (extraDiscount.isNotEmpty()) {
            drawCenteredTextY(canvas, extraDiscount, rect.left + 30f + pw, rect.centerY(), dPaint)
        }

        if (originalPrice.isNotBlank()) {
            val oPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = badgeFont
                textSize = 28f
                color = Color.WHITE
                isStrikeThruText = true
            }
            val ow = oPaint.measureText(originalPrice)
            val oRect = RectF(anchorLeft, rect.top - 52f, anchorLeft + ow + 32f, rect.top - 10f)
            val oBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCC0D0E12.toInt() }
            canvas.drawRoundRect(oRect, 14f, 14f, oBg)
            drawCenteredTextY(canvas, originalPrice, oRect.left + 16f, oRect.centerY(), oPaint)
        }
    }

    private fun drawCheckmark(canvas: Canvas, cx: Float, cy: Float, size: Float, color: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = 7f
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

    private fun drawCenteredTextY(
        canvas: Canvas,
        text: String,
        x: Float,
        centerY: Float,
        paint: Paint
    ) {
        val fm = paint.fontMetrics
        val baseline = centerY - (fm.ascent + fm.descent) / 2f
        canvas.drawText(text, x, baseline, paint)
    }

    private fun drawFittedTextBlock(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        width: Int,
        maxHeight: Float,
        typeface: Typeface,
        color: Int,
        maxTextSize: Float,
        minTextSize: Float,
        lineSpacingMult: Float,
        maxLines: Int
    ): Float {
        var size = maxTextSize
        var layout = buildStaticLayout(text, width, typeface, color, size, lineSpacingMult, maxLines)
        while (layout.height > maxHeight && size > minTextSize) {
            size = (size - 4f).coerceAtLeast(minTextSize)
            layout = buildStaticLayout(text, width, typeface, color, size, lineSpacingMult, maxLines)
        }
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
        return layout.height.toFloat()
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
