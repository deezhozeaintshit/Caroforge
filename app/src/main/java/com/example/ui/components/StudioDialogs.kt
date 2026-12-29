package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.model.CarouselTheme
import com.example.data.model.CropRegion
import com.example.data.model.ProductItem
import com.example.render.ExportResult
import com.example.ui.ExportUiState
import com.example.ui.theme.ForgeBorder
import com.example.ui.theme.ForgeCrimson
import com.example.ui.theme.ForgeEmerald
import com.example.ui.theme.ForgeObsidian
import com.example.ui.theme.ForgeSurface
import com.example.ui.theme.ForgeSurfaceElevated
import com.example.ui.theme.ForgeSurfaceHigh
import com.example.ui.theme.ForgeTextPrimary
import com.example.ui.theme.ForgeTextSecondary
import com.example.ui.theme.ForgeYellow
import com.example.ui.theme.ForgeYellowOn

@Composable
fun ClearBatchConfirmDialog(
    count: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ForgeSurface,
        titleContentColor = ForgeTextPrimary,
        textContentColor = ForgeTextSecondary,
        shape = RoundedCornerShape(12.dp),
        title = { Text("Clear entire batch?") },
        text = {
            Text("This removes all $count queued products, cropped photos, and slide edits from local storage. Export your Batch ZIP first if needed.")
        },
        confirmButton = {
            OutlinedButton(
                onClick = onConfirm,
                border = BorderStroke(1.dp, ForgeCrimson),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Clear All", color = ForgeCrimson)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = ForgeTextSecondary)
            }
        }
    )
}

@Composable
fun ThemePickerDialog(
    selectedTheme: CarouselTheme,
    onSelectTheme: (CarouselTheme) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = ForgeSurface,
            border = BorderStroke(1.dp, ForgeBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Slide Theme", style = MaterialTheme.typography.titleLarge, color = ForgeTextPrimary)
                    Text(
                        "One tap re-skins every 8-slide carousel in your batch.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ForgeTextSecondary
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ThemePreviewCard(
                            theme = CarouselTheme.BOLD_COMMERCE,
                            selected = selectedTheme == CarouselTheme.BOLD_COMMERCE,
                            onClick = {
                                onSelectTheme(CarouselTheme.BOLD_COMMERCE)
                                onDismiss()
                            },
                            modifier = Modifier.weight(1f)
                        )
                        ThemePreviewCard(
                            theme = CarouselTheme.CLEAN_BEAUTY,
                            selected = selectedTheme == CarouselTheme.CLEAN_BEAUTY,
                            onClick = {
                                onSelectTheme(CarouselTheme.CLEAN_BEAUTY)
                                onDismiss()
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ThemePreviewCard(
                            theme = CarouselTheme.DARK_PREMIUM,
                            selected = selectedTheme == CarouselTheme.DARK_PREMIUM,
                            onClick = {
                                onSelectTheme(CarouselTheme.DARK_PREMIUM)
                                onDismiss()
                            },
                            modifier = Modifier.weight(1f)
                        )
                        ThemePreviewCard(
                            theme = CarouselTheme.LOUD_TIKTOK,
                            selected = selectedTheme == CarouselTheme.LOUD_TIKTOK,
                            onClick = {
                                onSelectTheme(CarouselTheme.LOUD_TIKTOK)
                                onDismiss()
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                    Text("Close", color = ForgeTextSecondary)
                }
            }
        }
    }
}

@Composable
fun ExportDialog(
    state: ExportUiState,
    onCancel: () -> Unit,
    onShare: (ExportResult) -> Unit,
    onDismiss: () -> Unit
) {
    when (state) {
        ExportUiState.Idle -> return
        is ExportUiState.Running -> {
            AlertDialog(
                onDismissRequest = {},
                containerColor = ForgeSurface,
                shape = RoundedCornerShape(12.dp),
                title = { Text("Exporting 1080px PNGs…", color = ForgeTextPrimary) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(state.label, style = MaterialTheme.typography.bodyMedium, color = ForgeTextSecondary)
                        val progress = if (state.total > 0) state.done.toFloat() / state.total.toFloat() else 0f
                        LinearProgressIndicator(
                            progress = { progress.coerceIn(0f, 1f) },
                            color = ForgeYellow,
                            trackColor = ForgeSurfaceHigh,
                            strokeCap = StrokeCap.Round,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                        Text(
                            text = "${state.done} / ${state.total} slides rendered",
                            style = MaterialTheme.typography.labelMedium,
                            color = ForgeYellow
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = onCancel) {
                        Text("Cancel", color = ForgeCrimson)
                    }
                }
            )
        }
        is ExportUiState.Completed -> {
            val res = state.result
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = ForgeSurface,
                shape = RoundedCornerShape(12.dp),
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.CheckCircle, null, tint = ForgeEmerald)
                        Text("Export Ready", color = ForgeTextPrimary)
                    }
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = ForgeSurfaceElevated,
                            border = BorderStroke(1.dp, ForgeBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(res.fileName, style = MaterialTheme.typography.labelMedium, color = ForgeYellow)
                                Text(
                                    "${res.itemCount} product(s) • ${res.totalSlides} PNG(s) • ${formatFileSize(res.fileSizeBytes)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ForgeTextSecondary
                                )
                                if (res.includesPostingPlan) {
                                    Text(
                                        "Includes posting-plan.txt (weekly schedule + captions)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ForgeEmerald
                                    )
                                }
                            }
                        }
                        if (res.savedToDownloads) {
                            Text(
                                "Saved to Downloads/CarouselForge/${res.fileName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = ForgeEmerald
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { onShare(res) },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ForgeYellow, contentColor = ForgeYellowOn)
                    ) {
                        Icon(Icons.Rounded.Share, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share / Save")
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) {
                        Text("Done", color = ForgeTextSecondary)
                    }
                }
            )
        }
        is ExportUiState.Error -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = ForgeSurface,
                shape = RoundedCornerShape(12.dp),
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.ErrorOutline, null, tint = ForgeCrimson)
                        Text("Export Failed", color = ForgeTextPrimary)
                    }
                },
                text = { Text(state.message, color = ForgeTextSecondary) },
                confirmButton = {
                    Button(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ForgeYellow, contentColor = ForgeYellowOn)
                    ) {
                        Text("OK")
                    }
                }
            )
        }
    }
}

