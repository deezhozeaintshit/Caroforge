package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ImageStorageManager
import com.example.data.model.CarouselTheme
import com.example.data.model.ProductItem
import com.example.data.model.SLIDE_COUNT
import com.example.data.model.SlideType
import com.example.render.SlideRenderer
import com.example.ui.StudioUiState
import com.example.ui.theme.ForgeBorder
import com.example.ui.theme.ForgeObsidian
import com.example.ui.theme.ForgeSurface
import com.example.ui.theme.ForgeSurfaceElevated
import com.example.ui.theme.ForgeSurfaceHigh
import com.example.ui.theme.ForgeTextMuted
import com.example.ui.theme.ForgeTextPrimary
import com.example.ui.theme.ForgeTextSecondary
import com.example.ui.theme.ForgeYellow
import com.example.ui.theme.ForgeYellowOn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun PreviewPane(
    product: ProductItem?,
    uiState: StudioUiState,
    imageStorage: ImageStorageManager,
    onSelectSlide: (Int) -> Unit,
    onSelectTheme: (CarouselTheme) -> Unit,
    onToggleRatio: () -> Unit,
    onReplaceSlideImage: () -> Unit,
    onAdjustCrop: () -> Unit,
    onRegenerateSlide: () -> Unit,
    onExportSingleSlide: () -> Unit,
    onExportProductZip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val slideIdx = uiState.selectedSlideIndex.coerceIn(0, SLIDE_COUNT - 1)
    val aspectFloat = uiState.aspectRatio.widthPx.toFloat() / uiState.aspectRatio.heightPx.toFloat()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ForgeObsidian)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header row: Ratio toggle + live word budget pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (product != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "${slideIdx + 1}/$SLIDE_COUNT  ${SlideType.fromIndex(slideIdx).label}",
                        style = MaterialTheme.typography.labelMedium,
                        color = ForgeTextPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    WordBudgetPill(product.totalOnSlideWords)
                }
            } else {
                Text(
                    text = "Slide Preview",
                    style = MaterialTheme.typography.titleLarge,
                    color = ForgeTextPrimary,
                    modifier = Modifier.weight(1f)
                )
            }

            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onToggleRatio)
                    .testTag("aspect_ratio_toggle"),
                shape = RoundedCornerShape(10.dp),
                color = ForgeSurfaceElevated,
                border = BorderStroke(1.dp, ForgeBorder)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = uiState.aspectRatio.ratioLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = ForgeYellow,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${uiState.aspectRatio.widthPx}×${uiState.aspectRatio.heightPx}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ForgeTextSecondary
                    )
                }
            }
        }

        if (product == null) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(400.dp),
                shape = RoundedCornerShape(12.dp),
                color = ForgeSurface,
                border = BorderStroke(1.dp, ForgeBorder)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(24.dp)) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Layers,
                            contentDescription = null,
                            tint = ForgeYellow,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = "Select or upload a screenshot",
                            style = MaterialTheme.typography.titleLarge,
                            color = ForgeTextPrimary
                        )
                        Text(
                            text = "The 8-slide preview renders from the exact 1080px Canvas engine used for PNG & ZIP export.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ForgeTextSecondary
                        )
                    }
                }
            }
            return@Column
        }

        if (product.complianceWarnings.isNotEmpty()) {
            ComplianceWarningBanner(product.complianceWarnings)
        }

        // Hero Slide Preview with ONE subtle shadow level on clean neutral backdrop
        val mainBitmap by produceState<Bitmap?>(
            initialValue = null,
            product,
            slideIdx,
            uiState.theme,
            uiState.aspectRatio,
            uiState.renderRevision
        ) {
            value = withContext(Dispatchers.Default) {
                SlideRenderer.renderSlide(
                    context = context,
                    imageStorage = imageStorage,
                    product = product,
                    slideIndex = slideIdx,
                    theme = uiState.theme,
                    ratio = uiState.aspectRatio,
                    scale = 0.58f
                )
            }
        }

        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .aspectRatio(aspectFloat)
                    .shadow(
                        elevation = 14.dp,
                        shape = RoundedCornerShape(12.dp),
                        ambientColor = Color.Black,
                        spotColor = Color.Black
                    )
                    .clip(RoundedCornerShape(12.dp))
                    .background(ForgeSurface)
                    .border(1.dp, ForgeBorder, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                val bmp = mainBitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Slide ${slideIdx + 1} preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    CircularProgressIndicator(color = ForgeYellow, modifier = Modifier.size(32.dp))
                }
            }

            if (slideIdx > 0) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ForgeObsidian.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, ForgeBorder),
                    modifier = Modifier.align(Alignment.CenterStart)
                ) {
                    IconButton(onClick = { onSelectSlide(slideIdx - 1) }) {
                        Icon(
                            Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = "Previous slide",
                            tint = ForgeTextPrimary
                        )
                    }
                }
            }
            if (slideIdx < SLIDE_COUNT - 1) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ForgeObsidian.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, ForgeBorder),
                    modifier = Modifier.align(Alignment.CenterEnd)
                ) {
                    IconButton(onClick = { onSelectSlide(slideIdx + 1) }) {
                        Icon(
                            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "Next slide",
                            tint = ForgeTextPrimary
                        )
                    }
                }
            }
        }

        // 8-Slide Thumbnail Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (i in 0 until SLIDE_COUNT) {
                val isSelected = i == slideIdx
                val thumbBmp by produceState<Bitmap?>(
                    initialValue = null,
                    product.id,
                    product.slides.getOrNull(i),
                    product.cropPath,
                    product.extracted,
                    uiState.theme,
                    uiState.aspectRatio,
                    uiState.renderRevision
                ) {
                    value = withContext(Dispatchers.Default) {
                        SlideRenderer.renderSlide(
                            context = context,
                            imageStorage = imageStorage,
                            product = product,
                            slideIndex = i,
                            theme = uiState.theme,
                            ratio = uiState.aspectRatio,
                            scale = 0.15f
                        )
                    }
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .width(64.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onSelectSlide(i) }
                        .testTag("slide_thumb_${i + 1}")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(aspectFloat)
                            .clip(RoundedCornerShape(8.dp))
                            .background(ForgeSurfaceElevated)
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) ForgeYellow else ForgeBorder,
                                shape = RoundedCornerShape(8.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        thumbBmp?.let {
                            Image(
                                bitmap = it.asImageBitmap(),
                                contentDescription = "Slide ${i + 1} thumbnail",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    Text(
                        text = "${i + 1} ${shortSlideLabel(SlideType.fromIndex(i))}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) ForgeYellow else ForgeTextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Clip
                    )
                }
            }
        }

        // Visual Mini-Slide Theme Swatch Cards
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "THEME (applies to all products)",
                style = MaterialTheme.typography.labelSmall,
                color = ForgeTextSecondary
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CarouselTheme.entries.forEach { theme ->
                    ThemePreviewCard(
                        theme = theme,
                        selected = theme == uiState.theme,
                        onClick = { onSelectTheme(theme) },
                        modifier = Modifier.testTag("theme_chip_${theme.name.lowercase()}")
                    )
                }
            }
        }

        // Action Bar (secondary dark gray buttons + primary electric yellow export button)
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = ForgeSurface,
            border = BorderStroke(1.dp, ForgeBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SecondaryActionButton(
                        label = "Image",
                        icon = { Icon(Icons.Rounded.Image, null, modifier = Modifier.size(16.dp)) },
                        onClick = onReplaceSlideImage,
                        modifier = Modifier.weight(1f)
                    )
                    SecondaryActionButton(
                        label = "Crop",
                        icon = { Icon(Icons.Rounded.Crop, null, modifier = Modifier.size(16.dp)) },
                        onClick = onAdjustCrop,
                        modifier = Modifier.weight(1f)
                    )
                    SecondaryActionButton(
                        label = "Regen",
                        loading = uiState.isRegeneratingSlide,
                        icon = { Icon(Icons.Rounded.AutoFixHigh, null, modifier = Modifier.size(16.dp)) },
                        onClick = onRegenerateSlide,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SecondaryActionButton(
                        label = "Slide PNG",
                        icon = { Icon(Icons.Rounded.Download, null, modifier = Modifier.size(18.dp)) },
                        onClick = onExportSingleSlide,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_single_png_button")
                    )

                    Button(
                        onClick = onExportProductZip,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ForgeYellow,
                            contentColor = ForgeYellowOn
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("export_product_zip_button")
                    ) {
                        Icon(Icons.Rounded.FolderZip, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("8-Slide ZIP", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun SecondaryActionButton(
    label: String,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    loading: Boolean = false
) {
    Button(
        onClick = onClick,
        enabled = !loading,
        colors = ButtonDefaults.buttonColors(
            containerColor = ForgeSurfaceHigh,
            contentColor = ForgeTextPrimary,
            disabledContainerColor = ForgeSurfaceElevated,
            disabledContentColor = ForgeTextMuted
        ),
        border = BorderStroke(1.dp, ForgeBorder),
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
        modifier = modifier.height(48.dp)
    ) {
        if (loading) {
            CircularProgressIndicator(color = ForgeYellow, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
        } else {
            icon()
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

private fun shortSlideLabel(type: SlideType): String = when (type) {
    SlideType.HOOK -> "HOOK"
    SlideType.PROBLEM -> "PROB"
    SlideType.TWIST -> "TWST"
    SlideType.FEATURE_1 -> "FT 1"
    SlideType.FEATURE_2 -> "FT 2"
    SlideType.FEATURE_3 -> "FT 3"
    SlideType.PROOF -> "PRUF"
    SlideType.CTA -> "CTA"
}
