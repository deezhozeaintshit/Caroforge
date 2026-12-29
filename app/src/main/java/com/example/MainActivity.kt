package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesomeMosaic
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.data.model.ProcessingStatus
import com.example.render.ExportManager
import com.example.ui.CarouselForgeViewModel
import com.example.ui.MAX_BATCH_SIZE
import com.example.ui.MobileStudioTab
import com.example.ui.components.ClearBatchConfirmDialog
import com.example.ui.components.CropEditorDialog
import com.example.ui.components.ExportDialog
import com.example.ui.components.InspectorPane
import com.example.ui.components.PreviewPane
import com.example.ui.components.QueuePane
import com.example.ui.theme.CarouselForgeTheme
import com.example.ui.theme.ForgeBorder
import com.example.ui.theme.ForgeObsidian
import com.example.ui.theme.ForgeSurface
import com.example.ui.theme.ForgeSurfaceElevated
import com.example.ui.theme.ForgeTextMuted
import com.example.ui.theme.ForgeTextPrimary
import com.example.ui.theme.ForgeTextSecondary
import com.example.ui.theme.ForgeYellow
import com.example.ui.theme.ForgeYellowOn

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before any UI or Firebase calls
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            CarouselForgeTheme {
                Surface(color = ForgeObsidian, modifier = Modifier.fillMaxSize()) {
                    CarouselForgeApp()
                }
            }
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
    val snackbarHostState = remember { SnackbarHostState() }

    val selectedProduct = remember(products, uiState.selectedProductId) {
        products.firstOrNull { it.id == uiState.selectedProductId } ?: products.firstOrNull()
    }
    val readyCount = remember(products) {
        products.count { it.status == ProcessingStatus.READY || it.extracted.productName.isNotBlank() }
    }

    LaunchedEffect(viewModel) {
        viewModel.toastEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // Zero-permission Android Photo Picker for batch screenshot upload (up to 60 images)
    val multiImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(MAX_BATCH_SIZE)
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.enqueueImages(uris)
        }
    }

    // Zero-permission single photo picker for per-slide image replacement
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
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                StudioTopBar(
                    totalCount = products.size,
                    readyCount = readyCount,
                    onExportBatch = { viewModel.exportBatchZip() }
                )
            },
            bottomBar = {
                if (!isWideStudio) {
                    NavigationBar(
                        containerColor = ForgeSurface,
                        contentColor = ForgeTextPrimary
                    ) {
                        NavigationBarItem(
                            selected = uiState.mobileTab == MobileStudioTab.QUEUE,
                            onClick = { viewModel.setMobileTab(MobileStudioTab.QUEUE) },
                            icon = { Icon(Icons.Rounded.ViewList, contentDescription = "Queue") },
                            label = {
                                Text(
                                    if (products.isEmpty()) "Queue" else "Queue (${products.size})",
                                    maxLines = 1
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = ForgeYellowOn,
                                selectedTextColor = ForgeYellow,
                                indicatorColor = ForgeYellow,
                                unselectedIconColor = ForgeTextSecondary,
                                unselectedTextColor = ForgeTextSecondary
                            )
                        )
                        NavigationBarItem(
                            selected = uiState.mobileTab == MobileStudioTab.PREVIEW,
                            onClick = { viewModel.setMobileTab(MobileStudioTab.PREVIEW) },
                            icon = { Icon(Icons.Rounded.Layers, contentDescription = "Preview") },
                            label = { Text("Preview", maxLines = 1) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = ForgeYellowOn,
                                selectedTextColor = ForgeYellow,
                                indicatorColor = ForgeYellow,
                                unselectedIconColor = ForgeTextSecondary,
                                unselectedTextColor = ForgeTextSecondary
                            )
                        )
                        NavigationBarItem(
                            selected = uiState.mobileTab == MobileStudioTab.INSPECT,
                            onClick = { viewModel.setMobileTab(MobileStudioTab.INSPECT) },
                            icon = { Icon(Icons.Rounded.Tune, contentDescription = "Inspect") },
                            label = { Text("Inspect", maxLines = 1) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = ForgeYellowOn,
                                selectedTextColor = ForgeYellow,
                                indicatorColor = ForgeYellow,
                                unselectedIconColor = ForgeTextSecondary,
                                unselectedTextColor = ForgeTextSecondary
                            )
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
                if (isWideStudio) {
                    // Wide / Tablet / Landscape 3-pane pro studio layout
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
                                .width(276.dp)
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
                            uiState = uiState,
                            onSelectInspectorTab = { viewModel.setInspectorTab(it) },
                            onSelectTone = { viewModel.setDefaultTone(it) },
                            onUpdateExtracted = { updater ->
                                selectedProduct?.let { viewModel.updateExtractedField(it.id, updater) }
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
                                .width(340.dp)
                                .fillMaxHeight()
                        )
                    }
                } else {
                    // Compact / Phone Studio Workspace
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
                        MobileStudioTab.INSPECT -> InspectorPane(
                            product = selectedProduct,
                            uiState = uiState,
                            onSelectInspectorTab = { viewModel.setInspectorTab(it) },
                            onSelectTone = { viewModel.setDefaultTone(it) },
                            onUpdateExtracted = { updater ->
                                selectedProduct?.let { viewModel.updateExtractedField(it.id, updater) }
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
                            }
                        )
                    }
                }
            }
        }
    }

    // Dialogs
    if (uiState.showClearConfirmDialog) {
        ClearBatchConfirmDialog(
            count = products.size,
            onConfirm = { viewModel.clearBatchConfirmed() },
            onDismiss = { viewModel.setClearConfirmVisible(false) }
        )
    }

    if (uiState.showCropEditor && selectedProduct != null) {
        CropEditorDialog(
            product = selectedProduct,
            onApplyCrop = { region -> viewModel.applyManualCrop(selectedProduct.id, region) },
            onDismiss = { viewModel.setCropEditorVisible(false) }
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
    onExportBatch: () -> Unit
) {
    Surface(
        color = ForgeSurface,
        border = BorderStroke(1.dp, ForgeBorder.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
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
                        "TikTok Shop Studio"
                    } else {
                        "$readyCount/$totalCount ready • Local saved"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = ForgeTextSecondary,
                    maxLines = 1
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
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("export_batch_zip_button")
            ) {
                Icon(Icons.Rounded.FolderZip, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (readyCount > 0) "ZIP ($readyCount)" else "Batch ZIP",
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1
                )
            }
        }
    }
}
