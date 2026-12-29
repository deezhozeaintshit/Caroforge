package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.WarningAmber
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CarouselTheme
import com.example.data.model.ComplianceWarning
import com.example.data.model.ConfidenceLevel
import com.example.data.model.ProcessingStatus
import com.example.ui.theme.ForgeAmber
import com.example.ui.theme.ForgeAmberBg
import com.example.ui.theme.ForgeBlue
import com.example.ui.theme.ForgeBlueBg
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
    val (label, fg, bg, icon) = when (status) {
        ProcessingStatus.WAITING -> Quad("WAITING", ForgeTextSecondary, ForgeSurfaceHigh, Icons.Rounded.HourglassTop)
        ProcessingStatus.READING -> Quad("READING", ForgeBlue, ForgeBlueBg, Icons.Rounded.AutoAwesome)
        ProcessingStatus.READY -> Quad("READY", ForgeEmerald, ForgeEmeraldBg, Icons.Rounded.CheckCircle)
        ProcessingStatus.ERROR -> Quad("ERROR", ForgeCrimson, ForgeCrimsonBg, Icons.Rounded.ErrorOutline)
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            maxLines = 1
        )
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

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
            modifier = Modifier.padding(12.dp),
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
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    singleLine: Boolean = true,
    minLines: Int = 1
) {
    val isLow = confidence.isLow
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (isLow) ForgeAmber else ForgeTextSecondary
            )
            if (confidence != ConfidenceLevel.NONE || value.isNotBlank()) {
                val (badgeText, badgeColor, badgeBg) = when (confidence) {
                    ConfidenceLevel.HIGH -> Triple("HIGH", ForgeEmerald, ForgeEmeraldBg)
                    ConfidenceLevel.MEDIUM -> Triple("MED", ForgeBlue, ForgeBlueBg)
                    ConfidenceLevel.LOW -> Triple("CHECK", ForgeAmber, ForgeAmberBg)
                    ConfidenceLevel.NONE -> Triple("MANUAL", ForgeTextMuted, ForgeSurfaceHigh)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(badgeBg)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeColor
                    )
                }
            }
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
                focusedContainerColor = if (isLow) ForgeAmberBg.copy(alpha = 0.65f) else ForgeSurfaceElevated,
                unfocusedContainerColor = if (isLow) ForgeAmberBg.copy(alpha = 0.5f) else ForgeSurfaceElevated,
                focusedBorderColor = if (isLow) ForgeAmber else ForgeYellow,
                unfocusedBorderColor = if (isLow) ForgeAmber.copy(alpha = 0.85f) else ForgeBorder,
                cursorColor = ForgeYellow
            ),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
        )
    }
}

@Composable
fun ThemeSwatchChip(
    theme: CarouselTheme,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) ForgeSurfaceHigh else ForgeSurfaceElevated,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) ForgeYellow else ForgeBorder
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(Color(theme.bgColor))
                    .border(2.5.dp, Color(theme.accentColor), CircleShape)
            )
            Text(
                text = theme.shortName,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) ForgeYellow else ForgeTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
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
