package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CarouselTheme
import com.example.data.model.ComplianceWarning
import com.example.data.model.ConfidenceLevel
import com.example.data.model.ProcessingStatus
import com.example.data.model.WORD_BUDGET_LIMIT
import com.example.ui.theme.ForgeAmberBg
import com.example.ui.theme.ForgeBorder
import com.example.ui.theme.ForgeCrimson
import com.example.ui.theme.ForgeCrimsonBg
import com.example.ui.theme.ForgeEmerald
import com.example.ui.theme.ForgeEmeraldBg
import com.example.ui.theme.ForgeSurfaceElevated
import com.example.ui.theme.ForgeSurfaceHigh
import com.example.ui.theme.ForgeTextMuted
import com.example.ui.theme.ForgeTextPrimary
import com.example.ui.theme.ForgeTextSecondary
import com.example.ui.theme.ForgeYellow
import com.example.ui.theme.ForgeYellowOn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

@Composable
fun rememberThumbnailBitmap(path: String?, maxDim: Int = 220): Bitmap? {
    val bitmap by produceState<Bitmap?>(initialValue = null, path, maxDim) {
        value = if (path.isNullOrBlank()) null else withContext(Dispatchers.IO) {
            val file = File(path)
            if (!file.exists()) return@withContext null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null
            var sample = 1
            var largest = max(bounds.outWidth, bounds.outHeight)
            while (largest / 2 >= maxDim) {
                sample *= 2
                largest /= 2
            }
            BitmapFactory.decodeFile(
                file.absolutePath,
                BitmapFactory.Options().apply { inSampleSize = sample }
            )
        }
    }
    return bitmap
}

@Composable
fun StatusPill(status: ProcessingStatus, modifier: Modifier = Modifier) {
    val (label, fg, bg) = when (status) {
        ProcessingStatus.WAITING -> Triple("WAITING", ForgeTextSecondary, ForgeSurfaceHigh)
        ProcessingStatus.READING -> Triple("READING", ForgeYellow, ForgeAmberBg)
        ProcessingStatus.READY -> Triple("READY", ForgeEmerald, ForgeEmeraldBg)
        ProcessingStatus.ERROR -> Triple("ERROR", ForgeCrimson, ForgeCrimsonBg)
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .border(1.dp, fg.copy(alpha = 0.25f), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        when (status) {
            ProcessingStatus.READING -> CircularProgressIndicator(
                color = fg,
                strokeWidth = 1.6.dp,
                modifier = Modifier.size(10.dp)
            )
            ProcessingStatus.READY -> Icon(
                Icons.Rounded.CheckCircle,
                contentDescription = label,
                tint = fg,
                modifier = Modifier.size(12.dp)
            )
            ProcessingStatus.ERROR -> Icon(
                Icons.Rounded.ErrorOutline,
                contentDescription = label,
                tint = fg,
                modifier = Modifier.size(12.dp)
            )
            ProcessingStatus.WAITING -> Icon(
                Icons.Rounded.HourglassTop,
                contentDescription = label,
                tint = fg,
                modifier = Modifier.size(12.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            maxLines = 1
        )
    }
}

@Composable
fun WordBudgetPill(wordCount: Int, modifier: Modifier = Modifier) {
    val over = wordCount >= WORD_BUDGET_LIMIT
    val near = wordCount >= 44 && !over
    val fg = when {
        over -> ForgeCrimson
        near -> ForgeYellow
        else -> ForgeEmerald
    }
    val bg = when {
        over -> ForgeCrimsonBg
        near -> ForgeAmberBg
        else -> ForgeEmeraldBg
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(1.dp, fg.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (over) {
            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = fg, modifier = Modifier.size(13.dp))
        }
        Text(
            text = "$wordCount/$WORD_BUDGET_LIMIT words",
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            maxLines = 1
        )
    }
}

@Composable
fun DashedUploadContainer(
    highlight: Boolean = false,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val strokeColor = if (highlight) ForgeYellow else ForgeBorder
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (highlight) ForgeAmberBg else ForgeSurfaceElevated)
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            drawRoundRect(
                color = strokeColor,
                cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
                style = Stroke(
                    width = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
                )
            )
        }
        Box(modifier = Modifier.padding(16.dp)) {
            content()
        }
    }
}

