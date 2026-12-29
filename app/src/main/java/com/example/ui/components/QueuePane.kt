package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ProcessingStatus
import com.example.data.model.ProductItem
import com.example.data.model.WORD_BUDGET_LIMIT
import com.example.ui.MAX_BATCH_SIZE
import com.example.ui.StudioUiState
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
fun QueuePane(
    products: List<ProductItem>,
    uiState: StudioUiState,
    onPickImages: () -> Unit,
    onPasteClipboard: () -> Unit,
    onSelectProduct: (String) -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancelBatch: () -> Unit,
    onRetryProduct: (String) -> Unit,
    onRetryAllErrors: () -> Unit,
    onDeleteProduct: (ProductItem) -> Unit,
    onClearBatchClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val total = products.size
    val readyCount = products.count { it.status == ProcessingStatus.READY }
    val errorCount = products.count { it.status == ProcessingStatus.ERROR }
    val waitingCount = products.count { it.status == ProcessingStatus.WAITING }
    val readingCount = products.count { it.status == ProcessingStatus.READING }
    val doneCount = readyCount + errorCount
    val hasActiveQueue = waitingCount > 0 || readingCount > 0 || uiState.isBatchRunning

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ForgeSurface)
    ) {
        // Sticky header upload zone
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            DashedUploadContainer(
                highlight = products.isEmpty(),
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onPickImages)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = if (products.isEmpty()) "Drop up to 60 screenshots" else "Queue ($total/$MAX_BATCH_SIZE)",
                            style = MaterialTheme.typography.titleMedium,
                            color = ForgeTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "TikTok Shop product pages • PNG, JPG, WebP",
                            style = MaterialTheme.typography.bodySmall,
                            color = ForgeTextSecondary
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onPickImages,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ForgeYellow,
                                contentColor = ForgeYellowOn
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("upload_screenshots_button")
                        ) {
                            Icon(
                                Icons.Rounded.AddPhotoAlternate,
                                contentDescription = "Add screenshots",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Add Images", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1)
                        }

                        Button(
                            onClick = onPasteClipboard,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ForgeSurfaceHigh,
                                contentColor = ForgeTextPrimary
                            ),
                            border = BorderStroke(1.dp, ForgeBorder),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("paste_clipboard_button")
                        ) {
                            Icon(
                                Icons.Rounded.ContentPaste,
                                contentDescription = "Paste image from clipboard",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Paste", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            // Batch Progress Strip
            AnimatedVisibility(visible = products.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ForgeSurfaceElevated,
                    border = BorderStroke(1.dp, ForgeBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "$readyCount/$total ready" + (if (errorCount > 0) " • $errorCount err" else ""),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (readyCount == total && total > 0) ForgeEmerald else ForgeTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = when {
                                    uiState.isBatchPaused && waitingCount > 0 -> "PAUSED"
                                    readingCount > 0 -> "RUNNING"
                                    waitingCount > 0 -> "QUEUED"
                                    else -> "DONE"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = when {
                                    uiState.isBatchPaused -> ForgeYellow
                                    readingCount > 0 -> ForgeYellow
                                    else -> ForgeEmerald
                                }
                            )
                        }

                        val progress = if (total > 0) doneCount.toFloat() / total.toFloat() else 0f
                        LinearProgressIndicator(
                            progress = { progress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = ForgeYellow,
                            trackColor = ForgeSurfaceHigh,
                            strokeCap = StrokeCap.Round
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (hasActiveQueue) {
                                if (uiState.isBatchPaused) {
                                    TextButton(onClick = onResume, modifier = Modifier.testTag("resume_batch_button")) {
                                        Icon(Icons.Rounded.PlayArrow, null, tint = ForgeYellow, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Resume", color = ForgeYellow, style = MaterialTheme.typography.labelLarge)
                                    }
                                } else {
                                    TextButton(onClick = onPause, modifier = Modifier.testTag("pause_batch_button")) {
                                        Icon(Icons.Rounded.Pause, null, tint = ForgeTextPrimary, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Pause", color = ForgeTextPrimary, style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                                TextButton(onClick = onCancelBatch, modifier = Modifier.testTag("cancel_batch_button")) {
                                    Icon(Icons.Rounded.Close, null, tint = ForgeCrimson, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(2.dp))
                                    Text("Cancel", color = ForgeCrimson, style = MaterialTheme.typography.labelLarge)
                                }
                            } else if (errorCount > 0) {
                                TextButton(onClick = onRetryAllErrors) {
                                    Icon(Icons.Rounded.Refresh, null, tint = ForgeYellow, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Retry Errors", color = ForgeYellow, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                            Spacer(Modifier.weight(1f))
                            OutlinedButton(
                                onClick = onClearBatchClick,
                                border = BorderStroke(1.dp, ForgeCrimson.copy(alpha = 0.5f)),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("clear_batch_button")
                            ) {
                                Icon(
                                    Icons.Rounded.DeleteSweep,
                                    contentDescription = "Clear batch",
                                    tint = ForgeCrimson,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Scrollable Queue List
        if (products.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ForgeObsidian,
                    border = BorderStroke(1.dp, ForgeBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "No screenshots in queue",
                            style = MaterialTheme.typography.titleMedium,
                            color = ForgeTextPrimary
                        )
                        Text(
                            text = "Every product becomes an 8-slide TikTok slideshow under 50 words with comparison hooks, compliance checks, and a weekly posting plan.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ForgeTextSecondary
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)
            ) {
                itemsIndexed(products, key = { _, it -> it.id }) { idx, item ->
                    ProductQueueCard(
                        index = idx + 1,
                        item = item,
                        selected = item.id == uiState.selectedProductId,
                        onClick = { onSelectProduct(item.id) },
                        onRetry = { onRetryProduct(item.id) },
                        onDelete = { onDeleteProduct(item) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ProductQueueCard(
    index: Int,
    item: ProductItem,
    selected: Boolean,
    onClick: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit
) {
    val thumb = rememberThumbnailBitmap(item.cropPath ?: item.screenshotPath, maxDim = 180)
    val lowConfCount = item.extracted.lowConfidenceCount
    val warnCount = item.complianceWarnings.size

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("queue_item_$index"),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) ForgeSurfaceHigh else ForgeSurfaceElevated,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = when {
                selected -> ForgeYellow
                item.status == ProcessingStatus.ERROR -> ForgeCrimson.copy(alpha = 0.6f)
                else -> ForgeBorder
            }
        )
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(ForgeObsidian)
                        .padding(0.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (thumb != null) {
                        Image(
                            bitmap = thumb.asImageBitmap(),
                            contentDescription = item.displayTitle,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            text = "#$index",
                            style = MaterialTheme.typography.labelMedium,
                            color = ForgeTextMuted
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StatusPill(item.status)
                        if (item.status == ProcessingStatus.READY) {
                            Text(
                                text = "${item.totalOnSlideWords}/$WORD_BUDGET_LIMIT w",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (item.isOverWordBudget) ForgeCrimson else ForgeTextSecondary
                            )
                        }
                        if (lowConfCount > 0) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(ForgeYellow.copy(alpha = 0.16f))
                                    .padding(horizontal = 5.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "$lowConfCount?",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ForgeYellow
                                )
                            }
                        }
                        if (warnCount > 0) {
                            Icon(
                                Icons.Rounded.WarningAmber,
                                contentDescription = "$warnCount compliance flags",
                                tint = ForgeCrimson,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }

                    Text(
                        text = item.displayTitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = ForgeTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Text(
                        text = item.errorMessage ?: buildString {
                            if (item.extracted.price.isNotBlank()) append("${item.extracted.price} • ")
                            append(item.statusDetail)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (item.status == ProcessingStatus.ERROR) ForgeCrimson else ForgeTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (item.status == ProcessingStatus.ERROR) {
                    IconButton(onClick = onRetry) {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = "Retry product",
                            tint = ForgeYellow,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                } else {
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Remove product",
                            tint = ForgeTextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (item.status == ProcessingStatus.READING) {
                LinearProgressIndicator(
                    progress = { item.progress.coerceIn(0.05f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = ForgeYellow,
                    trackColor = ForgeObsidian,
                    strokeCap = StrokeCap.Round
                )
            }
        }
    }
}