@Composable
fun CropEditorDialog(
    product: ProductItem,
    onApplyCrop: (CropRegion) -> Unit,
    onDismiss: () -> Unit
) {
    val screenshot = rememberThumbnailBitmap(product.screenshotPath, maxDim = 900)
    var left by remember { mutableFloatStateOf(product.extracted.cropRegion.left) }
    var top by remember { mutableFloatStateOf(product.extracted.cropRegion.top) }
    var right by remember { mutableFloatStateOf(product.extracted.cropRegion.right) }
    var bottom by remember { mutableFloatStateOf(product.extracted.cropRegion.bottom) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = ForgeSurface,
            border = BorderStroke(1.dp, ForgeBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Adjust Hero Crop", style = MaterialTheme.typography.titleLarge, color = ForgeTextPrimary)
                Text(
                    "Frame the product photo cleanly — used full-bleed on Slide 1 and Slide 8.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ForgeTextSecondary
                )

                val aspect = if (screenshot != null && screenshot.height > 0) {
                    (screenshot.width.toFloat() / screenshot.height.toFloat()).coerceIn(0.45f, 1.5f)
                } else 0.6f

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(ForgeObsidian),
                    contentAlignment = Alignment.Center
                ) {
                    if (screenshot != null) {
                        Box(modifier = Modifier.aspectRatio(aspect)) {
                            Image(
                                bitmap = screenshot.asImageBitmap(),
                                contentDescription = "Original screenshot for cropping",
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier.fillMaxSize()
                            )
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val l = left * size.width
                                val t = top * size.height
                                val r = right * size.width
                                val b = bottom * size.height
                                val mask = Color(0xAA000000)
                                drawRect(mask, Offset.Zero, Size(size.width, t))
                                drawRect(mask, Offset(0f, b), Size(size.width, size.height - b))
                                drawRect(mask, Offset(0f, t), Size(l, b - t))
                                drawRect(mask, Offset(r, t), Size(size.width - r, b - t))
                                drawRect(
                                    color = ForgeYellow,
                                    topLeft = Offset(l, t),
                                    size = Size((r - l).coerceAtLeast(1f), (b - t).coerceAtLeast(1f)),
                                    style = Stroke(width = 4f)
                                )
                            }
                        }
                    }
                }

                CropSlider("Left", left) { left = it.coerceAtMost(right - 0.1f) }
                CropSlider("Top", top) { top = it.coerceAtMost(bottom - 0.1f) }
                CropSlider("Right", right) { right = it.coerceAtLeast(left + 0.1f) }
                CropSlider("Bottom", bottom) { bottom = it.coerceAtLeast(top + 0.1f) }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        border = BorderStroke(1.dp, ForgeBorder),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("Cancel", color = ForgeTextSecondary)
                    }
                    Button(
                        onClick = { onApplyCrop(CropRegion(left, top, right, bottom).clamped()) },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ForgeYellow, contentColor = ForgeYellowOn),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("Apply Crop")
                    }
                }
            }
        }
    }
}

@Composable
private fun CropSlider(label: String, value: Float, onValueChange: (Float) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = ForgeTextSecondary,
            modifier = Modifier.width(56.dp)
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = 0f..1f,
            colors = SliderDefaults.colors(
                thumbColor = ForgeYellow,
                activeTrackColor = ForgeYellow,
                inactiveTrackColor = ForgeSurfaceHigh
            ),
            modifier = Modifier.weight(1f)
        )
    }
}
