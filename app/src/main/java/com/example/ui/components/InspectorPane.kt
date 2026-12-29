package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CaptionPack
import com.example.data.model.CarouselSlide
import com.example.data.model.ConfidenceLevel
import com.example.data.model.CopyTone
import com.example.data.model.ExtractedProductData
import com.example.data.model.ProcessingStatus
import com.example.data.model.ProductItem
import com.example.data.model.SlideType
import com.example.ui.InspectorTab
import com.example.ui.StudioUiState
import com.example.ui.theme.ForgeAmber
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
    uiState: StudioUiState,
    onSelectInspectorTab: (InspectorTab) -> Unit,
    onSelectTone: (CopyTone) -> Unit,
    onUpdateExtracted: ((ExtractedProductData) -> ExtractedProductData) -> Unit,
    onGenerateCarousel: () -> Unit,
    onUpdateSlide: (Int, (CarouselSlide) -> CarouselSlide) -> Unit,
    onRegenerateSlide: (Int) -> Unit,
    onRegenerateHooks: () -> Unit,
    onSwapHook: (String) -> Unit,
    onResetSlideImage: (Int) -> Unit,
    onUpdateCaption: ((CaptionPack) -> CaptionPack) -> Unit,
    onCopyCaption: () -> Unit,
    onCopyText: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ForgeSurface)
    ) {
        // Tab strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ForgeObsidian)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            InspectorTabChip("Fields", uiState.inspectorTab == InspectorTab.FIELDS) {
                onSelectInspectorTab(InspectorTab.FIELDS)
            }
            InspectorTabChip("Copy & Hooks", uiState.inspectorTab == InspectorTab.COPY_HOOKS) {
                onSelectInspectorTab(InspectorTab.COPY_HOOKS)
            }
            InspectorTabChip("Caption", uiState.inspectorTab == InspectorTab.CAPTION) {
                onSelectInspectorTab(InspectorTab.CAPTION)
            }
        }

        if (product == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Select a product in the queue to inspect extracted fields, hooks, slides, and caption pack.",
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
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (product.status == ProcessingStatus.ERROR) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ForgeAmberBg,
                    border = BorderStroke(1.dp, ForgeAmber.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Screenshot could not be read automatically. Enter details below and tap Build Carousel to generate all 6 slides manually.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ForgeAmber,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            when (uiState.inspectorTab) {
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
private fun InspectorTabChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = if (selected) ForgeYellow else ForgeSurfaceElevated,
        border = BorderStroke(1.dp, if (selected) ForgeYellow else ForgeBorder)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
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
    onUpdateExtracted: ((ExtractedProductData) -> ExtractedProductData) -> Unit,
    onGenerateCarousel: () -> Unit
) {
    val ext = product.extracted
    if (ext.lowConfidenceCount > 0) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = ForgeAmberBg,
            border = BorderStroke(1.dp, ForgeAmber.copy(alpha = 0.65f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "${ext.lowConfidenceCount} low-confidence field(s) highlighted yellow. Verify before exporting — your edits always win.",
                style = MaterialTheme.typography.bodySmall,
                color = ForgeAmber,
                modifier = Modifier.padding(10.dp)
            )
        }
    }

    ConfidenceField(
        label = "PRODUCT NAME",
        value = ext.productName,
        confidence = ext.confidenceOf("productName"),
        onValueChange = { v -> onUpdateExtracted { it.copy(productName = v) } }
    )
    ConfidenceField(
        label = "BRAND / STORE",
        value = ext.brand,
        confidence = ext.confidenceOf("brand"),
        onValueChange = { v -> onUpdateExtracted { it.copy(brand = v) } }
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ConfidenceField(
            label = "PRICE",
            value = ext.price,
            confidence = ext.confidenceOf("price"),
            placeholder = "$19.99",
            onValueChange = { v -> onUpdateExtracted { it.copy(price = v) } },
            modifier = Modifier.weight(1f)
        )
        ConfidenceField(
            label = "ORIG. PRICE",
            value = ext.originalPrice,
            confidence = ext.confidenceOf("originalPrice"),
            placeholder = "$34.99",
            onValueChange = { v -> onUpdateExtracted { it.copy(originalPrice = v) } },
            modifier = Modifier.weight(1f)
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ConfidenceField(
            label = "DISCOUNT %",
            value = ext.discountPct,
            confidence = ext.confidenceOf("discountPct"),
            placeholder = "40% off",
            onValueChange = { v -> onUpdateExtracted { it.copy(discountPct = v) } },
            modifier = Modifier.weight(1f)
        )
        ConfidenceField(
            label = "RATING",
            value = ext.rating,
            confidence = ext.confidenceOf("rating"),
            placeholder = "4.8",
            onValueChange = { v -> onUpdateExtracted { it.copy(rating = v) } },
            modifier = Modifier.weight(1f)
        )
    }

    ConfidenceField(
        label = "UNITS SOLD",
        value = ext.unitsSold,
        confidence = ext.confidenceOf("unitsSold"),
        placeholder = "12.3K sold",
        onValueChange = { v -> onUpdateExtracted { it.copy(unitsSold = v) } }
    )

    ConfidenceField(
        label = "KEY FEATURES (one per line)",
        value = ext.features.joinToString("\n"),
        confidence = ext.confidenceOf("features"),
        singleLine = false,
        minLines = 3,
        placeholder = "Visible feature bullets only",
        onValueChange = { v ->
            onUpdateExtracted {
                it.copy(features = v.lines().map { l -> l.trim() }.filter { l -> l.isNotBlank() })
            }
        }
    )

    ConfidenceField(
        label = "COLORS / VARIANTS (comma separated)",
        value = ext.variants.joinToString(", "),
        confidence = ext.confidenceOf("variants"),
        placeholder = "Black, Cream, Sage",
        onValueChange = { v ->
            onUpdateExtracted {
                it.copy(variants = v.split(",").map { s -> s.trim() }.filter { s -> s.isNotBlank() })
            }
        }
    )

    ConfidenceField(
        label = "DEAL / SHIPPING BADGES (comma separated)",
        value = ext.badges.joinToString(", "),
        confidence = ext.confidenceOf("badges"),
        placeholder = "Free shipping, Flash deal",
        onValueChange = { v ->
            onUpdateExtracted {
                it.copy(badges = v.split(",").map { s -> s.trim() }.filter { s -> s.isNotBlank() })
            }
        }
    )

    Button(
        onClick = onGenerateCarousel,
        enabled = !isGenerating,
        colors = ButtonDefaults.buttonColors(containerColor = ForgeYellow, contentColor = ForgeYellowOn),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .testTag("build_carousel_button")
    ) {
        if (isGenerating) {
            CircularProgressIndicator(color = ForgeYellowOn, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Generating 6 Slides…", style = MaterialTheme.typography.labelLarge)
        } else {
            Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Build / Regenerate Carousel", style = MaterialTheme.typography.labelLarge)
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
    val activeIdx = uiState.selectedSlideIndex.coerceIn(0, 5)
    val slide = product.slides.getOrNull(activeIdx)
        ?: ProductItem.defaultEmptySlides(product.displayTitle)[activeIdx]

    // Tone selector
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("COPY TONE", style = MaterialTheme.typography.labelMedium, color = ForgeTextSecondary)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CopyTone.entries.forEach { tone ->
                val active = uiState.defaultTone == tone
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onSelectTone(tone) },
                    shape = RoundedCornerShape(8.dp),
                    color = if (active) ForgeYellow else ForgeSurfaceElevated,
                    border = BorderStroke(1.dp, if (active) ForgeYellow else ForgeBorder)
                ) {
                    Text(
                        text = tone.displayName,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (active) ForgeYellowOn else ForgeTextPrimary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        maxLines = 1
                    )
                }
            }
        }
    }

    OutlinedButton(
        onClick = onGenerateAll,
        enabled = !uiState.isRegeneratingCopy,
        border = BorderStroke(1.dp, ForgeYellow.copy(alpha = 0.7f)),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
    ) {
        if (uiState.isRegeneratingCopy) {
            CircularProgressIndicator(color = ForgeYellow, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text("Regenerating product copy…", color = ForgeYellow, style = MaterialTheme.typography.labelLarge)
        } else {
            Icon(Icons.Rounded.Refresh, null, tint = ForgeYellow, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Regenerate All 6 Slides (${uiState.defaultTone.displayName})", color = ForgeYellow, style = MaterialTheme.typography.labelLarge)
        }
    }

    // Active Slide Editor
    HorizontalDivider(color = ForgeBorder)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "SLIDE ${activeIdx + 1}/6 — ${SlideType.fromIndex(activeIdx).label}",
            style = MaterialTheme.typography.labelMedium,
            color = ForgeYellow,
            fontWeight = FontWeight.Bold
        )
        TextButton(
            onClick = { onRegenerateSlide(activeIdx) },
            enabled = !uiState.isRegeneratingSlide
        ) {
            if (uiState.isRegeneratingSlide) {
                CircularProgressIndicator(color = ForgeYellow, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
            } else {
                Icon(Icons.Rounded.AutoFixHigh, null, tint = ForgeYellow, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Regen Slide", color = ForgeYellow, style = MaterialTheme.typography.labelLarge)
            }
        }
    }

    StyledInputField("KICKER TAG", slide.kicker) { v ->
        onUpdateSlide(activeIdx) { it.copy(kicker = v) }
    }
    StyledInputField(
        label = if (activeIdx == 0) "HEADLINE (MAX 7 WORDS)" else "HEADLINE",
        value = slide.headline,
        singleLine = false,
        minLines = 2
    ) { v ->
        onUpdateSlide(activeIdx) { it.copy(headline = v) }
    }
    StyledInputField("BODY COPY", slide.body, singleLine = false, minLines = 3) { v ->
        onUpdateSlide(activeIdx) { it.copy(body = v) }
    }
    if (activeIdx == 2 || activeIdx == 3) {
        StyledInputField(
            label = "BULLETS (one per line, max 3)",
            value = slide.bullets.joinToString("\n"),
            singleLine = false,
            minLines = 3
        ) { v ->
            onUpdateSlide(activeIdx) {
                it.copy(bullets = v.lines().map { l -> l.trim() }.filter { l -> l.isNotBlank() })
            }
        }
    }

    // Per-slide AI imagery toggle & reset image button
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = ForgeSurfaceElevated,
        border = BorderStroke(1.dp, ForgeBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("AI-generated imagery used", style = MaterialTheme.typography.titleSmall, color = ForgeTextPrimary)
                Text("Flags the TikTok AI label reminder", style = MaterialTheme.typography.bodySmall, color = ForgeTextSecondary)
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

    // Alternative Hook Generator (5 clickable options)
    HorizontalDivider(color = ForgeBorder)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text("5 ALTERNATIVE HOOKS", style = MaterialTheme.typography.labelMedium, color = ForgeTextSecondary)
        TextButton(
            onClick = onRegenerateHooks,
            enabled = !uiState.isRegeneratingHooks
        ) {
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
            text = "Tap \"New 5\" or generate the carousel to get 5 alternative Slide 1 headlines.",
            style = MaterialTheme.typography.bodySmall,
            color = ForgeTextMuted
        )
    } else {
        product.alternativeHooks.forEach { hook ->
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onSwapHook(hook) },
                shape = RoundedCornerShape(10.dp),
                color = ForgeSurfaceElevated,
                border = BorderStroke(1.dp, ForgeBorder)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = hook,
                        style = MaterialTheme.typography.bodyMedium,
                        color = ForgeTextPrimary,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        Icons.Rounded.SwapHoriz,
                        contentDescription = "Use as Slide 1 hook",
                        tint = ForgeYellow,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CaptionTabContent(
    product: ProductItem,
    onUpdateCaption: ((CaptionPack) -> CaptionPack) -> Unit,
    onCopyCaption: () -> Unit,
    onCopyText: (String, String) -> Unit
) {
    val pack = product.captionPack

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
        Text("Copy Caption & Hashtags", style = MaterialTheme.typography.labelLarge)
    }

    StyledInputField("HOOK LINE", pack.hookLine, singleLine = false, minLines = 2) { v ->
        onUpdateCaption { it.copy(hookLine = v) }
    }
    StyledInputField(
        "BENEFIT LINES (one per line)",
        pack.benefitLines.joinToString("\n"),
        singleLine = false,
        minLines = 3
    ) { v ->
        onUpdateCaption { it.copy(benefitLines = v.lines().map { l -> l.trim() }.filter { l -> l.isNotBlank() }) }
    }
    StyledInputField("CTA LINE", pack.ctaLine) { v ->
        onUpdateCaption { it.copy(ctaLine = v) }
    }
    StyledInputField(
        "HASHTAGS (space or comma separated)",
        pack.hashtags.joinToString(" "),
        singleLine = false,
        minLines = 2
    ) { v ->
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
        Text("PINNED COMMENT STARTER", style = MaterialTheme.typography.labelMedium, color = ForgeTextSecondary)
        TextButton(onClick = { onCopyText("Pinned comment", pack.pinnedComment) }) {
            Icon(Icons.Rounded.ContentCopy, null, tint = ForgeYellow, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text("Copy", color = ForgeYellow, style = MaterialTheme.typography.labelLarge)
        }
    }
    StyledInputField(
        label = "A/B/C OR DEBATE QUESTION",
        value = pack.pinnedComment,
        singleLine = false,
        minLines = 2
    ) { v ->
        onUpdateCaption { it.copy(pinnedComment = v) }
    }

    HorizontalDivider(color = ForgeBorder)
    Text("POSTING CHECKLIST", style = MaterialTheme.typography.labelMedium, color = ForgeTextSecondary)

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = ForgeSurfaceElevated,
        border = BorderStroke(1.dp, ForgeBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(6.dp)) {
            ChecklistRow(
                label = "Add TikTok Shop product link",
                checked = pack.checklistProductLink,
                onCheckedChange = { c -> onUpdateCaption { it.copy(checklistProductLink = c) } }
            )
            ChecklistRow(
                label = if (product.usesAnyAiImagery) {
                    "Turn ON AI-generated content label (REQUIRED)"
                } else {
                    "Turn ON AI-generated content label (if AI imagery used)"
                },
                checked = pack.checklistAiLabel,
                highlight = product.usesAnyAiImagery,
                onCheckedChange = { c -> onUpdateCaption { it.copy(checklistAiLabel = c) } }
            )
            ChecklistRow(
                label = "Pin the comment right after posting",
                checked = pack.checklistPinComment,
                onCheckedChange = { c -> onUpdateCaption { it.copy(checklistPinComment = c) } }
            )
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
                uncheckedColor = if (highlight) ForgeAmber else ForgeTextMuted
            )
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (highlight && !checked) ForgeAmber else ForgeTextPrimary,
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
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = ForgeTextSecondary)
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
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth()
        )
    }
}
