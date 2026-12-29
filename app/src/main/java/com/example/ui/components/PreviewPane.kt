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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ImageStorageManager
import com.example.data.model.AspectRatioMode
import com.example.data.model.CarouselTheme
import com.example.data.model.ProductItem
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
    val slideIdx = uiState.selectedSlideIndex.coerceIn(0, 5)
    val aspectFloat = uiState.aspectRatio.widthPx.toFloat() / uiState.aspectRatio.heightPx.toFloat()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ForgeObsidian)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Theme Bar + Ratio Toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CarouselTheme.entries.forEach { theme ->
                    ThemeSwatchChip(
                        theme = theme,
                        selected = theme == uiState.theme,
                        onClick = { onSelectTheme(theme) },
                        modifier = Modifier.testTag("theme_chip_${theme.name.lowercase()}")
                    )
                }
            }

            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onToggleRatio)
                    .testTag("aspect_ratio_toggle"),
                shape = RoundedCornerShape(10.dp),
                color = ForgeSurfaceElevated,
                border = BorderStroke(1.dp, ForgeYellow.copy(alpha = 0.6f))
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = uiState.aspectRatio.ratioLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = ForgeYellow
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
                    .height(380.dp),
                shape = RoundedCornerShape(16.dp),
                color = ForgeSurface,
                border = BorderStroke(1.dp, ForgeBorder)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(24.dp)) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Layers,
                            contentDescription = null,
                            tint = ForgeYellow.copy(alpha = 0.6f),
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = "Upload screenshots to preview slides",
                            style = MaterialTheme.typography.titleMedium,
                            color = ForgeTextPrimary
                        )
                        Text(
                            text = "Live preview renders from the exact 1080px Canvas engine used for PNG & ZIP downloads.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ForgeTextSecondary
                        )
                    }
                }
            }
            return@Column
        }

        // Compliance banner visible right above the slide preview if flagged
        if (product.complianceWarnings.isNotEmpty()) {
            ComplianceWarningBanner(product.complianceWarnings)
        }

        // Main Canvas Slide Preview (EXACT parity with exported PNG)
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
                    scale = 0.56f // 605x756 or 605x1075 crisp preview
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
                    .clip(RoundedCornerShape(14.dp))
                    .background(ForgeSurface)
                    .border(1.5.dp, ForgeBorder, RoundedCornerShape(14.dp)),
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

            // Left / Right quick nav arrows
            if (slideIdx > 0) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = ForgeObsidian.copy(alpha = 0.8f),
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
            if (slideIdx < 5) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = ForgeObsidian.copy(alpha = 0.8f),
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

        // Slide Thumbnail Strip (1..6)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (i in 0..5) {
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
                            scale = 0.16f
                        )
                    }
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .width(68.dp)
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
                        text = "${i + 1} ${SlideType.fromIndex(i).label.take(4)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isSelected) ForgeYellow else ForgeTextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Clip
                    )
                }
            }
        }

        // Slide Edit & Regenerate Quick Controls
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = ForgeSurface,
            border = BorderStroke(1.dp, ForgeBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onReplaceSlideImage,
                        border = BorderStroke(1.dp, ForgeBorder),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Image, null, tint = ForgeTextPrimary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Replace", color = ForgeTextPrimary, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onAdjustCrop,
                        border = BorderStroke(1.dp, ForgeBorder),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Crop, null, tint = ForgeTextPrimary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Crop", color = ForgeTextPrimary, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onRegenerateSlide,
                        enabled = !uiState.isRegeneratingSlide,
                        border = BorderStroke(1.dp, ForgeYellow.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        if (uiState.isRegeneratingSlide) {
                            CircularProgressIndicator(color = ForgeYellow, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                        } else {
                            Icon(Icons.Rounded.AutoFixHigh, null, tint = ForgeYellow, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Regen", color = ForgeYellow, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                        }
                    }
                }

                // Export Buttons (Single PNG & Product ZIP)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onExportSingleSlide,
                        border = BorderStroke(1.dp, ForgeBorder),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("export_single_png_button")
                    ) {
                        Icon(Icons.Rounded.Download, null, tint = ForgeTextPrimary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Slide PNG", color = ForgeTextPrimary, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }

                    Button(
                        onClick = onExportProductZip,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ForgeYellow,
                            contentColor = ForgeYellowOn
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("export_product_zip_button")
                    ) {
                        Icon(Icons.Rounded.FolderZip, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Product ZIP", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }
            }
        }
    }
}
