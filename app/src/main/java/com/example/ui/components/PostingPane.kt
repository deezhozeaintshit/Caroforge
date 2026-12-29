package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.tiktok.TikTokAccountState
import com.example.data.tiktok.TikTokAuditStatus
import com.example.data.tiktok.TikTokLimits
import com.example.data.tiktok.TikTokLogEntry
import com.example.data.tiktok.TikTokPostStatus
import com.example.data.tiktok.TikTokPostingMode
import com.example.data.tiktok.TikTokQueueItem
import com.example.data.tiktok.TikTokScheduleHelper
import com.example.ui.theme.ForgeAmberBg
import com.example.ui.theme.ForgeBorder
import com.example.ui.theme.ForgeCrimson
import com.example.ui.theme.ForgeCrimsonBg
import com.example.ui.theme.ForgeEmerald
import com.example.ui.theme.ForgeEmeraldBg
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
import java.net.URL

// Explicit semantic color for "in drafts" status pill requested by user (blue)
private val DraftBlue = Color(0xFF4DA3FF)
private val DraftBlueBg = Color(0xFF0E2138)

@Composable
fun PostingPane(
    accountState: TikTokAccountState,
    postingMode: TikTokPostingMode,
    queueItems: List<TikTokQueueItem>,
    logs: List<TikTokLogEntry>,
    readyProductCount: Int,
    isQueuePaused: Boolean,
    isUploading: Boolean,
    onConnectClick: () -> Unit,
    onDisconnectClick: () -> Unit,
    onOpenSetup: () -> Unit,
    onSelectMode: (TikTokPostingMode) -> Unit,
    onGenerateSchedule: () -> Unit,
    onPauseQueue: () -> Unit,
    onResumeQueue: () -> Unit,
    onCancelPendingQueue: () -> Unit,
    onRetryAllFailed: () -> Unit,
    onPostNowClick: (TikTokQueueItem) -> Unit,
    onEditTimeClick: (TikTokQueueItem) -> Unit,
    onRetryItem: (TikTokQueueItem) -> Unit,
    onDeleteQueueItem: (TikTokQueueItem) -> Unit,
    onExportCsv: () -> Unit,
    modifier: Modifier = Modifier
) {
    val failedCount = queueItems.count { it.status == TikTokPostStatus.FAILED }
    val pendingCount = queueItems.count { it.status == TikTokPostStatus.QUEUED || it.status == TikTokPostStatus.FAILED }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(ForgeObsidian),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Account Connection Card
        item {
            TikTokAccountCard(
                accountState = accountState,
                isUploading = isUploading,
                onConnectClick = onConnectClick,
                onDisconnectClick = onDisconnectClick,
                onOpenSetup = onOpenSetup
            )
        }

        // 2. Posting Mode & Audit Status Card
        item {
            PostingModeCard(
                accountState = accountState,
                selectedMode = postingMode,
                onSelectMode = onSelectMode,
                onOpenSetup = onOpenSetup
            )
        }

        // 3. Schedule & Queue Controls Card
        item {
            Surface(
                color = ForgeSurface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, ForgeBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Posting Schedule",
                                style = MaterialTheme.typography.titleMedium,
                                color = ForgeTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "1–2/day across 7 days • ${TikTokLimits.SCHEDULE_TIMEZONE_ID} • Limit ${TikTokLimits.DEFAULT_DAILY_POST_LIMIT}/day",
                                style = MaterialTheme.typography.labelSmall,
                                color = ForgeTextSecondary
                            )
                        }
                        if (queueItems.isNotEmpty()) {
                            Text(
                                "${queueItems.size} queued",
                                style = MaterialTheme.typography.labelSmall,
                                color = ForgeYellow
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onGenerateSchedule,
                            enabled = readyProductCount > 0,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ForgeYellow,
                                contentColor = ForgeYellowOn,
                                disabledContainerColor = ForgeSurfaceElevated,
                                disabledContentColor = ForgeTextMuted
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("tiktok_generate_schedule_button")
                        ) {
                            Icon(Icons.Rounded.CalendarMonth, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (readyProductCount > 0) "Schedule $readyProductCount Ready" else "No Ready Carousels",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }

                    if (pendingCount > 0 || failedCount > 0) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = if (isQueuePaused) onResumeQueue else onPauseQueue,
                                border = BorderStroke(1.dp, ForgeBorder),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("tiktok_queue_pause_resume")
                            ) {
                                Icon(
                                    if (isQueuePaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                    contentDescription = null,
                                    tint = ForgeYellow,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    if (isQueuePaused) "Resume" else "Pause",
                                    color = ForgeTextPrimary,
                                    maxLines = 1
                                )
                            }

                            if (failedCount > 0) {
                                OutlinedButton(
                                    onClick = onRetryAllFailed,
                                    border = BorderStroke(1.dp, ForgeYellow.copy(alpha = 0.5f)),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Refresh, null, tint = ForgeYellow, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Retry ($failedCount)", color = ForgeYellow, maxLines = 1)
                                }
                            }

                            OutlinedButton(
                                onClick = onCancelPendingQueue,
                                border = BorderStroke(1.dp, ForgeCrimson.copy(alpha = 0.5f)),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Rounded.Close, null, tint = ForgeCrimson, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Cancel", color = ForgeCrimson, maxLines = 1)
                            }
                        }
                    }

                    if (isQueuePaused) {
                        Text(
                            "Queue is paused. No uploads will start until resumed or tapped manually.",
                            style = MaterialTheme.typography.labelSmall,
                            color = ForgeYellow
                        )
                    }
                }
            }
        }

        // 4. Posting Queue Items
        if (queueItems.isEmpty()) {
            item {
                Surface(
                    color = ForgeSurfaceElevated,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ForgeBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.Schedule, null, tint = ForgeTextMuted, modifier = Modifier.size(26.dp))
                        Text(
                            "No scheduled posts yet",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ForgeTextPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "Tap 'Schedule Ready' after your batch finishes generating to plan 1–2 posts/day across 7 days.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ForgeTextSecondary
                        )
                    }
                }
            }
        } else {
            items(queueItems, key = { it.id }) { item ->
                TikTokQueueRowCard(
                    item = item,
                    auditStatus = accountState.auditStatus,
                    isConnected = accountState.isConnected,
                    isUploadingAny = isUploading,
                    onPostNowClick = { onPostNowClick(item) },
                    onEditTimeClick = { onEditTimeClick(item) },
                    onRetryClick = { onRetryItem(item) },
                    onDeleteClick = { onDeleteQueueItem(item) }
                )
            }
        }

        // 5. Posting Log History & CSV Export
        item {
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        "Posting Log",
                        style = MaterialTheme.typography.titleMedium,
                        color = ForgeTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "${logs.size} event${if (logs.size == 1) "" else "s"} recorded",
                        style = MaterialTheme.typography.labelSmall,
                        color = ForgeTextSecondary
                    )
                }
                OutlinedButton(
                    onClick = onExportCsv,
                    enabled = logs.isNotEmpty(),
                    border = BorderStroke(1.dp, if (logs.isNotEmpty()) ForgeYellow.copy(alpha = 0.6f) else ForgeBorder),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("tiktok_export_csv_button")
                ) {
                    Icon(
                        Icons.Rounded.Download,
                        null,
                        tint = if (logs.isNotEmpty()) ForgeYellow else ForgeTextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "Export CSV",
                        color = if (logs.isNotEmpty()) ForgeYellow else ForgeTextMuted
                    )
                }
            }
        }

        if (logs.isEmpty()) {
            item {
                Surface(
                    color = ForgeSurfaceElevated,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ForgeBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Every draft upload, direct post, and failed attempt will be logged here with timestamp and TikTok ID.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ForgeTextMuted,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(logs.take(50), key = { it.id }) { entry ->
                Surface(
                    color = ForgeSurface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ForgeBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                entry.productTitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = ForgeTextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            TikTokStatusPill(entry.outcomeStatus)
                        }
                        Text(
                            "${TikTokScheduleHelper.formatChicagoDateTime(entry.timestampMs)} • ${entry.mode.displayName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ForgeTextSecondary
                        )
                        if (entry.tiktokPostId.isNotBlank()) {
                            Text(
                                "ID: ${entry.tiktokPostId}",
                                style = MaterialTheme.typography.labelSmall,
                                color = DraftBlue
                            )
                        }
                        if (entry.errorReason.isNotBlank()) {
                            Text(
                                entry.errorReason,
                                style = MaterialTheme.typography.bodySmall,
                                color = ForgeCrimson
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun TikTokAccountCard(
    accountState: TikTokAccountState,
    isUploading: Boolean,
    onConnectClick: () -> Unit,
    onDisconnectClick: () -> Unit,
    onOpenSetup: () -> Unit
) {
    val avatarBmp by produceState<Bitmap?>(null, accountState.avatarUrl) {
        value = if (accountState.avatarUrl.startsWith("https://")) {
            withContext(Dispatchers.IO) {
                runCatching {
                    URL(accountState.avatarUrl).openStream().use { BitmapFactory.decodeStream(it) }
                }.getOrNull()
            }
        } else null
    }

    Surface(
        color = ForgeSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (accountState.isTokenExpired) ForgeCrimson.copy(alpha = 0.6f) else ForgeBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Avatar or monogram
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(ForgeSurfaceHigh)
                        .border(1.dp, ForgeBorder, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (avatarBmp != null) {
                        Image(
                            bitmap = avatarBmp!!.asImageBitmap(),
                            contentDescription = "TikTok account avatar",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            text = accountState.displayName.take(1).uppercase().ifBlank { "TT" },
                            style = MaterialTheme.typography.titleMedium,
                            color = if (accountState.isConnected) ForgeYellow else ForgeTextMuted,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (accountState.isConnected) {
                            accountState.displayName.ifBlank { "Connected TikTok Account" }
                        } else {
                            "TikTok Account"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = ForgeTextPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            accountState.isTokenExpired -> "Session expired — reconnect (queue preserved)"
                            accountState.isConnected && accountState.username.isNotBlank() -> "@${accountState.username}"
                            accountState.isConnected -> "Connected via official TikTok OAuth"
                            !accountState.isAppConfigured -> "Developer setup required first"
                            else -> "Not connected"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = when {
                            accountState.isTokenExpired -> ForgeCrimson
                            accountState.isConnected -> ForgeEmerald
                            else -> ForgeTextSecondary
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onOpenSetup,
                    modifier = Modifier.testTag("tiktok_open_setup_button")
                ) {
                    Icon(
                        Icons.Rounded.Settings,
                        contentDescription = "Open TikTok Developer Setup",
                        tint = ForgeTextPrimary
                    )
                }
            }

            if (accountState.isTokenExpired) {
                Surface(
                    color = ForgeCrimsonBg,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, ForgeCrimson.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.WarningAmber, null, tint = ForgeCrimson, modifier = Modifier.size(16.dp))
                        Text(
                            "OAuth token expired. Reconnect below — your scheduled queue is safe.",
                            style = MaterialTheme.typography.labelSmall,
                            color = ForgeTextPrimary
                        )
                    }
                }
            }

            if (!accountState.hasVerifiedMediaBaseUrl) {
                Surface(
                    color = ForgeAmberBg,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, ForgeYellow.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Security, null, tint = ForgeYellow, modifier = Modifier.size(16.dp))
                        Text(
                            "Before live uploads, add a domain-verified HTTPS media base URL in Setup (required by TikTok's PULL_FROM_URL photo API).",
                            style = MaterialTheme.typography.labelSmall,
                            color = ForgeYellow
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!accountState.isConnected || accountState.isTokenExpired) {
                    Button(
                        onClick = if (accountState.isAppConfigured) onConnectClick else onOpenSetup,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ForgeYellow,
                            contentColor = ForgeYellowOn
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("tiktok_connect_button")
                    ) {
                        Text(
                            text = when {
                                !accountState.isAppConfigured -> "Configure TikTok App"
                                accountState.isTokenExpired -> "Reconnect TikTok"
                                else -> "Connect TikTok"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    OutlinedButton(
                        onClick = onDisconnectClick,
                        enabled = !isUploading,
                        border = BorderStroke(1.dp, ForgeBorder),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("tiktok_disconnect_button")
                    ) {
                        Icon(Icons.Rounded.Logout, null, tint = ForgeTextSecondary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Disconnect", color = ForgeTextPrimary)
                    }
                }

                OutlinedButton(
                    onClick = onOpenSetup,
                    border = BorderStroke(1.dp, ForgeBorder),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Setup", color = ForgeTextPrimary)
                }
            }
        }
    }
}

@Composable
private fun PostingModeCard(
    accountState: TikTokAccountState,
    selectedMode: TikTokPostingMode,
    onSelectMode: (TikTokPostingMode) -> Unit,
    onOpenSetup: () -> Unit
) {
    val auditApproved = accountState.auditStatus.allowsPublicDirectPost
    Surface(
        color = ForgeSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, ForgeBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "Posting Mode",
                    style = MaterialTheme.typography.titleMedium,
                    color = ForgeTextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (auditApproved) ForgeEmeraldBg else ForgeAmberBg)
                        .border(
                            1.dp,
                            if (auditApproved) ForgeEmerald.copy(alpha = 0.4f) else ForgeYellow.copy(alpha = 0.4f),
                            RoundedCornerShape(6.dp)
                        )
                        .clickable { onOpenSetup() }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        "Audit: ${accountState.auditStatus.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (auditApproved) ForgeEmerald else ForgeYellow
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ModeSelectTile(
                    title = "Draft Mode",
                    subtitle = "Safe default • add product link in app",
                    selected = selectedMode == TikTokPostingMode.DRAFT || !auditApproved,
                    locked = false,
                    onClick = { onSelectMode(TikTokPostingMode.DRAFT) },
                    modifier = Modifier.weight(1f)
                )
                ModeSelectTile(
                    title = "Direct Post",
                    subtitle = if (auditApproved) "Public Content Posting API" else "Requires TikTok audit",
                    selected = selectedMode == TikTokPostingMode.DIRECT && auditApproved,
                    locked = !auditApproved,
                    onClick = { onSelectMode(TikTokPostingMode.DIRECT) },
                    modifier = Modifier.weight(1f)
                )
            }

            if (!auditApproved) {
                Text(
                    accountState.auditStatus.detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = ForgeTextSecondary
                )
            }
        }
    }
}

@Composable
private fun ModeSelectTile(
    title: String,
    subtitle: String,
    selected: Boolean,
    locked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (selected) ForgeAmberBg else ForgeSurfaceElevated,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) ForgeYellow else ForgeBorder
        ),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (locked) {
                    Icon(Icons.Rounded.Lock, null, tint = ForgeTextMuted, modifier = Modifier.size(14.dp))
                }
                Text(
                    title,
                    style = MaterialTheme.typography.labelLarge,
                    color = when {
                        selected -> ForgeYellow
                        locked -> ForgeTextMuted
                        else -> ForgeTextPrimary
                    },
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = ForgeTextSecondary,
                maxLines = 2
            )
        }
    }
}

@Composable
private fun TikTokQueueRowCard(
    item: TikTokQueueItem,
    auditStatus: TikTokAuditStatus,
    isConnected: Boolean,
    isUploadingAny: Boolean,
    onPostNowClick: () -> Unit,
    onEditTimeClick: () -> Unit,
    onRetryClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    Surface(
        color = ForgeSurface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            1.dp,
            when (item.status) {
                TikTokPostStatus.UPLOADING -> ForgeYellow
                TikTokPostStatus.FAILED -> ForgeCrimson.copy(alpha = 0.6f)
                else -> ForgeBorder
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    item.productTitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = ForgeTextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                TikTokStatusPill(item.status)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.Schedule, null, tint = ForgeTextSecondary, modifier = Modifier.size(14.dp))
                Text(
                    "${item.formattedChicagoTime()} • ${if (item.mode == TikTokPostingMode.DIRECT && !auditStatus.allowsPublicDirectPost) "Draft (audit gated)" else item.mode.displayName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ForgeTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (item.approvedCaption.isNotBlank()) {
                Text(
                    item.approvedCaption,
                    style = MaterialTheme.typography.bodySmall,
                    color = ForgeTextMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (item.publishId.isNotBlank()) {
                Text(
                    "TikTok ID: ${item.publishId}",
                    style = MaterialTheme.typography.labelSmall,
                    color = DraftBlue
                )
            }

            if (!item.errorReason.isNullOrBlank()) {
                Surface(
                    color = ForgeCrimsonBg,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, ForgeCrimson.copy(alpha = 0.4f))
                ) {
                    Text(
                        item.errorReason,
                        style = MaterialTheme.typography.labelSmall,
                        color = ForgeCrimson,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            HorizontalDivider(color = ForgeBorder)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = onEditTimeClick,
                    enabled = item.status != TikTokPostStatus.UPLOADING
                ) {
                    Icon(
                        Icons.Rounded.Schedule,
                        contentDescription = "Edit scheduled time",
                        tint = ForgeTextSecondary
                    )
                }
                IconButton(
                    onClick = onDeleteClick,
                    enabled = item.status != TikTokPostStatus.UPLOADING
                ) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = "Remove from posting queue",
                        tint = ForgeTextMuted
                    )
                }

                Spacer(Modifier.weight(1f))

                if (item.status == TikTokPostStatus.FAILED) {
                    OutlinedButton(
                        onClick = onRetryClick,
                        enabled = !isUploadingAny,
                        border = BorderStroke(1.dp, ForgeCrimson.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, null, tint = ForgeCrimson, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Retry", color = ForgeCrimson)
                    }
                }

                Button(
                    onClick = onPostNowClick,
                    enabled = item.status != TikTokPostStatus.UPLOADING && !isUploadingAny,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isConnected) ForgeYellow else ForgeSurfaceHigh,
                        contentColor = if (isConnected) ForgeYellowOn else ForgeTextPrimary,
                        disabledContainerColor = ForgeSurfaceElevated,
                        disabledContentColor = ForgeTextMuted
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("tiktok_post_now_${item.productId}")
                ) {
                    Icon(Icons.Rounded.Send, null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        when (item.status) {
                            TikTokPostStatus.IN_DRAFTS, TikTokPostStatus.POSTED -> "Post Again"
                            else -> "Post Now"
                        },
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun TikTokStatusPill(status: TikTokPostStatus, modifier: Modifier = Modifier) {
    val (fg, bg) = when (status) {
        TikTokPostStatus.QUEUED -> ForgeTextSecondary to ForgeSurfaceHigh
        TikTokPostStatus.UPLOADING -> ForgeYellow to ForgeAmberBg
        TikTokPostStatus.IN_DRAFTS -> DraftBlue to DraftBlueBg
        TikTokPostStatus.POSTED -> ForgeEmerald to ForgeEmeraldBg
        TikTokPostStatus.FAILED -> ForgeCrimson to ForgeCrimsonBg
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .border(1.dp, fg.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (status == TikTokPostStatus.UPLOADING) {
            CircularProgressIndicator(
                color = fg,
                strokeWidth = 1.6.dp,
                modifier = Modifier.size(10.dp)
            )
        }
        Text(
            text = status.label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            maxLines = 1
        )
    }
}
