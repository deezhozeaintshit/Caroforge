package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesomeMosaic
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.data.model.ProcessingStatus
import com.example.data.tiktok.TikTokLimits
import com.example.render.ExportManager
import com.example.ui.CarouselForgeViewModel
import com.example.ui.InspectorTab
import com.example.ui.MAX_BATCH_SIZE
import com.example.ui.MobileStudioTab
import com.example.ui.components.ClearBatchConfirmDialog
import com.example.ui.components.CropEditorDialog
import com.example.ui.components.EditScheduleDialog
import com.example.ui.components.ExportDialog
import com.example.ui.components.InspectorPane
import com.example.ui.components.PostingPane
import com.example.ui.components.PreviewPane
import com.example.ui.components.QueuePane
import com.example.ui.components.ThemePickerDialog
import com.example.ui.components.TikTokConfirmPostDialog
import com.example.ui.components.TikTokSetupDialog
import com.example.ui.theme.CarouselForgeTheme
import com.example.ui.theme.ForgeAmberBg
import com.example.ui.theme.ForgeBorder
import com.example.ui.theme.ForgeCrimson
import com.example.ui.theme.ForgeObsidian
import com.example.ui.theme.ForgeSurface
import com.example.ui.theme.ForgeSurfaceElevated
import com.example.ui.theme.ForgeSurfaceHigh
import com.example.ui.theme.ForgeTextMuted
import com.example.ui.theme.ForgeTextPrimary
import com.example.ui.theme.ForgeTextSecondary
import com.example.ui.theme.ForgeYellow
import com.example.ui.theme.ForgeYellowOn

class MainActivity : ComponentActivity() {

    private val studioViewModel: CarouselForgeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI or Firebase calls
        configureAppCheck(this, intent)
        handleOAuthIntent(intent)

