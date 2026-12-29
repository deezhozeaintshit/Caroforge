package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CaptionPack
import com.example.data.model.CarouselSlide
import com.example.data.model.CopyTone
import com.example.data.model.ExtractedProductData
import com.example.data.model.PostingPlanGenerator
import com.example.data.model.ProcessingStatus
import com.example.data.model.ProductItem
import com.example.data.model.SLIDE_COUNT
import com.example.data.model.SlideType
import com.example.data.model.WORD_BUDGET_LIMIT
import com.example.ui.InspectorTab
import com.example.ui.StudioUiState
import com.example.ui.theme.ForgeAmberBg
import com.example.ui.theme.ForgeBorder
import com.example.ui.theme.ForgeCrimson
import com.example.ui.theme.ForgeEmerald
import com.example.ui.theme.ForgeObsidian
import com.example.ui.theme.ForgeSurface
import com.example.ui.theme.ForgeSurfaceElevated
import com.example.ui.theme.ForgeSurfaceHigh
import com.example.ui.theme.ForgeTextMuted
import com.example.ui.theme.ForgeTextPrimary
import com.example.ui.theme.ForgeTextSecondary
import com.example.ui.theme.ForgeYellow
import com.example.ui.theme.ForgeYellowOn

@Composable
fun InspectorPane(
    product: ProductItem?,
    allProducts: List<ProductItem>,
    uiState: StudioUiState,
    onSelectInspectorTab: (InspectorTab) -> Unit,
    onSelectTone: (CopyTone) -> Unit,
    onUpdateExtracted: (String?, (ExtractedProductData) -> ExtractedProductData) -> Unit,
    onGenerateCarousel: () -> Unit,
    onUpdateSlide: (Int, (CarouselSlide) -> CarouselSlide) -> Unit,
    onRegenerateSlide: (Int) -> Unit,
    onRegenerateHooks: () -> Unit,
    onSwapHook: (String) -> Unit,
    onResetSlideImage: (Int) -> Unit,
    onUpdateCaption: ((CaptionPack) -> CaptionPack) -> Unit,
    onCopyCaption: () -> Unit,
    onCopyText: (String, String) -> Unit,
    forcedTab: InspectorTab? = null,
    showTabStrip: Boolean = true,
    modifier: Modifier = Modifier
) {
    val activeTab = forcedTab ?: uiState.inspectorTab

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ForgeSurface)
    ) {
        if (showTabStrip) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ForgeObsidian)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                InspectorTabChip("Fields", activeTab == InspectorTab.FIELDS) {
                    onSelectInspectorTab(InspectorTab.FIELDS)
                }
                InspectorTabChip("Copy & Hooks", activeTab == InspectorTab.COPY_HOOKS) {
                    onSelectInspectorTab(InspectorTab.COPY_HOOKS)
                }
                if (forcedTab == null) {
                    InspectorTabChip("Caption", activeTab == InspectorTab.CAPTION) {
                        onSelectInspectorTab(InspectorTab.CAPTION)
                    }
                }
            }
            HorizontalDivider(color = ForgeBorder)
        }

        if (product == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Select a product in the queue to inspect extracted fields, hooks, slides, and posting plan.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ForgeTextSecondary
                )
            }
            return@Column
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (product.status == ProcessingStatus.ERROR) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ForgeAmberBg,
                    border = BorderStroke(1.dp, ForgeYellow.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Screenshot could not be read automatically. Enter fields below and tap Build 8 Slides manually.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ForgeYellow,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }

            when (activeTab) {
                InspectorTab.FIELDS -> FieldsTabContent(
                    product = product,
                    isGenerating = uiState.isRegeneratingCopy,
                    onUpdateExtracted = onUpdateExtracted,
                    onGenerateCarousel = onGenerateCarousel
                )
                InspectorTab.COPY_HOOKS -> CopyAndHooksTabContent(
                    product = product,
                    uiState = uiState,
                    onSelectTone = onSelectTone,
                    onGenerateAll = onGenerateCarousel,
                    onRegenerateSlide = onRegenerateSlide,
                    onRegenerateHooks = onRegenerateHooks,
                    onSwapHook = onSwapHook,
                    onUpdateSlide = onUpdateSlide,
                    onResetSlideImage = onResetSlideImage
                )
                InspectorTab.CAPTION -> CaptionTabContent(
                    product = product,
                    allProducts = allProducts,
                    onUpdateCaption = onUpdateCaption,
                    onCopyCaption = onCopyCaption,
                    onCopyText = onCopyText
                )
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun InspectorTabChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) ForgeYellow else ForgeSurfaceElevated,
        border = BorderStroke(1.dp, if (selected) ForgeYellow else ForgeBorder)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) ForgeYellowOn else ForgeTextSecondary,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            maxLines = 1
        )
    }
}