@Composable
fun ComplianceWarningBanner(
    warnings: List<ComplianceWarning>,
    modifier: Modifier = Modifier
) {
    if (warnings.isEmpty()) return
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = ForgeCrimsonBg,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, ForgeCrimson.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = "Compliance warning",
                    tint = ForgeCrimson,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "${warnings.size} COMPLIANCE FLAG${if (warnings.size == 1) "" else "S"}",
                    style = MaterialTheme.typography.labelMedium,
                    color = ForgeCrimson,
                    fontWeight = FontWeight.Bold
                )
            }
            warnings.take(4).forEach { w ->
                Text(
                    text = "• [${w.location}] ${w.category}: ${w.message}",
                    style = MaterialTheme.typography.bodySmall,
                    color = ForgeTextPrimary.copy(alpha = 0.92f)
                )
            }
            if (warnings.size > 4) {
                Text(
                    text = "+${warnings.size - 4} more flag(s) to review before posting.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ForgeTextSecondary
                )
            }
        }
    }
}

@Composable
fun ConfidenceField(
    label: String,
    value: String,
    confidence: ConfidenceLevel,
    isEdited: Boolean,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    singleLine: Boolean = true,
    minLines: Int = 1
) {
    val isLow = confidence.isLow
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isLow) ForgeYellow else ForgeTextSecondary
                )
                if (isEdited) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(ForgeYellow)
                    )
                }
            }
            if (isLow) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(ForgeAmberBg)
                        .border(1.dp, ForgeYellow.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "check this",
                        style = MaterialTheme.typography.labelSmall,
                        color = ForgeYellow
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .clip(RoundedCornerShape(12.dp))
        ) {
            if (isLow) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .fillMaxHeight()
                        .background(ForgeYellow)
                )
            }
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                placeholder = {
                    Text(
                        placeholder.ifBlank { "Not visible in screenshot" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = ForgeTextMuted
                    )
                },
                singleLine = singleLine,
                minLines = minLines,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = ForgeTextPrimary),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = if (isLow) ForgeAmberBg.copy(alpha = 0.5f) else ForgeSurfaceElevated,
                    unfocusedContainerColor = if (isLow) ForgeAmberBg.copy(alpha = 0.35f) else ForgeSurfaceElevated,
                    focusedBorderColor = ForgeYellow,
                    unfocusedBorderColor = if (isLow) ForgeYellow.copy(alpha = 0.45f) else ForgeBorder,
                    cursorColor = ForgeYellow
                ),
                shape = if (isLow) {
                    RoundedCornerShape(topEnd = 12.dp, bottomEnd = 12.dp)
                } else RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
            )
        }
    }
}

/**
 * Visual swatch card displaying an actual mini slide preview of the theme,
 * instead of a bare color dot.
 */
@Composable
fun ThemePreviewCard(
    theme: CarouselTheme,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .width(104.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = ForgeSurfaceElevated,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) ForgeYellow else ForgeBorder
        )
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Mini slide preview mockup
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(62.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(theme.bgColor))
                    .border(1.dp, Color(theme.panelBorderColor).copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                    .padding(6.dp)
            ) {
                // Top kicker pill
                Box(
                    modifier = Modifier
                        .width(24.dp)
                        .height(7.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color(theme.accentColor))
                        .align(Alignment.TopStart)
                )
                // Mini slide counter 1/8
                Box(
                    modifier = Modifier
                        .width(14.dp)
                        .height(7.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color(theme.textPrimaryColor).copy(alpha = 0.35f))
                        .align(Alignment.TopEnd)
                )
                // Mini headline backing panel
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color(theme.panelColor))
                        .border(1.dp, Color(theme.panelBorderColor).copy(alpha = 0.45f), RoundedCornerShape(5.dp))
                        .padding(horizontal = 5.dp, vertical = 5.dp)
                        .align(Alignment.BottomStart),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.85f)
                            .height(5.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color(theme.textPrimaryColor))
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.55f)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color(theme.accentColor))
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = theme.shortName,
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) ForgeYellow else ForgeTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (selected) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(ForgeYellow),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.Check,
                            contentDescription = "Selected theme",
                            tint = ForgeYellowOn,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }
            }
        }
    }
}

fun formatFileSize(bytes: Long): String {
    return when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${bytes / 1024} KB"
        else -> String.format("%.1f MB", bytes / (1024f * 1024f))
    }
}
