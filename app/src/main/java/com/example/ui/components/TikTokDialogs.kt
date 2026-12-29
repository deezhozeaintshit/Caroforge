package com.example.ui.components

import android.graphics.Bitmap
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.ImageStorageManager
import com.example.data.model.AspectRatioMode
import com.example.data.model.CarouselTheme
import com.example.data.model.ProductItem
import com.example.data.model.SLIDE_COUNT
import com.example.data.tiktok.TikTokAccountState
import com.example.data.tiktok.TikTokAuditStatus
import com.example.data.tiktok.TikTokLimits
import com.example.data.tiktok.TikTokPostingMode
import com.example.data.tiktok.TikTokQueueItem
import com.example.data.tiktok.TikTokScheduleHelper
import com.example.render.SlideRenderer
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
import java.util.Calendar
import java.util.TimeZone

@Composable
fun TikTokSetupDialog(
    accountState: TikTokAccountState,
    onSaveCredentials: (
        clientKey: String?,
        clientSecret: String?,
        mediaBaseUrl: String?,
        auditStatus: TikTokAuditStatus
    ) -> Unit,
    onClearCredentials: () -> Unit,
    onCopyRedirectUrl: () -> Unit,
    onDismiss: () -> Unit
) {
    // Write-only fields: never pre-populated with stored secrets
    var clientKeyInput by remember { mutableStateOf("") }
    var clientSecretInput by remember { mutableStateOf("") }
    var mediaBaseUrlInput by remember(accountState.verifiedMediaBaseUrl) {
        mutableStateOf(accountState.verifiedMediaBaseUrl)
    }
    var selectedAudit by remember(accountState.auditStatus) {
        mutableStateOf(accountState.auditStatus)
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = ForgeSurface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, ForgeBorder),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .heightIn(max = 760.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Security,
                            contentDescription = "TikTok API Setup",
                            tint = ForgeYellow,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                "TikTok Developer Setup",
                                style = MaterialTheme.typography.titleMedium,
                                color = ForgeTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Official Login Kit + Content Posting API v2",
                                style = MaterialTheme.typography.labelSmall,
                                color = ForgeTextSecondary
                            )
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("tiktok_setup_close")) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close setup", tint = ForgeTextSecondary)
                    }
                }
                HorizontalDivider(color = ForgeBorder)

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Step-by-step developer portal checklist
                    Surface(
                        color = ForgeSurfaceElevated,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ForgeBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                "DEVELOPER PORTAL CHECKLIST",
                                style = MaterialTheme.typography.labelSmall,
                                color = ForgeYellow,
                                fontWeight = FontWeight.Bold
                            )
                            SetupChecklistStep("1", "Create an app at developers.tiktok.com (no password ever stored here).")
                            SetupChecklistStep("2", "Enable Login Kit and Content Posting API products on your app.")
                            SetupChecklistStep("3", "Request scopes: ${TikTokLimits.REQUIRED_SCOPES}")
                            SetupChecklistStep("4", "Paste the Redirect URL below into Login Kit settings.")
                            SetupChecklistStep("5", "Verify your HTTPS image hosting domain for photo PULL_FROM_URL.")
                            SetupChecklistStep("6", "Submit TikTok App Audit before enabling public Direct Post.")
                        }
                    }

                    // Copyable Redirect URL
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "REDIRECT URL (COPY INTO TIKTOK PORTAL)",
                            style = MaterialTheme.typography.labelSmall,
                            color = ForgeTextSecondary
                        )
                        Surface(
                            color = ForgeSurfaceHigh,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, ForgeBorder)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = TikTokLimits.REDIRECT_URI,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ForgeYellow,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                IconButton(
                                    onClick = onCopyRedirectUrl,
                                    modifier = Modifier.testTag("tiktok_copy_redirect")
                                ) {
                                    Icon(
                                        Icons.Rounded.ContentCopy,
                                        contentDescription = "Copy redirect URL",
                                        tint = ForgeTextPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            "Required scopes: ${TikTokLimits.REQUIRED_SCOPES}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ForgeTextMuted
                        )
                    }

                    // Write-only Client Key & Client Secret
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.Lock, null, tint = ForgeTextSecondary, modifier = Modifier.size(15.dp))
                            Text(
                                "ENCRYPTED CREDENTIALS (WRITE-ONLY)",
                                style = MaterialTheme.typography.labelSmall,
                                color = ForgeTextSecondary
                            )
                        }

                        OutlinedTextField(
                            value = clientKeyInput,
                            onValueChange = {
                                clientKeyInput = it
                                validationError = null
                            },
                            label = { Text(if (accountState.hasClientKey) "Client Key (Saved — enter to replace)" else "Client Key") },
                            placeholder = { Text(if (accountState.hasClientKey) "••••••••••• saved securely" else "awxxxxxxxxxxxxxxxx") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = ForgeSurfaceElevated,
                                unfocusedContainerColor = ForgeSurfaceElevated,
                                focusedBorderColor = ForgeYellow,
                                unfocusedBorderColor = if (accountState.hasClientKey) ForgeEmerald.copy(alpha = 0.5f) else ForgeBorder,
                                cursorColor = ForgeYellow,
                                focusedTextColor = ForgeTextPrimary,
                                unfocusedTextColor = ForgeTextPrimary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tiktok_client_key_input")
                        )

                        OutlinedTextField(
                            value = clientSecretInput,
                            onValueChange = {
                                clientSecretInput = it
                                validationError = null
                            },
                            label = { Text(if (accountState.hasClientSecret) "Client Secret (Saved — enter to replace)" else "Client Secret") },
                            placeholder = { Text(if (accountState.hasClientSecret) "••••••••••• saved securely" else "Paste TikTok Client Secret") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = ForgeSurfaceElevated,
                                unfocusedContainerColor = ForgeSurfaceElevated,
                                focusedBorderColor = ForgeYellow,
                                unfocusedBorderColor = if (accountState.hasClientSecret) ForgeEmerald.copy(alpha = 0.5f) else ForgeBorder,
                                cursorColor = ForgeYellow,
                                focusedTextColor = ForgeTextPrimary,
                                unfocusedTextColor = ForgeTextPrimary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tiktok_client_secret_input")
                        )

                        Text(
                            "Stored encrypted in Android Keystore (AES-256-GCM). Never shown again after saving.",
                            style = MaterialTheme.typography.labelSmall,
                            color = ForgeTextMuted
                        )
                    }

                    // Verified HTTPS Media Base URL (honest TikTok photo API requirement)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "VERIFIED HTTPS MEDIA BASE URL (FOR PHOTO UPLOADS)",
                            style = MaterialTheme.typography.labelSmall,
                            color = ForgeTextSecondary
                        )
                        OutlinedTextField(
                            value = mediaBaseUrlInput,
                            onValueChange = {
                                mediaBaseUrlInput = it
                                validationError = null
                            },
                            placeholder = { Text("https://media.yourdomain.com/carousels") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = ForgeSurfaceElevated,
                                unfocusedContainerColor = ForgeSurfaceElevated,
                                focusedBorderColor = ForgeYellow,
                                unfocusedBorderColor = ForgeBorder,
                                cursorColor = ForgeYellow,
                                focusedTextColor = ForgeTextPrimary,
                                unfocusedTextColor = ForgeTextPrimary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tiktok_media_url_input")
                        )
                        Text(
                            "TikTok's photo Content Posting API v2 uses PULL_FROM_URL (domain-verified public HTTPS URLs), not raw local files. CarouselForge will not fake an upload without a verified HTTPS URL.",
                            style = MaterialTheme.typography.labelSmall,
                            color = ForgeTextMuted
                        )
                    }

                    // Audit Status Selector
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "TIKTOK APP AUDIT STATUS",
                            style = MaterialTheme.typography.labelSmall,
                            color = ForgeTextSecondary
                        )
                        TikTokAuditStatus.entries.forEach { status ->
                            val selected = selectedAudit == status
                            Surface(
                                color = if (selected) ForgeAmberBg else ForgeSurfaceElevated,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) ForgeYellow else ForgeBorder
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { selectedAudit = status }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = if (status == TikTokAuditStatus.APPROVED) Icons.Rounded.CheckCircle else Icons.Rounded.Lock,
                                        contentDescription = null,
                                        tint = if (selected) ForgeYellow else ForgeTextMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            status.label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (selected) ForgeYellow else ForgeTextPrimary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            status.detail,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ForgeTextSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (validationError != null) {
                        Text(
                            validationError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = ForgeCrimson
                        )
                    }

                    if (accountState.hasClientKey || accountState.hasClientSecret) {
                        OutlinedButton(
                            onClick = onClearCredentials,
                            border = BorderStroke(1.dp, ForgeCrimson.copy(alpha = 0.5f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ForgeCrimson),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Text("Remove Saved Credentials")
                        }
                    }
                }

                HorizontalDivider(color = ForgeBorder)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        border = BorderStroke(1.dp, ForgeBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ForgeTextPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            val cleanUrl = mediaBaseUrlInput.trim()
                            if (cleanUrl.isNotEmpty() && !cleanUrl.startsWith("https://")) {
                                validationError = "Media Base URL must start with https://"
                                return@Button
                            }
                            onSaveCredentials(
                                clientKeyInput.trim().takeIf { it.isNotEmpty() },
                                clientSecretInput.trim().takeIf { it.isNotEmpty() },
                                cleanUrl,
                                selectedAudit
                            )
                            clientKeyInput = ""
                            clientSecretInput = ""
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ForgeYellow,
                            contentColor = ForgeYellowOn
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("tiktok_save_setup_button")
                    ) {
                        Text("Save Securely", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupChecklistStep(number: String, text: String) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(ForgeSurfaceHigh),
            contentAlignment = Alignment.Center
        ) {
            Text(
                number,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = ForgeYellow
            )
        }
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = ForgeTextPrimary,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
fun TikTokConfirmPostDialog(
    queueItem: TikTokQueueItem,
    product: ProductItem?,
    imageStorage: ImageStorageManager,
    theme: CarouselTheme,
    ratio: AspectRatioMode,
    auditStatus: TikTokAuditStatus,
    isDuplicateWarning: Boolean,
    isUploading: Boolean,
    onConfirmUpload: (aiLabel: Boolean, productLinkChecked: Boolean, duplicateConfirmed: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    // Default ON whenever AI imagery or AI copy was used (CarouselForge always generates AI copy)
    var aiLabelEnabled by remember(queueItem.id) { mutableStateOf(true) }
    var productLinkChecked by remember(queueItem.id) { mutableStateOf(queueItem.productLinkChecked) }
    var duplicateAcknowledged by remember(queueItem.id) { mutableStateOf(false) }

    val effectiveMode = if (queueItem.mode == TikTokPostingMode.DIRECT && auditStatus.allowsPublicDirectPost) {
        TikTokPostingMode.DIRECT
    } else {
        TikTokPostingMode.DRAFT
    }

    val slideNumbers = remember { (0 until SLIDE_COUNT).toList() }
    val slideRatio = if (ratio == AspectRatioMode.PORTRAIT_4_5) 4f / 5f else 9f / 16f

    Dialog(
        onDismissRequest = { if (!isUploading) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = ForgeSurface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, ForgeBorder),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .heightIn(max = 780.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Confirm TikTok Upload",
                            style = MaterialTheme.typography.titleMedium,
                            color = ForgeTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "${effectiveMode.displayName} • ${queueItem.productTitle}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ForgeYellow,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        enabled = !isUploading,
                        modifier = Modifier.testTag("tiktok_confirm_close")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cancel upload", tint = ForgeTextSecondary)
                    }
                }
                HorizontalDivider(color = ForgeBorder)

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (isDuplicateWarning) {
                        Surface(
                            color = ForgeCrimsonBg,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, ForgeCrimson.copy(alpha = 0.6f))
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Rounded.WarningAmber, null, tint = ForgeCrimson, modifier = Modifier.size(18.dp))
                                    Text(
                                        "ALREADY UPLOADED BEFORE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ForgeCrimson,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    "This carousel was already sent to TikTok drafts or posted. Confirm below if you intentionally want to send it a second time.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ForgeTextPrimary
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { duplicateAcknowledged = !duplicateAcknowledged }
                                ) {
                                    Checkbox(
                                        checked = duplicateAcknowledged,
                                        onCheckedChange = { duplicateAcknowledged = it },
                                        colors = CheckboxDefaults.colors(checkedColor = ForgeCrimson)
                                    )
                                    Text(
                                        "Send this carousel again anyway",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ForgeTextPrimary
                                    )
                                }
                            }
                        }
                    }

                    if (queueItem.mode == TikTokPostingMode.DIRECT && !auditStatus.allowsPublicDirectPost) {
                        Surface(
                            color = ForgeAmberBg,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, ForgeYellow.copy(alpha = 0.45f))
                        ) {
                            Text(
                                "Audit status is '${auditStatus.label}'. This upload will stay in Drafts/Inbox until TikTok approves Direct Post.",
                                style = MaterialTheme.typography.bodySmall,
                                color = ForgeYellow,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    // Slides preview strip in order
                    Text(
                        "SLIDES IN ORDER (${SLIDE_COUNT} TOTAL)",
                        style = MaterialTheme.typography.labelSmall,
                        color = ForgeTextSecondary
                    )
                    if (product != null) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(slideNumbers) { idx ->
                                val previewBmp by produceState<Bitmap?>(null, product.id, idx, theme, ratio) {
                                    value = withContext(Dispatchers.IO) {
                                        runCatching {
                                            SlideRenderer.renderSlide(
                                                context = context,
                                                imageStorage = imageStorage,
                                                product = product,
                                                slideIndex = idx,
                                                theme = theme,
                                                ratio = ratio,
                                                scale = 0.25f
                                            )
                                        }.getOrNull()
                                    }
                                }
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(86.dp)
                                            .aspectRatio(slideRatio)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(ForgeSurfaceElevated)
                                            .border(1.dp, ForgeBorder, RoundedCornerShape(8.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (previewBmp != null) {
                                            Image(
                                                bitmap = previewBmp!!.asImageBitmap(),
                                                contentDescription = "Slide ${idx + 1}",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.matchParentSize()
                                            )
                                        } else {
                                            CircularProgressIndicator(
                                                color = ForgeYellow,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        "${idx + 1}/${SLIDE_COUNT}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ForgeTextMuted
                                    )
                                }
                            }
                        }
                    } else {
                        Text(
                            "Source product no longer exists in batch. Return to Queue before uploading.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ForgeCrimson
                        )
                    }

                    // Locked Caption & Hashtags (cannot change after approval)
                    Surface(
                        color = ForgeSurfaceElevated,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ForgeBorder)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.Lock, null, tint = ForgeTextMuted, modifier = Modifier.size(14.dp))
                                Text(
                                    "LOCKED CAPTION & HASHTAGS",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ForgeTextSecondary
                                )
                            }
                            Text(
                                queueItem.fullApprovedCaption().ifBlank { "(No caption set)" },
                                style = MaterialTheme.typography.bodySmall,
                                color = ForgeTextPrimary
                            )
                            if (queueItem.approvedPinnedComment.isNotBlank()) {
                                HorizontalDivider(color = ForgeBorder)
                                Text(
                                    "PINNED COMMENT",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ForgeTextSecondary
                                )
                                Text(
                                    queueItem.approvedPinnedComment,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ForgeTextSecondary
                                )
                            }
                            Text(
                                "${queueItem.fullApprovedCaption().length}/${TikTokLimits.MAX_CAPTION_LENGTH} chars • Caption locked after approval",
                                style = MaterialTheme.typography.labelSmall,
                                color = ForgeTextMuted
                            )
                        }
                    }

                    // AI-generated content label toggle (defaulted ON)
                    Surface(
                        color = ForgeSurfaceElevated,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, if (aiLabelEnabled) ForgeYellow.copy(alpha = 0.45f) else ForgeBorder)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "AI-generated content label",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = ForgeTextPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    "Defaulted ON because CarouselForge generated AI copy${if (product?.usesAnyAiImagery == true) " and AI imagery" else ""}.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ForgeTextSecondary
                                )
                            }
                            Switch(
                                checked = aiLabelEnabled,
                                onCheckedChange = { aiLabelEnabled = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = ForgeYellowOn,
                                    checkedTrackColor = ForgeYellow
                                ),
                                modifier = Modifier.testTag("tiktok_ai_label_switch")
                            )
                        }
                    }

                    // Mandatory checklist item for TikTok Shop product anchor
                    Surface(
                        color = ForgeSurfaceElevated,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, if (productLinkChecked) ForgeEmerald.copy(alpha = 0.45f) else ForgeBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { productLinkChecked = !productLinkChecked }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = productLinkChecked,
                                onCheckedChange = { productLinkChecked = it },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = ForgeEmerald,
                                    checkmarkColor = ForgeObsidian
                                ),
                                modifier = Modifier.testTag("tiktok_product_link_checkbox")
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Add product link in TikTok before posting",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = ForgeTextPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    "TikTok's Content Posting API cannot attach the Shop product anchor automatically.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ForgeTextSecondary
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = ForgeBorder)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        enabled = !isUploading,
                        border = BorderStroke(1.dp, ForgeBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ForgeTextPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text("Cancel")
                    }
                    val canSubmit = product != null &&
                        !isUploading &&
                        (!isDuplicateWarning || duplicateAcknowledged)
                    Button(
                        onClick = {
                            onConfirmUpload(aiLabelEnabled, productLinkChecked, duplicateAcknowledged)
                        },
                        enabled = canSubmit,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ForgeYellow,
                            contentColor = ForgeYellowOn,
                            disabledContainerColor = ForgeSurfaceHigh,
                            disabledContentColor = ForgeTextMuted
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier
                            .weight(1.3f)
                            .height(48.dp)
                            .testTag("tiktok_confirm_upload_button")
                    ) {
                        if (isUploading) {
                            CircularProgressIndicator(
                                color = ForgeYellowOn,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(Icons.Rounded.Send, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (effectiveMode == TikTokPostingMode.DIRECT) "Direct Post" else "Upload Draft",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EditScheduleDialog(
    item: TikTokQueueItem,
    onSaveTimestamp: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val chicagoTz = remember { TimeZone.getTimeZone(TikTokLimits.SCHEDULE_TIMEZONE_ID) }
    var workingMs by remember(item.id) { mutableStateOf(item.scheduledAtMs) }
    val cal = remember(workingMs) {
        Calendar.getInstance(chicagoTz).apply { timeInMillis = workingMs }
    }
    var hour24 by remember(workingMs) { mutableIntStateOf(cal.get(Calendar.HOUR_OF_DAY)) }
    var minute by remember(workingMs) { mutableIntStateOf(cal.get(Calendar.MINUTE)) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = ForgeSurface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, ForgeBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Schedule, null, tint = ForgeYellow)
                    Text(
                        "Edit Schedule Time",
                        style = MaterialTheme.typography.titleMedium,
                        color = ForgeTextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    TikTokScheduleHelper.formatChicagoDateTime(workingMs),
                    style = MaterialTheme.typography.bodyMedium,
                    color = ForgeYellow,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "Timezone: ${TikTokLimits.SCHEDULE_TIMEZONE_ID}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ForgeTextSecondary
                )

                // Day shift controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { workingMs = TikTokScheduleHelper.shiftDays(workingMs, -1) },
                        border = BorderStroke(1.dp, ForgeBorder),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("-1 Day", color = ForgeTextPrimary)
                    }
                    OutlinedButton(
                        onClick = { workingMs = TikTokScheduleHelper.shiftDays(workingMs, 1) },
                        border = BorderStroke(1.dp, ForgeBorder),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("+1 Day", color = ForgeTextPrimary)
                    }
                }

                // Hour & Minute steppers
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TimeStepper(
                        label = "Hour (24h)",
                        value = hour24.toString().padStart(2, '0'),
                        onDec = {
                            val next = (hour24 + 23) % 24
                            workingMs = TikTokScheduleHelper.adjustHourMinute(workingMs, next, minute)
                        },
                        onInc = {
                            val next = (hour24 + 1) % 24
                            workingMs = TikTokScheduleHelper.adjustHourMinute(workingMs, next, minute)
                        }
                    )
                    Text(":", style = MaterialTheme.typography.headlineSmall, color = ForgeTextSecondary)
                    TimeStepper(
                        label = "Minute",
                        value = minute.toString().padStart(2, '0'),
                        onDec = {
                            val next = (minute + 45) % 60
                            workingMs = TikTokScheduleHelper.adjustHourMinute(workingMs, hour24, next)
                        },
                        onInc = {
                            val next = (minute + 15) % 60
                            workingMs = TikTokScheduleHelper.adjustHourMinute(workingMs, hour24, next)
                        }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        border = BorderStroke(1.dp, ForgeBorder),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("Cancel", color = ForgeTextPrimary)
                    }
                    Button(
                        onClick = { onSaveTimestamp(workingMs) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ForgeYellow,
                            contentColor = ForgeYellowOn
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("Save Time", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun TimeStepper(
    label: String,
    value: String,
    onDec: () -> Unit,
    onInc: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = ForgeTextSecondary)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(onClick = onDec) {
                Icon(Icons.Rounded.Remove, contentDescription = "Decrease $label", tint = ForgeTextPrimary)
            }
            Surface(
                color = ForgeSurfaceHigh,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, ForgeBorder)
            ) {
                Text(
                    value,
                    style = MaterialTheme.typography.titleMedium,
                    color = ForgeYellow,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
            IconButton(onClick = onInc) {
                Icon(Icons.Rounded.Add, contentDescription = "Increase $label", tint = ForgeTextPrimary)
            }
        }
    }
}