        enableEdgeToEdge()
        setContent {
            CarouselForgeTheme {
                Surface(color = ForgeObsidian, modifier = Modifier.fillMaxSize()) {
                    CarouselForgeApp(viewModel = studioViewModel)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleOAuthIntent(intent)
    }

    private fun handleOAuthIntent(intent: Intent?) {
        val uri: Uri = intent?.data ?: return
        if (uri.scheme == "carouselforge" && uri.host == "tiktok") {
            studioViewModel.handleTikTokOAuthCallback(uri)
        }
    }
}

@Composable
fun CarouselForgeApp(
    viewModel: CarouselForgeViewModel = viewModel()
) {
    val context = LocalContext.current
    val products by viewModel.products.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val tikTokAccount by viewModel.tikTokAccount.collectAsStateWithLifecycle()
    val tikTokMode by viewModel.tikTokMode.collectAsStateWithLifecycle()
    val tikTokQueue by viewModel.tikTokQueue.collectAsStateWithLifecycle()
    val tikTokLogs by viewModel.tikTokLogs.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val selectedProduct = remember(products, uiState.selectedProductId) {
        products.firstOrNull { it.id == uiState.selectedProductId } ?: products.firstOrNull()
    }
    val readyCount = remember(products) {
        products.count { it.status == ProcessingStatus.READY || it.extracted.productName.isNotBlank() }
    }
    val strictlyReadyCount = remember(products) {
        products.count { it.status == ProcessingStatus.READY }
    }
    val doneCount = remember(products) {
        products.count { it.status == ProcessingStatus.READY || it.status == ProcessingStatus.ERROR }
    }
    val hasActiveQueue = remember(products, uiState.isBatchRunning) {
        uiState.isBatchRunning || products.any { it.status == ProcessingStatus.WAITING || it.status == ProcessingStatus.READING }
    }

    val launchTikTokOAuth: () -> Unit = {
        val uri = viewModel.buildTikTokOAuthLaunchUri()
        if (uri != null) {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, uri))
            }.onFailure {
                viewModel.setTikTokSetupDialogVisible(true)
            }
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.toastEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val multiImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(MAX_BATCH_SIZE)
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.enqueueImages(uris)
        }
    }

    val singleReplacePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val prod = selectedProduct
        if (uri != null && prod != null) {
            viewModel.replaceSlideImage(prod.id, uiState.selectedSlideIndex, uri)
        }
    }

    val openBatchPicker = {
        multiImagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    val openReplacePicker = {
        singleReplacePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideStudio = maxWidth >= 840.dp

        Scaffold(
            containerColor = ForgeObsidian,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = {
                SnackbarHost(snackbarHostState) { data ->
                    Snackbar(
                        containerColor = ForgeSurfaceHigh,
                        contentColor = ForgeTextPrimary,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text(data.visuals.message, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            topBar = {
                StudioTopBar(
                    totalCount = products.size,
                    readyCount = readyCount,
                    doneCount = doneCount,
                    hasActiveQueue = hasActiveQueue,
                    isPaused = uiState.isBatchPaused,
                    isWideStudio = isWideStudio,
                    showWidePostingView = uiState.showWidePostingView,
                    tikTokQueueCount = tikTokQueue.size,
                    onToggleWidePosting = { viewModel.setWidePostingView(!uiState.showWidePostingView) },
                    onPause = { viewModel.pauseBatch() },
                    onResume = { viewModel.resumeBatch() },
                    onCancel = { viewModel.cancelBatch() },
                    onOpenThemes = { viewModel.setThemeSheetVisible(true) },
                    onExportBatch = { viewModel.exportBatchZip() }
                )
            },
            bottomBar = {
                if (!isWideStudio) {
                    NavigationBar(
                        containerColor = ForgeSurface,
                        contentColor = ForgeTextPrimary
                    ) {
                        val navColors = NavigationBarItemDefaults.colors(
                            selectedIconColor = ForgeYellowOn,
                            selectedTextColor = ForgeYellow,
                            indicatorColor = ForgeYellow,
                            unselectedIconColor = ForgeTextSecondary,
                            unselectedTextColor = ForgeTextSecondary
                        )
                        NavigationBarItem(
                            selected = uiState.mobileTab == MobileStudioTab.QUEUE,
                            onClick = { viewModel.setMobileTab(MobileStudioTab.QUEUE) },
                            icon = { Icon(Icons.Rounded.ViewList, contentDescription = "Queue") },
                            label = { Text("Queue", maxLines = 1) },
                            colors = navColors
                        )
                        NavigationBarItem(
                            selected = uiState.mobileTab == MobileStudioTab.PREVIEW,
                            onClick = { viewModel.setMobileTab(MobileStudioTab.PREVIEW) },
                            icon = { Icon(Icons.Rounded.Layers, contentDescription = "Preview") },
                            label = { Text("Preview", maxLines = 1) },
                            colors = navColors
                        )
                        NavigationBarItem(
                            selected = uiState.mobileTab == MobileStudioTab.EDIT,
                            onClick = { viewModel.setMobileTab(MobileStudioTab.EDIT) },
                            icon = { Icon(Icons.Rounded.Edit, contentDescription = "Edit") },
                            label = { Text("Edit", maxLines = 1) },
                            colors = navColors
                        )
                        NavigationBarItem(
                            selected = uiState.mobileTab == MobileStudioTab.CAPTION,
                            onClick = { viewModel.setMobileTab(MobileStudioTab.CAPTION) },
                            icon = { Icon(Icons.Rounded.ChatBubbleOutline, contentDescription = "Caption") },
                            label = { Text("Caption", maxLines = 1) },
                            colors = navColors
                        )
                        NavigationBarItem(
                            selected = uiState.mobileTab == MobileStudioTab.POSTING,
                            onClick = { viewModel.setMobileTab(MobileStudioTab.POSTING) },
                            icon = { Icon(Icons.Rounded.Send, contentDescription = "Posting") },
                            label = { Text("Posting", maxLines = 1) },
                            colors = navColors,
                            modifier = Modifier.testTag("nav_tab_posting")
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isWideStudio && uiState.showWidePostingView) {
                    BackHandler { viewModel.setWidePostingView(false) }
                    PostingPane(
                        accountState = tikTokAccount,
                        postingMode = tikTokMode,
                        queueItems = tikTokQueue,
                        logs = tikTokLogs,
                        readyProductCount = strictlyReadyCount,
                        isQueuePaused = uiState.isTikTokQueuePaused,
                        isUploading = uiState.isTikTokUploading,
                        onConnectClick = launchTikTokOAuth,
                        onDisconnectClick = { viewModel.disconnectTikTok() },
                        onOpenSetup = { viewModel.setTikTokSetupDialogVisible(true) },
                        onSelectMode = { viewModel.setTikTokPostingMode(it) },
                        onGenerateSchedule = { viewModel.generateTikTokSchedule() },
                        onPauseQueue = { viewModel.pauseTikTokQueue() },
                        onResumeQueue = { viewModel.resumeTikTokQueue() },
                        onCancelPendingQueue = { viewModel.cancelPendingTikTokQueue() },
                        onRetryAllFailed = { viewModel.retryAllFailedTikTokItems() },
                        onPostNowClick = { viewModel.requestPostNowConfirmation(it) },
                        onEditTimeClick = { viewModel.openEditScheduleDialog(it) },
                        onRetryItem = { viewModel.retrySingleTikTokItem(it) },
                        onDeleteQueueItem = { viewModel.deleteTikTokQueueItem(it) },
                        onExportCsv = { viewModel.exportPostingLogCsv() }
                    )
                } else if (isWideStudio) {
                    // Desktop / Tablet 3-column studio (320 | flex | 360)
                    Row(modifier = Modifier.fillMaxSize()) {
                        QueuePane(
                            products = products,
                            uiState = uiState,
                            onPickImages = openBatchPicker,
                            onPasteClipboard = { viewModel.pasteFromClipboard(context) },
                            onSelectProduct = { id -> viewModel.selectProduct(id, switchToPreviewOnCompact = false) },
                            onPause = { viewModel.pauseBatch() },
                            onResume = { viewModel.resumeBatch() },
                            onCancelBatch = { viewModel.cancelBatch() },
                            onRetryProduct = { viewModel.retryProduct(it) },
                            onRetryAllErrors = { viewModel.retryAllErrors() },
                            onDeleteProduct = { viewModel.deleteProduct(it) },
                            onClearBatchClick = { viewModel.setClearConfirmVisible(true) },
                            modifier = Modifier
                                .width(320.dp)
                                .fillMaxHeight()
                        )
                        VerticalDivider(color = ForgeBorder)
                        PreviewPane(
                            product = selectedProduct,
                            uiState = uiState,
                            imageStorage = viewModel.imageStorage,
                            onSelectSlide = { viewModel.selectSlide(it) },
                            onSelectTheme = { viewModel.setTheme(it) },
                            onToggleRatio = { viewModel.toggleAspectRatio() },
                            onReplaceSlideImage = openReplacePicker,
                            onAdjustCrop = { viewModel.setCropEditorVisible(true) },
                            onRegenerateSlide = {
                                selectedProduct?.let { viewModel.regenerateSlide(it.id, uiState.selectedSlideIndex) }
                            },
                            onExportSingleSlide = {
                                selectedProduct?.let { viewModel.exportSingleSlide(it, uiState.selectedSlideIndex) }
                            },
                            onExportProductZip = {
                                selectedProduct?.let { viewModel.exportProductZip(it) }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                        VerticalDivider(color = ForgeBorder)
                        InspectorPane(
                            product = selectedProduct,
                            allProducts = products,
                            uiState = uiState,
                            onSelectInspectorTab = { viewModel.setInspectorTab(it) },
                            onSelectTone = { viewModel.setDefaultTone(it) },
                            onUpdateExtracted = { key, updater ->
                                selectedProduct?.let { viewModel.updateExtractedField(it.id, key, updater) }
                            },
                            onGenerateCarousel = {
                                selectedProduct?.let { viewModel.generateCarouselFromFields(it.id) }
                            },
                            onUpdateSlide = { idx, updater ->
                                selectedProduct?.let { viewModel.updateSlide(it.id, idx, updater) }
                            },
                            onRegenerateSlide = { idx ->
                                selectedProduct?.let { viewModel.regenerateSlide(it.id, idx) }
                            },
                            onRegenerateHooks = {
                                selectedProduct?.let { viewModel.regenerateHooks(it.id) }
                            },
                            onSwapHook = { hook ->
                                selectedProduct?.let { viewModel.swapHookToSlide1(it.id, hook) }
                            },
                            onResetSlideImage = { idx ->
                                selectedProduct?.let { viewModel.resetSlideImageToCrop(it.id, idx) }
                            },
                            onUpdateCaption = { updater ->
                                selectedProduct?.let { viewModel.updateCaptionPack(it.id, updater) }
                            },
                            onCopyCaption = {
                                selectedProduct?.let { viewModel.copyCaptionToClipboard(context, it) }
                            },
                            onCopyText = { label, text ->
                                viewModel.copyTextToClipboard(context, label, text)
                            },
                            modifier = Modifier
                                .width(360.dp)
                                .fillMaxHeight()
                        )
                    }
                } else {
                    // Mobile 4-tab studio: Queue / Preview / Edit / Caption
                    when (uiState.mobileTab) {
                        MobileStudioTab.QUEUE -> QueuePane(
                            products = products,
                            uiState = uiState,
                            onPickImages = openBatchPicker,
                            onPasteClipboard = { viewModel.pasteFromClipboard(context) },
                            onSelectProduct = { id -> viewModel.selectProduct(id, switchToPreviewOnCompact = true) },
                            onPause = { viewModel.pauseBatch() },
                            onResume = { viewModel.resumeBatch() },
                            onCancelBatch = { viewModel.cancelBatch() },
                            onRetryProduct = { viewModel.retryProduct(it) },
                            onRetryAllErrors = { viewModel.retryAllErrors() },
                            onDeleteProduct = { viewModel.deleteProduct(it) },
                            onClearBatchClick = { viewModel.setClearConfirmVisible(true) }
                        )
                        MobileStudioTab.PREVIEW -> PreviewPane(
                            product = selectedProduct,
                            uiState = uiState,
                            imageStorage = viewModel.imageStorage,
                            onSelectSlide = { viewModel.selectSlide(it) },
                            onSelectTheme = { viewModel.setTheme(it) },
                            onToggleRatio = { viewModel.toggleAspectRatio() },
                            onReplaceSlideImage = openReplacePicker,
                            onAdjustCrop = { viewModel.setCropEditorVisible(true) },
                            onRegenerateSlide = {
                                selectedProduct?.let { viewModel.regenerateSlide(it.id, uiState.selectedSlideIndex) }
                            },
                            onExportSingleSlide = {
                                selectedProduct?.let { viewModel.exportSingleSlide(it, uiState.selectedSlideIndex) }
                            },
                            onExportProductZip = {
                                selectedProduct?.let { viewModel.exportProductZip(it) }
                            }
                        )
                        MobileStudioTab.EDIT -> InspectorPane(
                            product = selectedProduct,
                            allProducts = products,
                            uiState = uiState.copy(
                                inspectorTab = if (uiState.inspectorTab == InspectorTab.CAPTION) InspectorTab.FIELDS else uiState.inspectorTab
                            ),
                            onSelectInspectorTab = { viewModel.setInspectorTab(it) },
                            onSelectTone = { viewModel.setDefaultTone(it) },
                            onUpdateExtracted = { key, updater ->
                                selectedProduct?.let { viewModel.updateExtractedField(it.id, key, updater) }
                            },
                            onGenerateCarousel = {
                                selectedProduct?.let { viewModel.generateCarouselFromFields(it.id) }
                            },
                            onUpdateSlide = { idx, updater ->
                                selectedProduct?.let { viewModel.updateSlide(it.id, idx, updater) }
                            },
                            onRegenerateSlide = { idx ->
                                selectedProduct?.let { viewModel.regenerateSlide(it.id, idx) }
                            },
                            onRegenerateHooks = {
                                selectedProduct?.let { viewModel.regenerateHooks(it.id) }
                            },
                            onSwapHook = { hook ->
                                selectedProduct?.let { viewModel.swapHookToSlide1(it.id, hook) }
                            },
                            onResetSlideImage = { idx ->
                                selectedProduct?.let { viewModel.resetSlideImageToCrop(it.id, idx) }
                            },
                            onUpdateCaption = { updater ->
                                selectedProduct?.let { viewModel.updateCaptionPack(it.id, updater) }
                            },
                            onCopyCaption = {
                                selectedProduct?.let { viewModel.copyCaptionToClipboard(context, it) }
                            },
                            onCopyText = { label, text ->
                                viewModel.copyTextToClipboard(context, label, text)
                            },
                            forcedTab = if (uiState.inspectorTab == InspectorTab.CAPTION) InspectorTab.FIELDS else uiState.inspectorTab
                        )
                        MobileStudioTab.CAPTION -> InspectorPane(
                            product = selectedProduct,
                            allProducts = products,
                            uiState = uiState,
                            onSelectInspectorTab = { viewModel.setInspectorTab(it) },
                            onSelectTone = { viewModel.setDefaultTone(it) },
                            onUpdateExtracted = { key, updater ->
                                selectedProduct?.let { viewModel.updateExtractedField(it.id, key, updater) }
                            },
                            onGenerateCarousel = {
                                selectedProduct?.let { viewModel.generateCarouselFromFields(it.id) }
                            },
                            onUpdateSlide = { idx, updater ->
                                selectedProduct?.let { viewModel.updateSlide(it.id, idx, updater) }
                            },
                            onRegenerateSlide = { idx ->
                                selectedProduct?.let { viewModel.regenerateSlide(it.id, idx) }
                            },
                            onRegenerateHooks = {
                                selectedProduct?.let { viewModel.regenerateHooks(it.id) }
                            },
                            onSwapHook = { hook ->
                                selectedProduct?.let { viewModel.swapHookToSlide1(it.id, hook) }
                            },
                            onResetSlideImage = { idx ->
                                selectedProduct?.let { viewModel.resetSlideImageToCrop(it.id, idx) }
                            },
                            onUpdateCaption = { updater ->
                                selectedProduct?.let { viewModel.updateCaptionPack(it.id, updater) }
                            },
                            onCopyCaption = {
                                selectedProduct?.let { viewModel.copyCaptionToClipboard(context, it) }
                            },
                            onCopyText = { label, text ->
                                viewModel.copyTextToClipboard(context, label, text)
                            },
                            forcedTab = InspectorTab.CAPTION,
                            showTabStrip = false
                        )
                        MobileStudioTab.POSTING -> {
                            BackHandler { viewModel.setMobileTab(MobileStudioTab.QUEUE) }
                            PostingPane(
                                accountState = tikTokAccount,
                                postingMode = tikTokMode,
                                queueItems = tikTokQueue,
                                logs = tikTokLogs,
                                readyProductCount = strictlyReadyCount,
                                isQueuePaused = uiState.isTikTokQueuePaused,
                                isUploading = uiState.isTikTokUploading,
                                onConnectClick = launchTikTokOAuth,
                                onDisconnectClick = { viewModel.disconnectTikTok() },
                                onOpenSetup = { viewModel.setTikTokSetupDialogVisible(true) },
                                onSelectMode = { viewModel.setTikTokPostingMode(it) },
                                onGenerateSchedule = { viewModel.generateTikTokSchedule() },
                                onPauseQueue = { viewModel.pauseTikTokQueue() },
                                onResumeQueue = { viewModel.resumeTikTokQueue() },
                                onCancelPendingQueue = { viewModel.cancelPendingTikTokQueue() },
                                onRetryAllFailed = { viewModel.retryAllFailedTikTokItems() },
                                onPostNowClick = { viewModel.requestPostNowConfirmation(it) },
                                onEditTimeClick = { viewModel.openEditScheduleDialog(it) },
                                onRetryItem = { viewModel.retrySingleTikTokItem(it) },
                                onDeleteQueueItem = { viewModel.deleteTikTokQueueItem(it) },
                                onExportCsv = { viewModel.exportPostingLogCsv() }
                            )
                        }
                    }
                }
            }
        }
    }

    if (uiState.showClearConfirmDialog) {
        ClearBatchConfirmDialog(
            count = products.size,
            onConfirm = { viewModel.clearBatchConfirmed() },
            onDismiss = { viewModel.setClearConfirmVisible(false) }
        )
    }

    if (uiState.showThemeSheet) {
        ThemePickerDialog(
            selectedTheme = uiState.theme,
            onSelectTheme = { viewModel.setTheme(it) },
            onDismiss = { viewModel.setThemeSheetVisible(false) }
        )
    }

    if (uiState.showCropEditor && selectedProduct != null) {
        CropEditorDialog(
            product = selectedProduct,
            onApplyCrop = { region -> viewModel.applyManualCrop(selectedProduct.id, region) },
            onDismiss = { viewModel.setCropEditorVisible(false) }
        )
    }

    if (uiState.showTikTokSetupDialog) {
        TikTokSetupDialog(
            accountState = tikTokAccount,
            onSaveCredentials = { key, secret, mediaUrl, audit ->
                viewModel.saveTikTokSetup(key, secret, mediaUrl, audit)
            },
            onClearCredentials = { viewModel.clearTikTokCredentials() },
            onCopyRedirectUrl = {
                viewModel.copyTextToClipboard(context, "Redirect URL", TikTokLimits.REDIRECT_URI)
            },
            onDismiss = { viewModel.setTikTokSetupDialogVisible(false) }
        )
    }

    val confirmItem = uiState.pendingConfirmQueueItem
    if (confirmItem != null) {
        val confirmProduct = remember(products, confirmItem.productId) {
            products.firstOrNull { it.id == confirmItem.productId }
        }
        TikTokConfirmPostDialog(
            queueItem = confirmItem,
            product = confirmProduct,
            imageStorage = viewModel.imageStorage,
            theme = uiState.theme,
            ratio = uiState.aspectRatio,
            auditStatus = tikTokAccount.auditStatus,
            isDuplicateWarning = uiState.duplicateWarningForConfirm,
            isUploading = uiState.isTikTokUploading,
            onConfirmUpload = { aiLabel, linkChecked, dupConfirmed ->
                viewModel.confirmAndUploadTikTokItem(confirmItem, aiLabel, linkChecked, dupConfirmed)
            },
            onDismiss = { viewModel.dismissConfirmPostDialog() }
        )
    }

    val editingItem = uiState.editingScheduleItem
    if (editingItem != null) {
        EditScheduleDialog(
            item = editingItem,
            onSaveTimestamp = { ts -> viewModel.updateTikTokScheduleTime(editingItem, ts) },
            onDismiss = { viewModel.openEditScheduleDialog(null) }
        )
    }

    ExportDialog(
        state = uiState.exportState,
        onCancel = { viewModel.cancelExport() },
        onShare = { result ->
            val shareIntent = ExportManager.buildShareIntent(context, result)
            context.startActivity(Intent.createChooser(shareIntent, "Save or Share ${result.fileName}"))
        },
        onDismiss = { viewModel.dismissExportDialog() }
    )
}

@Composable
private fun StudioTopBar(
    totalCount: Int,
    readyCount: Int,
    doneCount: Int,
    hasActiveQueue: Boolean,
    isPaused: Boolean,
    isWideStudio: Boolean,
    showWidePostingView: Boolean,
    tikTokQueueCount: Int,
    onToggleWidePosting: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onOpenThemes: () -> Unit,
    onExportBatch: () -> Unit
) {
    Surface(
        color = ForgeSurface,
        border = BorderStroke(1.dp, ForgeBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(ForgeYellow),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesomeMosaic,
                        contentDescription = "CarouselForge",
                        tint = ForgeYellowOn,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "CarouselForge",
                        style = MaterialTheme.typography.titleMedium,
                        color = ForgeTextPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (totalCount == 0) {
                            "8-slide studio • <50 words"
                        } else {
                            "$doneCount/$totalCount done • $readyCount ready"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = ForgeTextSecondary,
                        maxLines = 1
                    )
                }

                if (hasActiveQueue) {
                    IconButton(onClick = if (isPaused) onResume else onPause) {
                        Icon(
                            if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                            contentDescription = if (isPaused) "Resume batch" else "Pause batch",
                            tint = ForgeYellow
                        )
                    }
                    IconButton(onClick = onCancel) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Cancel batch",
                            tint = ForgeCrimson
                        )
                    }
                }

                if (isWideStudio) {
                    OutlinedButton(
                        onClick = onToggleWidePosting,
                        border = BorderStroke(1.dp, if (showWidePostingView) ForgeYellow else ForgeBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (showWidePostingView) ForgeAmberBg else ForgeSurfaceElevated,
                            contentColor = if (showWidePostingView) ForgeYellow else ForgeTextPrimary
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("top_posting_toggle_button")
                    ) {
                        Icon(
                            if (showWidePostingView) Icons.Rounded.Layers else Icons.Rounded.Send,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = when {
                                showWidePostingView -> "Studio"
                                tikTokQueueCount > 0 -> "Posting ($tikTokQueueCount)"
                                else -> "Posting"
                            },
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }

                IconButton(onClick = onOpenThemes, modifier = Modifier.testTag("top_theme_button")) {
                    Icon(
                        Icons.Rounded.Palette,
                        contentDescription = "Switch slide theme",
                        tint = ForgeTextPrimary
                    )
                }

                Button(
                    onClick = onExportBatch,
                    enabled = readyCount > 0,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ForgeYellow,
                        contentColor = ForgeYellowOn,
                        disabledContainerColor = ForgeSurfaceElevated,
                        disabledContentColor = ForgeTextMuted
                    ),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("export_batch_zip_button")
                ) {
                    Icon(Icons.Rounded.FolderZip, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (readyCount > 0) "Export ($readyCount)" else "Export",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }

            if (totalCount > 0 && hasActiveQueue) {
                LinearProgressIndicator(
                    progress = { (doneCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f) },
                    color = ForgeYellow,
                    trackColor = ForgeSurfaceHigh,
                    strokeCap = StrokeCap.Butt,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                )
            }
        }
    }
}