@Composable
private fun FieldsTabContent(
    product: ProductItem,
    isGenerating: Boolean,
    onUpdateExtracted: (String?, (ExtractedProductData) -> ExtractedProductData) -> Unit,
    onGenerateCarousel: () -> Unit
) {
    val ext = product.extracted
    if (ext.lowConfidenceCount > 0) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = ForgeAmberBg,
            border = BorderStroke(1.dp, ForgeYellow.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "${ext.lowConfidenceCount} field(s) marked \"check this\". Your edits always win over AI extraction.",
                style = MaterialTheme.typography.bodySmall,
                color = ForgeYellow,
                modifier = Modifier.padding(14.dp)
            )
        }
    }

    ConfidenceField(
        label = "Product name",
        value = ext.productName,
        confidence = ext.confidenceOf("productName"),
        isEdited = ext.isEdited("productName"),
        onValueChange = { v -> onUpdateExtracted("productName") { it.copy(productName = v) } }
    )
    ConfidenceField(
        label = "Brand / store",
        value = ext.brand,
        confidence = ext.confidenceOf("brand"),
        isEdited = ext.isEdited("brand"),
        onValueChange = { v -> onUpdateExtracted("brand") { it.copy(brand = v) } }
    )

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ConfidenceField(
            label = "Price",
            value = ext.price,
            confidence = ext.confidenceOf("price"),
            isEdited = ext.isEdited("price"),
            placeholder = "$19.99",
            onValueChange = { v -> onUpdateExtracted("price") { it.copy(price = v) } },
            modifier = Modifier.weight(1f)
        )
        ConfidenceField(
            label = "Original price",
            value = ext.originalPrice,
            confidence = ext.confidenceOf("originalPrice"),
            isEdited = ext.isEdited("originalPrice"),
            placeholder = "$34.99",
            onValueChange = { v -> onUpdateExtracted("originalPrice") { it.copy(originalPrice = v) } },
            modifier = Modifier.weight(1f)
        )
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ConfidenceField(
            label = "Discount %",
            value = ext.discountPct,
            confidence = ext.confidenceOf("discountPct"),
            isEdited = ext.isEdited("discountPct"),
            placeholder = "40% off",
            onValueChange = { v -> onUpdateExtracted("discountPct") { it.copy(discountPct = v) } },
            modifier = Modifier.weight(1f)
        )
        ConfidenceField(
            label = "Rating",
            value = ext.rating,
            confidence = ext.confidenceOf("rating"),
            isEdited = ext.isEdited("rating"),
            placeholder = "4.8",
            onValueChange = { v -> onUpdateExtracted("rating") { it.copy(rating = v) } },
            modifier = Modifier.weight(1f)
        )
    }

    ConfidenceField(
        label = "Units sold",
        value = ext.unitsSold,
        confidence = ext.confidenceOf("unitsSold"),
        isEdited = ext.isEdited("unitsSold"),
        placeholder = "12.3K sold",
        onValueChange = { v -> onUpdateExtracted("unitsSold") { it.copy(unitsSold = v) } }
    )

    ConfidenceField(
        label = "Key features (one per line)",
        value = ext.features.joinToString("\n"),
        confidence = ext.confidenceOf("features"),
        isEdited = ext.isEdited("features"),
        singleLine = false,
        minLines = 3,
        placeholder = "Visible feature bullets only",
        onValueChange = { v ->
            onUpdateExtracted("features") {
                it.copy(features = v.lines().map { l -> l.trim() }.filter { l -> l.isNotBlank() })
            }
        }
    )

    ConfidenceField(
        label = "Colors / variants",
        value = ext.variants.joinToString(", "),
        confidence = ext.confidenceOf("variants"),
        isEdited = ext.isEdited("variants"),
        placeholder = "Black, Cream, Sage",
        onValueChange = { v ->
            onUpdateExtracted("variants") {
                it.copy(variants = v.split(",").map { s -> s.trim() }.filter { s -> s.isNotBlank() })
            }
        }
    )

    ConfidenceField(
        label = "Deal / shipping badges",
        value = ext.badges.joinToString(", "),
        confidence = ext.confidenceOf("badges"),
        isEdited = ext.isEdited("badges"),
        placeholder = "Free shipping, Flash deal",
        onValueChange = { v ->
            onUpdateExtracted("badges") {
                it.copy(badges = v.split(",").map { s -> s.trim() }.filter { s -> s.isNotBlank() })
            }
        }
    )

    Button(
        onClick = onGenerateCarousel,
        enabled = !isGenerating,
        colors = ButtonDefaults.buttonColors(
            containerColor = ForgeYellow,
            contentColor = ForgeYellowOn,
            disabledContainerColor = ForgeSurfaceHigh,
            disabledContentColor = ForgeTextMuted
        ),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .testTag("build_carousel_button")
    ) {
        if (isGenerating) {
            CircularProgressIndicator(color = ForgeYellow, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Building 8 slides…", style = MaterialTheme.typography.labelLarge)
        } else {
            Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Build / Regenerate 8 Slides", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun CopyAndHooksTabContent(
    product: ProductItem,
    uiState: StudioUiState,
    onSelectTone: (CopyTone) -> Unit,
    onGenerateAll: () -> Unit,
    onRegenerateSlide: (Int) -> Unit,
    onRegenerateHooks: () -> Unit,
    onSwapHook: (String) -> Unit,
    onUpdateSlide: (Int, (CarouselSlide) -> CarouselSlide) -> Unit,
    onResetSlideImage: (Int) -> Unit
) {
    val activeIdx = uiState.selectedSlideIndex.coerceIn(0, SLIDE_COUNT - 1)
    val slideType = SlideType.fromIndex(activeIdx)
    val slide = product.slides.getOrNull(activeIdx)
        ?: ProductItem.defaultEmptySlides(product.displayTitle)[activeIdx]
    val activeHookText = product.slides.firstOrNull()?.headline?.trim().orEmpty()

    // Live <50-Word Budget Meter
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = ForgeSurfaceElevated,
        border = BorderStroke(1.dp, if (product.isOverWordBudget) ForgeCrimson.copy(alpha = 0.65f) else ForgeBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("ON-SLIDE WORD BUDGET", style = MaterialTheme.typography.labelSmall, color = ForgeTextSecondary)
                WordBudgetPill(product.totalOnSlideWords)
            }
            LinearProgressIndicator(
                progress = { (product.totalOnSlideWords.toFloat() / WORD_BUDGET_LIMIT.toFloat()).coerceIn(0f, 1f) },
                color = if (product.isOverWordBudget) ForgeCrimson else ForgeYellow,
                trackColor = ForgeSurfaceHigh,
                strokeCap = StrokeCap.Round,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
            )
            Text(
                text = "Hard rule: under $WORD_BUDGET_LIMIT total words across all 8 slides. Captions don't count.",
                style = MaterialTheme.typography.bodySmall,
                color = if (product.isOverWordBudget) ForgeCrimson else ForgeTextMuted
            )
        }
    }

    // Tone selector
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("COPY TONE", style = MaterialTheme.typography.labelSmall, color = ForgeTextSecondary)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CopyTone.entries.forEach { tone ->
                val active = uiState.defaultTone == tone
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelectTone(tone) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (active) ForgeYellow else ForgeSurfaceElevated,
                    border = BorderStroke(1.dp, if (active) ForgeYellow else ForgeBorder)
                ) {
                    Text(
                        text = tone.displayName,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        color = if (active) ForgeYellowOn else ForgeTextPrimary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        maxLines = 1
                    )
                }
            }
        }
    }

    Button(
        onClick = onGenerateAll,
        enabled = !uiState.isRegeneratingCopy,
        colors = ButtonDefaults.buttonColors(
            containerColor = ForgeSurfaceHigh,
            contentColor = ForgeTextPrimary,
            disabledContainerColor = ForgeSurfaceElevated,
            disabledContentColor = ForgeTextMuted
        ),
        border = BorderStroke(1.dp, ForgeBorder),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
    ) {
        if (uiState.isRegeneratingCopy) {
            CircularProgressIndicator(color = ForgeYellow, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text("Regenerating & checking budget…", style = MaterialTheme.typography.labelLarge)
        } else {
            Icon(Icons.Rounded.Refresh, null, tint = ForgeYellow, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Regenerate 8 Slides (${uiState.defaultTone.displayName})", style = MaterialTheme.typography.labelLarge)
        }
    }

    // Active Slide Editor
    HorizontalDivider(color = ForgeBorder)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text(
                text = "SLIDE ${activeIdx + 1}/$SLIDE_COUNT — ${slideType.label}",
                style = MaterialTheme.typography.labelMedium,
                color = ForgeYellow,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "${slide.wordCount}w used • target max ${slideType.maxWordsHint}w",
                style = MaterialTheme.typography.labelSmall,
                color = ForgeTextMuted
            )
        }
        TextButton(onClick = { onRegenerateSlide(activeIdx) }, enabled = !uiState.isRegeneratingSlide) {
            if (uiState.isRegeneratingSlide) {
                CircularProgressIndicator(color = ForgeYellow, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
            } else {
                Icon(Icons.Rounded.AutoFixHigh, null, tint = ForgeYellow, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Regen", color = ForgeYellow, style = MaterialTheme.typography.labelLarge)
            }
        }
    }

    StyledInputField("Kicker tag", slide.kicker) { v ->
        onUpdateSlide(activeIdx) { it.copy(kicker = v) }
    }
    StyledInputField(
        label = if (activeIdx == 0) "Comparison / shock hook (max 6 words)" else "Headline (max ${slideType.maxWordsHint} words)",
        value = slide.headline,
        singleLine = false,
        minLines = 2
    ) { v ->
        onUpdateSlide(activeIdx) { it.copy(headline = v) }
    }
    StyledInputField("Optional subline (leave empty to save words)", slide.body, singleLine = false, minLines = 2) { v ->
        onUpdateSlide(activeIdx) { it.copy(body = v) }
    }

    // Per-slide AI imagery toggle & reset image
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = ForgeSurfaceElevated,
        border = BorderStroke(1.dp, ForgeBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("AI-generated imagery used", style = MaterialTheme.typography.titleSmall, color = ForgeTextPrimary)
                Text("Flags TikTok's AI label reminder", style = MaterialTheme.typography.bodySmall, color = ForgeTextSecondary)
            }
            Switch(
                checked = slide.hasAiImagery,
                onCheckedChange = { checked -> onUpdateSlide(activeIdx) { it.copy(hasAiImagery = checked) } },
                colors = SwitchDefaults.colors(checkedThumbColor = ForgeYellowOn, checkedTrackColor = ForgeYellow)
            )
        }
    }

    if (!slide.customImagePath.isNullOrBlank()) {
        TextButton(onClick = { onResetSlideImage(activeIdx) }) {
            Text("Reset Slide ${activeIdx + 1} to Hero Crop", color = ForgeTextSecondary)
        }
    }

    // 5 Alternative Comparison / Shock Hooks
    HorizontalDivider(color = ForgeBorder)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text("5 COMPARISON / SHOCK HOOKS", style = MaterialTheme.typography.labelSmall, color = ForgeTextSecondary)
            Text("One tap swaps Slide 1 instantly", style = MaterialTheme.typography.bodySmall, color = ForgeTextMuted)
        }
        TextButton(onClick = onRegenerateHooks, enabled = !uiState.isRegeneratingHooks) {
            if (uiState.isRegeneratingHooks) {
                CircularProgressIndicator(color = ForgeYellow, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
            } else {
                Icon(Icons.Rounded.Refresh, null, tint = ForgeYellow, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("New 5", color = ForgeYellow, style = MaterialTheme.typography.labelLarge)
            }
        }
    }

    if (product.alternativeHooks.isEmpty()) {
        Text(
            text = "Tap \"New 5\" or generate the carousel for 5 comparison/shock Slide 1 hooks.",
            style = MaterialTheme.typography.bodySmall,
            color = ForgeTextMuted
        )
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            product.alternativeHooks.forEach { hook ->
                val isSelected = hook.trim().equals(activeHookText, ignoreCase = true)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSwapHook(hook) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) ForgeAmberBg else ForgeSurfaceElevated,
                    border = BorderStroke(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = if (isSelected) ForgeYellow else ForgeBorder
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = hook,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isSelected) ForgeYellow else ForgeTextPrimary,
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            if (isSelected) Icons.Rounded.Check else Icons.Rounded.SwapHoriz,
                            contentDescription = if (isSelected) "Active Slide 1 hook" else "Swap to Slide 1",
                            tint = ForgeYellow,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CaptionTabContent(
    product: ProductItem,
    allProducts: List<ProductItem>,
    onUpdateCaption: ((CaptionPack) -> CaptionPack) -> Unit,
    onCopyCaption: () -> Unit,
    onCopyText: (String, String) -> Unit
) {
    val pack = product.captionPack
    val plan = remember(allProducts) { PostingPlanGenerator.buildPlan(allProducts) }
    val thisEntry = remember(plan, product.id) { plan.firstOrNull { it.product.id == product.id } }

    if (product.complianceWarnings.isNotEmpty()) {
        ComplianceWarningBanner(product.complianceWarnings)
    }

    Button(
        onClick = onCopyCaption,
        colors = ButtonDefaults.buttonColors(containerColor = ForgeYellow, contentColor = ForgeYellowOn),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("copy_caption_button")
    ) {
        Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Copy Caption & Hashtags", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }

    StyledInputField("Hook line", pack.hookLine, singleLine = false, minLines = 2) { v ->
        onUpdateCaption { it.copy(hookLine = v) }
    }
    StyledInputField("Benefit lines (one per line)", pack.benefitLines.joinToString("\n"), singleLine = false, minLines = 3) { v ->
        onUpdateCaption { it.copy(benefitLines = v.lines().map { l -> l.trim() }.filter { l -> l.isNotBlank() }) }
    }
    StyledInputField("CTA line", pack.ctaLine) { v ->
        onUpdateCaption { it.copy(ctaLine = v) }
    }
    StyledInputField("Hashtags", pack.hashtags.joinToString(" "), singleLine = false, minLines = 2) { v ->
        onUpdateCaption {
            val tags = v.split(Regex("[\\s,]+"))
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .map { if (it.startsWith("#")) it else "#$it" }
            it.copy(hashtags = tags)
        }
    }

    HorizontalDivider(color = ForgeBorder)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("PINNED COMMENT", style = MaterialTheme.typography.labelSmall, color = ForgeTextSecondary)
        TextButton(onClick = { onCopyText("Pinned comment", pack.pinnedComment) }) {
            Icon(Icons.Rounded.ContentCopy, null, tint = ForgeYellow, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text("Copy", color = ForgeYellow, style = MaterialTheme.typography.labelLarge)
        }
    }
    StyledInputField("A/B/C or debate starter", pack.pinnedComment, singleLine = false, minLines = 2) { v ->
        onUpdateCaption { it.copy(pinnedComment = v) }
    }

    HorizontalDivider(color = ForgeBorder)
    Text("POSTING CHECKLIST", style = MaterialTheme.typography.labelSmall, color = ForgeTextSecondary)

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = ForgeSurfaceElevated,
        border = BorderStroke(1.dp, ForgeBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            ChecklistRow("Add TikTok Shop product link", pack.checklistProductLink) { c ->
                onUpdateCaption { it.copy(checklistProductLink = c) }
            }
            ChecklistRow(
                label = if (product.usesAnyAiImagery) "Turn ON AI content label (REQUIRED)" else "Turn ON AI content label (if AI imagery used)",
                checked = pack.checklistAiLabel,
                highlight = product.usesAnyAiImagery
            ) { c -> onUpdateCaption { it.copy(checklistAiLabel = c) } }
            ChecklistRow("Pin the comment after posting", pack.checklistPinComment) { c ->
                onUpdateCaption { it.copy(checklistPinComment = c) }
            }
        }
    }

    // Weekly Posting Plan Card
    HorizontalDivider(color = ForgeBorder)
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = ForgeSurfaceElevated,
        border = BorderStroke(1.dp, ForgeBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.CalendarMonth, null, tint = ForgeYellow, modifier = Modifier.size(18.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("WEEKLY POSTING PLAN", style = MaterialTheme.typography.labelSmall, color = ForgeYellow)
                    Text(
                        text = "1–2 posts/day • 8–12 carousels/week target",
                        style = MaterialTheme.typography.bodySmall,
                        color = ForgeTextSecondary
                    )
                }
            }

            if (thisEntry != null) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = ForgeAmberBg,
                    border = BorderStroke(1.dp, ForgeYellow.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "This product → ${thisEntry.dayLabel} at ${thisEntry.slotLabel}",
                        style = MaterialTheme.typography.labelMedium,
                        color = ForgeYellow,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            plan.take(10).forEach { entry ->
                val isCurrent = entry.product.id == product.id
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = entry.dayLabel.substringAfter("• "),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isCurrent) ForgeYellow else ForgeTextSecondary,
                        modifier = Modifier.width(34.dp)
                    )
                    Text(
                        text = entry.slotLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = ForgeTextMuted,
                        modifier = Modifier.width(62.dp)
                    )
                    Text(
                        text = entry.product.displayTitle,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isCurrent) ForgeTextPrimary else ForgeTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (plan.size > 10) {
                Text(
                    text = "+${plan.size - 10} more scheduled in posting-plan.txt inside the Batch ZIP.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ForgeTextMuted
                )
            } else {
                Text(
                    text = "Full schedule + captions export as posting-plan.txt in Batch ZIP.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ForgeTextMuted
                )
            }
        }
    }
}

@Composable
private fun ChecklistRow(
    label: String,
    checked: Boolean,
    highlight: Boolean = false,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = CheckboxDefaults.colors(
                checkedColor = ForgeEmerald,
                checkmarkColor = ForgeObsidian,
                uncheckedColor = if (highlight) ForgeYellow else ForgeTextMuted
            )
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (highlight && !checked) ForgeYellow else ForgeTextPrimary,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun StyledInputField(
    label: String,
    value: String,
    singleLine: Boolean = true,
    minLines: Int = 1,
    onValueChange: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        Text(text = label, style = MaterialTheme.typography.labelLarge, color = ForgeTextSecondary)
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            minLines = minLines,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = ForgeTextPrimary),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = ForgeSurfaceElevated,
                unfocusedContainerColor = ForgeSurfaceElevated,
                focusedBorderColor = ForgeYellow,
                unfocusedBorderColor = ForgeBorder,
                cursorColor = ForgeYellow
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )
    }
}
