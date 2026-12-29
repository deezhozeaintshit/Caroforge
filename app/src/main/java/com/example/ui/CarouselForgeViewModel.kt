package com.example.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.CarouselAiService
import com.example.data.local.AppDatabase
import com.example.data.local.BatchRepository
import com.example.data.local.ImageStorageManager
import com.example.data.model.AspectRatioMode
import com.example.data.model.CaptionPack
import com.example.data.model.CarouselSlide
import com.example.data.model.CarouselTheme
import com.example.data.model.ComplianceGuard
import com.example.data.model.ConfidenceLevel
import com.example.data.model.CopyTone
import com.example.data.model.CropRegion
import com.example.data.model.ExtractedProductData
import com.example.data.model.ProcessingStatus
import com.example.data.model.ProductItem
import com.example.data.model.SLIDE_COUNT
import com.example.data.model.SlideType
import com.example.data.model.WORD_BUDGET_LIMIT
import com.example.data.local.TikTokLogEntity
import com.example.data.local.TikTokQueueEntity
import com.example.data.tiktok.TikTokAccountState
import com.example.data.tiktok.TikTokApiClient
import com.example.data.tiktok.TikTokApiException
import com.example.data.tiktok.TikTokAuditStatus
import com.example.data.tiktok.TikTokLimits
import com.example.data.tiktok.TikTokLogEntry
import com.example.data.tiktok.TikTokPostStatus
import com.example.data.tiktok.TikTokPostingMode
import com.example.data.tiktok.TikTokQueueItem
import com.example.data.tiktok.TikTokScheduleHelper
import com.example.data.tiktok.TikTokSecureStore
import com.example.render.ExportManager
import com.example.render.ExportResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.TimeZone
import java.util.UUID

private const val TAG = "CarouselForgeVM"
const val MAX_BATCH_SIZE = 60

enum class MobileStudioTab { QUEUE, PREVIEW, EDIT, CAPTION, POSTING }
enum class InspectorTab { FIELDS, COPY_HOOKS, CAPTION }

sealed interface ExportUiState {
    data object Idle : ExportUiState
    data class Running(val label: String, val done: Int, val total: Int) : ExportUiState
    data class Completed(val result: ExportResult) : ExportUiState
    data class Error(val message: String) : ExportUiState
}

data class StudioUiState(
    val selectedProductId: String? = null,
    val selectedSlideIndex: Int = 0,
    val theme: CarouselTheme = CarouselTheme.BOLD_COMMERCE,
    val aspectRatio: AspectRatioMode = AspectRatioMode.PORTRAIT_4_5,
    val defaultTone: CopyTone = CopyTone.HYPE,
    val mobileTab: MobileStudioTab = MobileStudioTab.QUEUE,
    val inspectorTab: InspectorTab = InspectorTab.FIELDS,
    val showWidePostingView: Boolean = false,
    val isBatchRunning: Boolean = false,
    val isBatchPaused: Boolean = false,
    val activeProcessingId: String? = null,
    val isRegeneratingCopy: Boolean = false,
    val isRegeneratingSlide: Boolean = false,
    val isRegeneratingHooks: Boolean = false,
    val renderRevision: Int = 0,
    val exportState: ExportUiState = ExportUiState.Idle,
    val showClearConfirmDialog: Boolean = false,
    val showCropEditor: Boolean = false,
    val showThemeSheet: Boolean = false,
    val showTikTokSetupDialog: Boolean = false,
    val isTikTokQueuePaused: Boolean = false,
    val isTikTokUploading: Boolean = false,
    val pendingConfirmQueueItem: TikTokQueueItem? = null,
    val duplicateWarningForConfirm: Boolean = false,
    val editingScheduleItem: TikTokQueueItem? = null
)

class CarouselForgeViewModel(application: Application) : AndroidViewModel(application) {

    private val database = AppDatabase.getInstance(application)
    val imageStorage = ImageStorageManager(application)
    private val repository = BatchRepository(application, database.productDao(), imageStorage)
    private val aiService = CarouselAiService()
    private val tikTokStore = TikTokSecureStore(application)
    private val tikTokQueueDao = database.tikTokQueueDao()
    private val tikTokLogDao = database.tikTokLogDao()

    val products: StateFlow<List<ProductItem>> = repository.productsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val tikTokQueue: StateFlow<List<TikTokQueueItem>> = tikTokQueueDao.observeAll()
        .map { rows -> rows.map { it.toDomain() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val tikTokLogs: StateFlow<List<TikTokLogEntry>> = tikTokLogDao.observeAll()
        .map { rows -> rows.map { it.toDomain() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _tikTokAccount = MutableStateFlow(tikTokStore.readAccountState())
    val tikTokAccount: StateFlow<TikTokAccountState> = _tikTokAccount.asStateFlow()

    private val _tikTokMode = MutableStateFlow(tikTokStore.getPreferredMode())
    val tikTokMode: StateFlow<TikTokPostingMode> = _tikTokMode.asStateFlow()

    private val _uiState = MutableStateFlow(
        StudioUiState(
            theme = repository.getSelectedTheme(),
            aspectRatio = repository.getAspectRatio(),
            defaultTone = repository.getDefaultTone()
        )
    )
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

    private var queueJob: Job? = null
    private var exportJob: Job? = null

    init {
        viewModelScope.launch {
            // Reset any item left stuck in READING from a prior process kill back to WAITING
            val existing = repository.getAllProducts()
            var resetAny = false
            existing.forEach { item ->
                if (item.status == ProcessingStatus.READING) {
                    repository.saveProduct(
                        item.copy(status = ProcessingStatus.WAITING, progress = 0f, statusDetail = "Queued")
                    )
                    resetAny = true
                }
            }
            if (existing.isNotEmpty() && _uiState.value.selectedProductId == null) {
                _uiState.update { it.copy(selectedProductId = existing.first().id) }
            }
            if (resetAny || existing.any { it.status == ProcessingStatus.WAITING }) {
                startBatchProcessing()
            }
        }
    }

    // ---------- Upload & Clipboard ----------

    fun enqueueImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val current = repository.getAllProducts()
            val remainingSlots = (MAX_BATCH_SIZE - current.size).coerceAtLeast(0)
            if (remainingSlots == 0) {
                _toastEvents.tryEmit("Batch limit reached ($MAX_BATCH_SIZE max). Clear or export some products first.")
                return@launch
            }
            val accepted = uris.take(remainingSlots)
            var nextOrder = (current.maxOfOrNull { it.orderIndex } ?: -1) + 1
            val newItems = mutableListOf<ProductItem>()
            var decodeErrors = 0

            accepted.forEachIndexed { idx, uri ->
                val id = UUID.randomUUID().toString()
                val fallback = "screenshot-${nextOrder + 1}.jpg"
                try {
                    val (path, fileName) = imageStorage.saveFromUri(uri, id, fallback)
                    newItems.add(
                        ProductItem(
                            id = id,
                            orderIndex = nextOrder++,
                            sourceFileName = fileName,
                            screenshotPath = path,
                            status = ProcessingStatus.WAITING,
                            progress = 0f,
                            statusDetail = "Waiting in queue",
                            tone = _uiState.value.defaultTone
                        )
                    )
                } catch (e: Exception) {
                    Log.e(TAG, "Failed importing image $uri", e)
                    decodeErrors++
                }
            }

            if (newItems.isNotEmpty()) {
                repository.saveAll(newItems)
                if (_uiState.value.selectedProductId == null) {
                    _uiState.update { it.copy(selectedProductId = newItems.first().id) }
                }
                val skippedMsg = if (uris.size > accepted.size) " (${uris.size - accepted.size} over 60 limit skipped)" else ""
                _toastEvents.tryEmit("Added ${newItems.size} screenshot${if (newItems.size == 1) "" else "s"}$skippedMsg")
                if (!_uiState.value.isBatchPaused) {
                    startBatchProcessing()
                }
            }
            if (decodeErrors > 0) {
                _toastEvents.tryEmit("Could not read $decodeErrors file(s). Use PNG, JPG, or WebP.")
            }
        }
    }

    fun pasteFromClipboard(context: Context) {
        viewModelScope.launch {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val clip = cm?.primaryClip
            if (clip == null || clip.itemCount == 0) {
                _toastEvents.tryEmit("No image found in clipboard.")
                return@launch
            }
            val uris = mutableListOf<Uri>()
            for (i in 0 until clip.itemCount) {
                clip.getItemAt(i)?.uri?.let { uri ->
                    val mime = context.contentResolver.getType(uri).orEmpty()
                    if (mime.startsWith("image/") || uri.scheme == "content") {
                        uris.add(uri)
                    }
                }
            }
            if (uris.isNotEmpty()) {
                enqueueImages(uris)
            } else {
                _toastEvents.tryEmit("Copy a screenshot image to clipboard first, then tap Paste.")
            }
        }
    }

    fun replaceSlideImage(productId: String, slideIndex: Int, uri: Uri) {
        viewModelScope.launch {
            val item = repository.getProduct(productId) ?: return@launch
            try {
                val (path, _) = imageStorage.saveFromUri(
                    uri,
                    "${productId}_s${slideIndex}_${System.currentTimeMillis()}",
                    "slide-${slideIndex + 1}.jpg"
                )
                val updatedSlides = item.slides.map { s ->
                    if (s.index == slideIndex) {
                        imageStorage.deleteFileQuietly(s.customImagePath)
                        s.copy(customImagePath = path, useProductCrop = false)
                    } else s
                }
                repository.saveProduct(item.copy(slides = updatedSlides))
                bumpRenderRevision()
                _toastEvents.tryEmit("Slide ${slideIndex + 1} image updated.")
            } catch (e: Exception) {
                Log.e(TAG, "Failed replacing slide image", e)
                _toastEvents.tryEmit("Could not load replacement image.")
            }
        }
    }

    fun resetSlideImageToCrop(productId: String, slideIndex: Int) {
        viewModelScope.launch {
            val item = repository.getProduct(productId) ?: return@launch
            val updatedSlides = item.slides.map { s ->
                if (s.index == slideIndex) {
                    imageStorage.deleteFileQuietly(s.customImagePath)
                    s.copy(customImagePath = null, useProductCrop = true)
                } else s
            }
            repository.saveProduct(item.copy(slides = updatedSlides))
            bumpRenderRevision()
        }
    }

    // ---------- Batch Queue Controls ----------

    fun startBatchProcessing() {
        if (queueJob?.isActive == true) return
        _uiState.update { it.copy(isBatchPaused = false, isBatchRunning = true) }

        queueJob = viewModelScope.launch {
            try {
                while (true) {
                    if (_uiState.value.isBatchPaused) break
                    val nextItem = repository.getAllProducts()
                        .firstOrNull { it.status == ProcessingStatus.WAITING }
                        ?: break
                    processSingleProduct(nextItem)
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _uiState.update { it.copy(isBatchRunning = false, activeProcessingId = null) }
            }
        }
    }

    fun pauseBatch() {
        _uiState.update { it.copy(isBatchPaused = true) }
        queueJob?.cancel()
        queueJob = null
        viewModelScope.launch {
            repository.getAllProducts().filter { it.status == ProcessingStatus.READING }.forEach { item ->
                repository.saveProduct(item.copy(status = ProcessingStatus.WAITING, statusDetail = "Paused", progress = 0f))
            }
            _uiState.update { it.copy(isBatchRunning = false, activeProcessingId = null) }
        }
    }

    fun resumeBatch() {
        _uiState.update { it.copy(isBatchPaused = false) }
        startBatchProcessing()
    }

    fun cancelBatch() {
        queueJob?.cancel()
        queueJob = null
        viewModelScope.launch {
            val all = repository.getAllProducts()
            all.filter { it.status == ProcessingStatus.WAITING || it.status == ProcessingStatus.READING }
                .forEach { item ->
                    repository.saveProduct(
                        item.copy(
                            status = ProcessingStatus.ERROR,
                            progress = 0f,
                            statusDetail = "Cancelled",
                            errorMessage = "Batch cancelled. Tap Retry or edit fields manually."
                        )
                    )
                }
            _uiState.update { it.copy(isBatchRunning = false, isBatchPaused = false, activeProcessingId = null) }
            _toastEvents.tryEmit("Batch stopped. Finished products are preserved.")
        }
    }

    fun retryProduct(productId: String) {
        viewModelScope.launch {
            val item = repository.getProduct(productId) ?: return@launch
            repository.saveProduct(
                item.copy(
                    status = ProcessingStatus.WAITING,
                    progress = 0f,
                    statusDetail = "Retrying…",
                    errorMessage = null
                )
            )
            if (!_uiState.value.isBatchPaused) {
                startBatchProcessing()
            }
        }
    }

    fun retryAllErrors() {
        viewModelScope.launch {
            val errored = repository.getAllProducts().filter { it.status == ProcessingStatus.ERROR }
            if (errored.isEmpty()) return@launch
            errored.forEach { item ->
                repository.saveProduct(
                    item.copy(
                        status = ProcessingStatus.WAITING,
                        progress = 0f,
                        statusDetail = "Queued for retry",
                        errorMessage = null
                    )
                )
            }
            resumeBatch()
        }
    }

    private suspend fun processSingleProduct(initial: ProductItem) {
        _uiState.update { it.copy(activeProcessingId = initial.id) }
        val attemptLimit = 2
        var lastError: Exception? = null

        for (attempt in 1..attemptLimit) {
            try {
                // Phase 1: Vision Extraction
                repository.saveProduct(
                    initial.copy(
                        status = ProcessingStatus.READING,
                        progress = 0.25f,
                        statusDetail = if (attempt == 1) "Reading screenshot…" else "Retrying vision read…",
                        errorMessage = null,
                        retryCount = attempt - 1
                    )
                )
                val visionBitmap = imageStorage.loadForVision(initial.screenshotPath, maxDimension = 1280)
                    ?: throw IllegalStateException("Could not load saved screenshot.")
                val extracted = try {
                    aiService.extractProductFromScreenshot(visionBitmap)
                } finally {
                    visionBitmap.recycle()
                }

                // Phase 2: Crop Product Hero Photo
                repository.saveProduct(
                    initial.copy(
                        status = ProcessingStatus.READING,
                        progress = 0.55f,
                        statusDetail = "Cropping hero photo…",
                        extracted = extracted
                    )
                )
                val (cropPath, cropUsable) = imageStorage.cropProductRegion(
                    screenshotPath = initial.screenshotPath,
                    region = extracted.cropRegion,
                    productId = initial.id
                )

                // Phase 3: Generate 6 Slides + Caption + Hooks
                repository.saveProduct(
                    initial.copy(
                        status = ProcessingStatus.READING,
                        progress = 0.80f,
                        statusDetail = "Writing 8 slides & caption…",
                        extracted = extracted,
                        cropPath = cropPath,
                        cropUsable = cropUsable
                    )
                )
                val tone = initial.tone
                val generated = aiService.generateCarouselAndCaption(extracted, tone)
                val warnings = ComplianceGuard.scanProduct(
                    extracted = extracted,
                    slides = generated.slides,
                    alternativeHooks = generated.alternativeHooks,
                    captionPack = generated.captionPack
                )

                val readyItem = initial.copy(
                    status = ProcessingStatus.READY,
                    progress = 1f,
                    statusDetail = "Ready",
                    errorMessage = null,
                    cropPath = cropPath,
                    cropUsable = cropUsable,
                    extracted = extracted,
                    slides = generated.slides,
                    alternativeHooks = generated.alternativeHooks,
                    captionPack = generated.captionPack,
                    complianceWarnings = warnings
                )
                repository.saveProduct(readyItem)
                bumpRenderRevision()
                return
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                Log.e(TAG, "Processing failed for ${initial.id} (attempt $attempt)", e)
                val msg = e.message.orEmpty().lowercase()
                // Do not retry non-transient client/app-check errors or unreadable images
                if ("unreadable" in msg || "could not be read" in msg || "403" in msg || "app check" in msg || "400" in msg) {
                    break
                }
            }
        }

        val errMsg = lastError?.localizedMessage?.takeIf { it.isNotBlank() }
            ?: "Could not read screenshot — edit fields manually."
        val fallbackUserMsg = if (errMsg.lowercase().contains("could not be read")) {
            "Could not read screenshot — edit fields manually."
        } else {
            errMsg
        }
        repository.saveProduct(
            initial.copy(
                status = ProcessingStatus.ERROR,
                progress = 0f,
                statusDetail = "Needs review",
                errorMessage = fallbackUserMsg
            )
        )
    }

    // ---------- Selection & UI Controls ----------

    fun selectProduct(productId: String, switchToPreviewOnCompact: Boolean = false) {
        _uiState.update {
            it.copy(
                selectedProductId = productId,
                selectedSlideIndex = 0,
                mobileTab = if (switchToPreviewOnCompact) MobileStudioTab.PREVIEW else it.mobileTab
            )
        }
    }

    fun selectSlide(index: Int) {
        _uiState.update { it.copy(selectedSlideIndex = index.coerceIn(0, SLIDE_COUNT - 1)) }
    }

    fun setThemeSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(showThemeSheet = visible) }
    }

    fun setMobileTab(tab: MobileStudioTab) {
        _uiState.update { it.copy(mobileTab = tab) }
    }

    fun setInspectorTab(tab: InspectorTab) {
        _uiState.update { it.copy(inspectorTab = tab) }
    }

    fun setTheme(theme: CarouselTheme) {
        repository.setSelectedTheme(theme)
        _uiState.update { it.copy(theme = theme, renderRevision = it.renderRevision + 1) }
    }

    fun toggleAspectRatio() {
        val next = if (_uiState.value.aspectRatio == AspectRatioMode.PORTRAIT_4_5) {
            AspectRatioMode.STORY_9_16
        } else AspectRatioMode.PORTRAIT_4_5
        repository.setAspectRatio(next)
        _uiState.update { it.copy(aspectRatio = next, renderRevision = it.renderRevision + 1) }
    }

    fun setAspectRatio(ratio: AspectRatioMode) {
        repository.setAspectRatio(ratio)
        _uiState.update { it.copy(aspectRatio = ratio, renderRevision = it.renderRevision + 1) }
    }

    fun setDefaultTone(tone: CopyTone) {
        repository.setDefaultTone(tone)
        _uiState.update { it.copy(defaultTone = tone) }
        val selId = _uiState.value.selectedProductId ?: return
        viewModelScope.launch {
            val item = repository.getProduct(selId) ?: return@launch
            repository.saveProduct(item.copy(tone = tone))
        }
    }

    fun setClearConfirmVisible(visible: Boolean) {
        _uiState.update { it.copy(showClearConfirmDialog = visible) }
    }

    fun setCropEditorVisible(visible: Boolean) {
        _uiState.update { it.copy(showCropEditor = visible) }
    }

    fun deleteProduct(product: ProductItem) {
        viewModelScope.launch {
            repository.deleteProduct(product)
            if (_uiState.value.selectedProductId == product.id) {
                val next = repository.getAllProducts().firstOrNull()
                _uiState.update { it.copy(selectedProductId = next?.id, selectedSlideIndex = 0) }
            }
            bumpRenderRevision()
        }
    }

    fun clearBatchConfirmed() {
        queueJob?.cancel()
        queueJob = null
        viewModelScope.launch {
            repository.clearAll()
            _uiState.update {
                it.copy(
                    selectedProductId = null,
                    selectedSlideIndex = 0,
                    isBatchRunning = false,
                    isBatchPaused = false,
                    activeProcessingId = null,
                    showClearConfirmDialog = false
                )
            }
            _toastEvents.tryEmit("Batch cleared.")
        }
    }

    // ---------- Manual Editing (User edits always win) ----------

    fun updateExtractedField(
        productId: String,
        fieldKey: String? = null,
        updater: (ExtractedProductData) -> ExtractedProductData
    ) {
        viewModelScope.launch {
            val item = repository.getProduct(productId) ?: return@launch
            val rawUpdated = updater(item.extracted)
            val updatedExtracted = if (fieldKey != null) {
                rawUpdated.copy(editedFields = rawUpdated.editedFields + fieldKey)
            } else rawUpdated
            val warnings = ComplianceGuard.scanProduct(
                updatedExtracted, item.slides, item.alternativeHooks, item.captionPack
            )
            repository.saveProduct(
                item.copy(
                    extracted = updatedExtracted,
                    complianceWarnings = warnings
                )
            )
            bumpRenderRevision()
        }
    }

    fun applyManualCrop(productId: String, region: CropRegion) {
        viewModelScope.launch {
            val item = repository.getProduct(productId) ?: return@launch
            val (newCropPath, usable) = imageStorage.cropProductRegion(
                item.screenshotPath, region, productId
            )
            if (item.cropPath != null && item.cropPath != newCropPath) {
                imageStorage.deleteFileQuietly(item.cropPath)
            }
            val updatedExtracted = item.extracted.copy(cropRegion = region.clamped())
            repository.saveProduct(
                item.copy(
                    extracted = updatedExtracted,
                    cropPath = newCropPath,
                    cropUsable = usable
                )
            )
            _uiState.update { it.copy(showCropEditor = false) }
            bumpRenderRevision()
            _toastEvents.tryEmit(if (usable) "Hero crop updated." else "Crop area looks blank — try another region or replace image.")
        }
    }

    fun updateSlide(productId: String, slideIndex: Int, updater: (CarouselSlide) -> CarouselSlide) {
        viewModelScope.launch {
            val item = repository.getProduct(productId) ?: return@launch
            val updatedSlides = item.slides.map { s ->
                if (s.index == slideIndex) updater(s) else s
            }
            val updatedCaption = if (updatedSlides.any { it.hasAiImagery }) {
                item.captionPack.copy(checklistAiLabel = item.captionPack.checklistAiLabel)
            } else item.captionPack
            val warnings = ComplianceGuard.scanProduct(
                item.extracted, updatedSlides, item.alternativeHooks, updatedCaption
            )
            repository.saveProduct(
                item.copy(
                    slides = updatedSlides,
                    captionPack = updatedCaption,
                    complianceWarnings = warnings
                )
            )
            bumpRenderRevision()
        }
    }

    fun swapHookToSlide1(productId: String, hookText: String) {
        updateSlide(productId, 0) { it.copy(headline = hookText) }
        _uiState.update { it.copy(selectedSlideIndex = 0) }
        _toastEvents.tryEmit("Slide 1 hook updated!")
    }

    fun updateCaptionPack(productId: String, updater: (CaptionPack) -> CaptionPack) {
        viewModelScope.launch {
            val item = repository.getProduct(productId) ?: return@launch
            val updatedCaption = updater(item.captionPack)
            val warnings = ComplianceGuard.scanProduct(
                item.extracted, item.slides, item.alternativeHooks, updatedCaption
            )
            repository.saveProduct(
                item.copy(captionPack = updatedCaption, complianceWarnings = warnings)
            )
        }
    }

    // ---------- AI Regeneration Actions ----------

    fun generateCarouselFromFields(productId: String, tone: CopyTone = _uiState.value.defaultTone) {
        viewModelScope.launch {
            val item = repository.getProduct(productId) ?: return@launch
            _uiState.update { it.copy(isRegeneratingCopy = true) }
            try {
                // Ensure crop exists if user built manually after an error
                val (cropPath, cropUsable) = if (item.cropPath.isNullOrBlank()) {
                    imageStorage.cropProductRegion(item.screenshotPath, item.extracted.cropRegion, item.id)
                } else {
                    item.cropPath to item.cropUsable
                }

                val result = aiService.generateCarouselAndCaption(item.extracted, tone)
                // Preserve user custom replacement images on slides
                val mergedSlides = result.slides.map { fresh ->
                    val existing = item.slides.getOrNull(fresh.index)
                    fresh.copy(
                        customImagePath = existing?.customImagePath,
                        useProductCrop = existing?.useProductCrop ?: true,
                        hasAiImagery = existing?.hasAiImagery ?: false
                    )
                }
                val warnings = ComplianceGuard.scanProduct(
                    item.extracted, mergedSlides, result.alternativeHooks, result.captionPack
                )
                repository.saveProduct(
                    item.copy(
                        status = ProcessingStatus.READY,
                        progress = 1f,
                        statusDetail = "Ready",
                        errorMessage = null,
                        cropPath = cropPath,
                        cropUsable = cropUsable,
                        slides = mergedSlides,
                        alternativeHooks = result.alternativeHooks,
                        captionPack = result.captionPack,
                        complianceWarnings = warnings,
                        tone = tone
                    )
                )
                bumpRenderRevision()
                val words = mergedSlides.sumOf { it.wordCount }
                val shortNote = if (result.autoShortened) " (auto-shortened)" else ""
                _toastEvents.tryEmit("8 slides ready • $words/$WORD_BUDGET_LIMIT words$shortNote")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Carousel generation failed", e)
                _toastEvents.tryEmit("Generation failed: ${e.localizedMessage ?: "Check connection."}")
            } finally {
                _uiState.update { it.copy(isRegeneratingCopy = false) }
            }
        }
    }

    fun regenerateSlide(productId: String, slideIndex: Int, tone: CopyTone = _uiState.value.defaultTone) {
        viewModelScope.launch {
            val item = repository.getProduct(productId) ?: return@launch
            _uiState.update { it.copy(isRegeneratingSlide = true) }
            try {
                val slideType = SlideType.fromIndex(slideIndex)
                val regen = aiService.regenerateSingleSlide(item.extracted, slideType, tone)
                val updatedSlides = item.slides.map { s ->
                    if (s.index == slideIndex) {
                        s.copy(
                            kicker = regen.kicker,
                            headline = regen.headline,
                            body = regen.body,
                            bullets = regen.bullets
                        )
                    } else s
                }
                val warnings = ComplianceGuard.scanProduct(
                    item.extracted, updatedSlides, item.alternativeHooks, item.captionPack
                )
                repository.saveProduct(
                    item.copy(
                        slides = updatedSlides,
                        complianceWarnings = warnings,
                        tone = tone
                    )
                )
                bumpRenderRevision()
                _toastEvents.tryEmit("Slide ${slideIndex + 1} regenerated.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Single slide regen failed", e)
                _toastEvents.tryEmit("Slide regen failed: ${e.localizedMessage ?: "Try again."}")
            } finally {
                _uiState.update { it.copy(isRegeneratingSlide = false) }
            }
        }
    }

    fun regenerateHooks(productId: String, tone: CopyTone = _uiState.value.defaultTone) {
        viewModelScope.launch {
            val item = repository.getProduct(productId) ?: return@launch
            _uiState.update { it.copy(isRegeneratingHooks = true) }
            try {
                val hooks = aiService.regenerateAlternativeHooks(item.extracted, tone)
                val warnings = ComplianceGuard.scanProduct(
                    item.extracted, item.slides, hooks, item.captionPack
                )
                repository.saveProduct(
                    item.copy(alternativeHooks = hooks, complianceWarnings = warnings)
                )
                _toastEvents.tryEmit("5 fresh hooks ready!")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Hook regen failed", e)
                _toastEvents.tryEmit("Hook generator failed: ${e.localizedMessage ?: "Try again."}")
            } finally {
                _uiState.update { it.copy(isRegeneratingHooks = false) }
            }
        }
    }

    // ---------- Export Actions ----------

    fun exportSingleSlide(product: ProductItem, slideIndex: Int) {
        if (_uiState.value.exportState is ExportUiState.Running) return
        exportJob = viewModelScope.launch {
            _uiState.update {
                it.copy(exportState = ExportUiState.Running("Rendering 1080px PNG…", 0, 1))
            }
            try {
                val result = ExportManager.exportSingleSlidePng(
                    context = getApplication(),
                    imageStorage = imageStorage,
                    product = product,
                    slideIndex = slideIndex,
                    theme = _uiState.value.theme,
                    ratio = _uiState.value.aspectRatio
                )
                _uiState.update { it.copy(exportState = ExportUiState.Completed(result)) }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(exportState = ExportUiState.Idle) }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Single slide export failed", e)
                _uiState.update {
                    it.copy(exportState = ExportUiState.Error(e.localizedMessage ?: "Export failed."))
                }
            }
        }
    }

    fun exportProductZip(product: ProductItem) {
        if (_uiState.value.exportState is ExportUiState.Running) return
        exportJob = viewModelScope.launch {
            _uiState.update {
                it.copy(exportState = ExportUiState.Running("Preparing ZIP…", 0, SLIDE_COUNT))
            }
            try {
                val result = ExportManager.exportProductZip(
                    context = getApplication(),
                    imageStorage = imageStorage,
                    product = product,
                    theme = _uiState.value.theme,
                    ratio = _uiState.value.aspectRatio
                ) { done, total, label ->
                    _uiState.update { it.copy(exportState = ExportUiState.Running(label, done, total)) }
                }
                _uiState.update { it.copy(exportState = ExportUiState.Completed(result)) }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(exportState = ExportUiState.Idle) }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Product ZIP export failed", e)
                _uiState.update {
                    it.copy(exportState = ExportUiState.Error(e.localizedMessage ?: "ZIP export failed."))
                }
            }
        }
    }

    fun exportBatchZip() {
        if (_uiState.value.exportState is ExportUiState.Running) return
        exportJob = viewModelScope.launch {
            val exportable = repository.getAllProducts().filter {
                it.status == ProcessingStatus.READY || it.extracted.productName.isNotBlank()
            }
            if (exportable.isEmpty()) {
                _toastEvents.tryEmit("No ready products to export yet.")
                return@launch
            }
            _uiState.update {
                it.copy(exportState = ExportUiState.Running("Starting batch ZIP…", 0, exportable.size * SLIDE_COUNT))
            }
            try {
                val result = ExportManager.exportBatchZip(
                    context = getApplication(),
                    imageStorage = imageStorage,
                    products = exportable,
                    theme = _uiState.value.theme,
                    ratio = _uiState.value.aspectRatio
                ) { done, total, label ->
                    _uiState.update { it.copy(exportState = ExportUiState.Running(label, done, total)) }
                }
                _uiState.update { it.copy(exportState = ExportUiState.Completed(result)) }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(exportState = ExportUiState.Idle) }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Batch ZIP export failed", e)
                _uiState.update {
                    it.copy(exportState = ExportUiState.Error(e.localizedMessage ?: "Batch ZIP failed."))
                }
            }
        }
    }

    fun cancelExport() {
        exportJob?.cancel()
        exportJob = null
        _uiState.update { it.copy(exportState = ExportUiState.Idle) }
    }

    fun dismissExportDialog() {
        _uiState.update { it.copy(exportState = ExportUiState.Idle) }
    }

    fun copyCaptionToClipboard(context: Context, product: ProductItem) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText("TikTok Caption", product.captionPack.fullCaptionText()))
        _toastEvents.tryEmit("Caption & hashtags copied!")
    }

    fun copyTextToClipboard(context: Context, label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        _toastEvents.tryEmit("$label copied!")
    }

    private fun bumpRenderRevision() {
        _uiState.update { it.copy(renderRevision = it.renderRevision + 1) }
    }

    // ---------- Official TikTok Posting Integration ----------

    fun setWidePostingView(visible: Boolean) {
        _uiState.update { it.copy(showWidePostingView = visible) }
    }

    fun setTikTokSetupDialogVisible(visible: Boolean) {
        _uiState.update { it.copy(showTikTokSetupDialog = visible) }
    }

    fun saveTikTokSetup(
        clientKey: String?,
        clientSecret: String?,
        mediaBaseUrl: String?,
        auditStatus: TikTokAuditStatus
    ) {
        tikTokStore.saveCredentials(clientKey, clientSecret, mediaBaseUrl, auditStatus)
        if (!auditStatus.allowsPublicDirectPost && _tikTokMode.value == TikTokPostingMode.DIRECT) {
            tikTokStore.setPreferredMode(TikTokPostingMode.DRAFT)
            _tikTokMode.value = TikTokPostingMode.DRAFT
        }
        _tikTokAccount.value = tikTokStore.readAccountState()
        _uiState.update { it.copy(showTikTokSetupDialog = false) }
        _toastEvents.tryEmit("TikTok setup saved securely.")
    }

    fun clearTikTokCredentials() {
        tikTokStore.clearCredentials()
        tikTokStore.clearTokensAndProfile()
        _tikTokAccount.value = tikTokStore.readAccountState()
        _toastEvents.tryEmit("Saved TikTok credentials removed. Queue kept intact.")
    }

    fun setTikTokPostingMode(mode: TikTokPostingMode) {
        val audit = tikTokStore.getAuditStatus()
        if (mode == TikTokPostingMode.DIRECT && !audit.allowsPublicDirectPost) {
            _toastEvents.tryEmit("Direct Post requires TikTok app audit approval (${audit.label}). Keeping Draft Mode.")
            tikTokStore.setPreferredMode(TikTokPostingMode.DRAFT)
            _tikTokMode.value = TikTokPostingMode.DRAFT
            return
        }
        tikTokStore.setPreferredMode(mode)
        _tikTokMode.value = mode
        viewModelScope.launch {
            tikTokQueueDao.getAll()
                .filter { it.status == TikTokPostStatus.QUEUED.name || it.status == TikTokPostStatus.FAILED.name }
                .forEach { entity ->
                    tikTokQueueDao.upsert(entity.copy(mode = mode.name, updatedAt = System.currentTimeMillis()))
                }
        }
    }

    fun buildTikTokOAuthLaunchUri(): Uri? {
        val clientKey = tikTokStore.getClientKey()
        if (clientKey.isNullOrBlank() || tikTokStore.getClientSecret().isNullOrBlank()) {
            _uiState.update { it.copy(showTikTokSetupDialog = true) }
            _toastEvents.tryEmit("Enter your TikTok Client Key and Secret in Setup first.")
            return null
        }
        val state = TikTokApiClient.generateCsrfState()
        val verifier = TikTokApiClient.generatePkceVerifier()
        tikTokStore.savePendingOAuth(state, verifier)
        return TikTokApiClient.buildAuthorizeUri(
            clientKey = clientKey,
            state = state,
            codeVerifier = verifier
        )
    }

    fun handleTikTokOAuthCallback(uri: Uri) {
        if (uri.scheme != "carouselforge" || uri.host != "tiktok") return
        val error = uri.getQueryParameter("error")
        if (!error.isNullOrBlank()) {
            val desc = uri.getQueryParameter("error_description") ?: error
            tikTokStore.clearPendingOAuth()
            _toastEvents.tryEmit("TikTok sign-in cancelled: $desc")
            return
        }
        val returnedState = uri.getQueryParameter("state").orEmpty()
        val code = uri.getQueryParameter("code").orEmpty()
        val expectedState = tikTokStore.getPendingOAuthState().orEmpty()
        val verifier = tikTokStore.getPendingCodeVerifier().orEmpty()
        tikTokStore.clearPendingOAuth()

        if (expectedState.isBlank() || returnedState != expectedState) {
            _toastEvents.tryEmit("TikTok OAuth state mismatch — please try Connect again.")
            return
        }
        if (code.isBlank() || verifier.isBlank()) {
            _toastEvents.tryEmit("TikTok did not return an authorization code.")
            return
        }
        val clientKey = tikTokStore.getClientKey().orEmpty()
        val clientSecret = tikTokStore.getClientSecret().orEmpty()
        if (clientKey.isBlank() || clientSecret.isBlank()) {
            _toastEvents.tryEmit("Missing saved TikTok Client Key/Secret. Open Setup.")
            return
        }

        viewModelScope.launch {
            try {
                val tokenResp = TikTokApiClient.exchangeCodeForToken(
                    clientKey = clientKey,
                    clientSecret = clientSecret,
                    code = code,
                    codeVerifier = verifier
                )
                tikTokStore.saveTokens(
                    accessToken = tokenResp.accessToken,
                    refreshToken = tokenResp.refreshToken,
                    expiresInSeconds = tokenResp.expiresInSeconds,
                    openId = tokenResp.openId,
                    scope = tokenResp.scope
                )
                val profile = runCatching {
                    TikTokApiClient.fetchUserInfo(tokenResp.accessToken)
                }.getOrNull()
                if (profile != null) {
                    tikTokStore.saveAccountProfile(
                        displayName = profile.displayName,
                        username = profile.username,
                        avatarUrl = profile.avatarUrl
                    )
                }
                _tikTokAccount.value = tikTokStore.readAccountState()
                _uiState.update { it.copy(mobileTab = MobileStudioTab.POSTING) }
                _toastEvents.tryEmit("Connected to TikTok${profile?.let { " as ${it.displayName}" } ?: ""}!")
            } catch (e: Exception) {
                Log.e(TAG, "TikTok OAuth exchange failed", e)
                _toastEvents.tryEmit("TikTok connect failed: ${e.localizedMessage ?: "Unknown error"}")
            }
        }
    }

    fun disconnectTikTok() {
        viewModelScope.launch {
            val key = tikTokStore.getClientKey().orEmpty()
            val secret = tikTokStore.getClientSecret().orEmpty()
            val access = tikTokStore.getAccessToken().orEmpty()
            if (key.isNotBlank() && secret.isNotBlank() && access.isNotBlank()) {
                TikTokApiClient.revokeToken(key, secret, access)
            }
            tikTokStore.clearTokensAndProfile()
            _tikTokAccount.value = tikTokStore.readAccountState()
            _toastEvents.tryEmit("Disconnected from TikTok. Posting queue preserved.")
        }
    }

    private suspend fun ensureValidAccessToken(): String {
        val current = tikTokStore.getAccessToken()
        if (!current.isNullOrBlank() && !tikTokStore.isTokenExpired()) {
            return current
        }
        val refresh = tikTokStore.getRefreshToken()
        val key = tikTokStore.getClientKey()
        val secret = tikTokStore.getClientSecret()
        if (refresh.isNullOrBlank() || key.isNullOrBlank() || secret.isNullOrBlank()) {
            _tikTokAccount.value = tikTokStore.readAccountState().copy(isTokenExpired = true)
            throw TikTokApiException(
                "TikTok session expired. Reconnect your account — your queue is preserved.",
                isTokenExpired = true
            )
        }
        return try {
            val refreshed = TikTokApiClient.refreshAccessToken(key, secret, refresh)
            tikTokStore.saveTokens(
                accessToken = refreshed.accessToken,
                refreshToken = refreshed.refreshToken.ifBlank { refresh },
                expiresInSeconds = refreshed.expiresInSeconds,
                openId = refreshed.openId,
                scope = refreshed.scope
            )
            _tikTokAccount.value = tikTokStore.readAccountState()
            refreshed.accessToken
        } catch (e: Exception) {
            tikTokStore.saveTokens(current.orEmpty(), "", 0L, "", "")
            _tikTokAccount.value = tikTokStore.readAccountState().copy(isTokenExpired = true)
            throw TikTokApiException(
                "Could not refresh TikTok token. Please reconnect — queue is intact.",
                isTokenExpired = true
            )
        }
    }

    fun generateTikTokSchedule() {
        viewModelScope.launch {
            val readyProducts = repository.getAllProducts().filter {
                it.status == ProcessingStatus.READY && it.slides.size == SLIDE_COUNT
            }
            if (readyProducts.isEmpty()) {
                _toastEvents.tryEmit("No ready 8-slide carousels to schedule yet.")
                return@launch
            }
            val effectiveMode = if (_tikTokMode.value == TikTokPostingMode.DIRECT &&
                tikTokStore.getAuditStatus().allowsPublicDirectPost
            ) TikTokPostingMode.DIRECT else TikTokPostingMode.DRAFT

            val items = TikTokScheduleHelper.buildQueueItemsFromProducts(
                products = readyProducts,
                mode = effectiveMode,
                idFactory = { UUID.randomUUID().toString() }
            )
            tikTokQueueDao.upsertAll(items.map { TikTokQueueEntity.fromDomain(it) })
            _toastEvents.tryEmit("Scheduled ${items.size} carousel(s) across 7 days (America/Chicago).")
        }
    }

    fun pauseTikTokQueue() {
        _uiState.update { it.copy(isTikTokQueuePaused = true) }
        _toastEvents.tryEmit("Posting queue paused.")
    }

    fun resumeTikTokQueue() {
        _uiState.update { it.copy(isTikTokQueuePaused = false) }
        _toastEvents.tryEmit("Posting queue resumed. Tap Post Now on an item to preview & upload.")
    }

    fun cancelPendingTikTokQueue() {
        viewModelScope.launch {
            tikTokQueueDao.clearPending()
            _toastEvents.tryEmit("Pending scheduled items cancelled. Carousels & logs kept safe.")
        }
    }

    fun retryAllFailedTikTokItems() {
        viewModelScope.launch {
            tikTokQueueDao.getAll()
                .filter { it.status == TikTokPostStatus.FAILED.name }
                .forEach { entity ->
                    tikTokQueueDao.upsert(
                        entity.copy(
                            status = TikTokPostStatus.QUEUED.name,
                            errorReason = null,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
            _toastEvents.tryEmit("Failed items moved back to Queued.")
        }
    }

    fun retrySingleTikTokItem(item: TikTokQueueItem) {
        viewModelScope.launch {
            tikTokQueueDao.upsert(
                TikTokQueueEntity.fromDomain(
                    item.copy(status = TikTokPostStatus.QUEUED, errorReason = null)
                )
            )
            requestPostNowConfirmation(item.copy(status = TikTokPostStatus.QUEUED, errorReason = null))
        }
    }

    fun deleteTikTokQueueItem(item: TikTokQueueItem) {
        viewModelScope.launch {
            tikTokQueueDao.deleteById(item.id)
        }
    }

    fun openEditScheduleDialog(item: TikTokQueueItem?) {
        _uiState.update { it.copy(editingScheduleItem = item) }
    }

    fun updateTikTokScheduleTime(item: TikTokQueueItem, newTimestampMs: Long) {
        viewModelScope.launch {
            tikTokQueueDao.upsert(
                TikTokQueueEntity.fromDomain(item.copy(scheduledAtMs = newTimestampMs))
            )
            _uiState.update { it.copy(editingScheduleItem = null) }
            _toastEvents.tryEmit("Updated time to ${TikTokScheduleHelper.formatChicagoDateTime(newTimestampMs)}")
        }
    }

    fun requestPostNowConfirmation(item: TikTokQueueItem) {
        viewModelScope.launch {
            val existingLogs = tikTokLogDao.getAll()
            val alreadySent = item.status == TikTokPostStatus.IN_DRAFTS ||
                item.status == TikTokPostStatus.POSTED ||
                existingLogs.any {
                    it.productId == item.productId &&
                        (it.outcomeStatus == TikTokPostStatus.IN_DRAFTS.name ||
                            it.outcomeStatus == TikTokPostStatus.POSTED.name)
                }
            _uiState.update {
                it.copy(
                    pendingConfirmQueueItem = item,
                    duplicateWarningForConfirm = alreadySent
                )
            }
        }
    }

    fun dismissConfirmPostDialog() {
        if (_uiState.value.isTikTokUploading) return
        _uiState.update { it.copy(pendingConfirmQueueItem = null, duplicateWarningForConfirm = false) }
    }

    fun confirmAndUploadTikTokItem(
        item: TikTokQueueItem,
        aiLabelEnabled: Boolean,
        productLinkChecked: Boolean,
        duplicateConfirmed: Boolean
    ) {
        if (_uiState.value.isTikTokUploading) return
        viewModelScope.launch {
            _uiState.update { it.copy(isTikTokUploading = true) }
            val auditStatus = tikTokStore.getAuditStatus()
            val effectiveMode = if (item.mode == TikTokPostingMode.DIRECT && auditStatus.allowsPublicDirectPost) {
                TikTokPostingMode.DIRECT
            } else {
                TikTokPostingMode.DRAFT
            }

            // Lock item as UPLOADING without changing approved caption
            val uploadingItem = item.copy(
                status = TikTokPostStatus.UPLOADING,
                aiContentLabel = aiLabelEnabled,
                productLinkChecked = productLinkChecked,
                duplicateConfirmed = duplicateConfirmed,
                errorReason = null,
                attempts = item.attempts + 1
            )
            tikTokQueueDao.upsert(TikTokQueueEntity.fromDomain(uploadingItem))

            try {
                // Daily posting limit check (America/Chicago)
                val todayCount = countPostsTodayChicago()
                if (todayCount >= TikTokLimits.DEFAULT_DAILY_POST_LIMIT) {
                    val nextWindow = TikTokScheduleHelper.nextDayWindowMs(System.currentTimeMillis())
                    val rescheduled = uploadingItem.copy(
                        status = TikTokPostStatus.QUEUED,
                        scheduledAtMs = nextWindow,
                        errorReason = "Daily limit (${TikTokLimits.DEFAULT_DAILY_POST_LIMIT}) reached — rescheduled for ${TikTokScheduleHelper.formatChicagoDateTime(nextWindow)}"
                    )
                    tikTokQueueDao.upsert(TikTokQueueEntity.fromDomain(rescheduled))
                    logTikTokEvent(rescheduled, effectiveMode, TikTokPostStatus.FAILED, "", rescheduled.errorReason.orEmpty())
                    _toastEvents.tryEmit(rescheduled.errorReason.orEmpty())
                    return@launch
                }

                val product = repository.getProduct(item.productId)
                    ?: throw TikTokApiException("Source product not found in batch.")

                // Ensure valid token (auto-refresh if needed)
                val accessToken = ensureValidAccessToken()

                // Validate verified HTTPS photo URLs honestly (TikTok Photo API v2 requires PULL_FROM_URL)
                val mediaBaseUrl = tikTokStore.getVerifiedMediaBaseUrl()
                if (!mediaBaseUrl.startsWith("https://")) {
                    throw TikTokApiException(
                        "Verified HTTPS Media Base URL is not set. Open TikTok Setup and add the verified HTTPS URL hosting your exported slide PNGs (TikTok Photo API v2 requires PULL_FROM_URL)."
                    )
                }

                val folderSlug = ExportManager.slugify(product.displayTitle, "product-${product.orderIndex + 1}")
                val photoUrls = (0 until SLIDE_COUNT).map { idx ->
                    val num = String.format(java.util.Locale.US, "%02d", idx + 1)
                    "$mediaBaseUrl/$folderSlug/$folderSlug-$num.png"
                }

                val publishResult = TikTokApiClient.initPhotoPost(
                    accessToken = accessToken,
                    photoUrls = photoUrls,
                    title = product.displayTitle,
                    description = item.fullApprovedCaption(),
                    mode = effectiveMode,
                    auditApproved = auditStatus.allowsPublicDirectPost,
                    aiGeneratedLabel = aiLabelEnabled
                )

                val finalStatus = if (publishResult.modeUsed == TikTokPostingMode.DIRECT) {
                    TikTokPostStatus.POSTED
                } else {
                    TikTokPostStatus.IN_DRAFTS
                }
                val doneItem = uploadingItem.copy(
                    mode = publishResult.modeUsed,
                    status = finalStatus,
                    publishId = publishResult.publishId,
                    errorReason = null
                )
                tikTokQueueDao.upsert(TikTokQueueEntity.fromDomain(doneItem))
                logTikTokEvent(doneItem, publishResult.modeUsed, finalStatus, publishResult.publishId, "")
                _toastEvents.tryEmit(publishResult.statusNote)
            } catch (e: CancellationException) {
                throw e
            } catch (e: TikTokApiException) {
                if (e.isRateLimited) {
                    val nextWindow = TikTokScheduleHelper.nextDayWindowMs(System.currentTimeMillis())
                    val msg = "${e.message} Rescheduled for ${TikTokScheduleHelper.formatChicagoDateTime(nextWindow)}."
                    val rescheduled = uploadingItem.copy(
                        status = TikTokPostStatus.QUEUED,
                        scheduledAtMs = nextWindow,
                        errorReason = msg
                    )
                    tikTokQueueDao.upsert(TikTokQueueEntity.fromDomain(rescheduled))
                    logTikTokEvent(rescheduled, effectiveMode, TikTokPostStatus.FAILED, "", msg)
                    _toastEvents.tryEmit(msg)
                } else {
                    val failed = uploadingItem.copy(
                        status = TikTokPostStatus.FAILED,
                        errorReason = e.message
                    )
                    tikTokQueueDao.upsert(TikTokQueueEntity.fromDomain(failed))
                    logTikTokEvent(failed, effectiveMode, TikTokPostStatus.FAILED, "", e.message)
                    _toastEvents.tryEmit(e.message)
                }
            } catch (e: Exception) {
                Log.e(TAG, "TikTok upload failed", e)
                val msg = e.localizedMessage ?: "Upload failed. Carousel and caption are preserved."
                val failed = uploadingItem.copy(status = TikTokPostStatus.FAILED, errorReason = msg)
                tikTokQueueDao.upsert(TikTokQueueEntity.fromDomain(failed))
                logTikTokEvent(failed, effectiveMode, TikTokPostStatus.FAILED, "", msg)
                _toastEvents.tryEmit(msg)
            } finally {
                _uiState.update {
                    it.copy(
                        isTikTokUploading = false,
                        pendingConfirmQueueItem = null,
                        duplicateWarningForConfirm = false
                    )
                }
            }
        }
    }

    private suspend fun countPostsTodayChicago(): Int {
        val tz = TimeZone.getTimeZone(TikTokLimits.SCHEDULE_TIMEZONE_ID)
        val cal = Calendar.getInstance(tz).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startOfDayMs = cal.timeInMillis
        return tikTokLogDao.getAll().count {
            it.timestampMs >= startOfDayMs &&
                (it.outcomeStatus == TikTokPostStatus.IN_DRAFTS.name ||
                    it.outcomeStatus == TikTokPostStatus.POSTED.name)
        }
    }

    private suspend fun logTikTokEvent(
        item: TikTokQueueItem,
        mode: TikTokPostingMode,
        status: TikTokPostStatus,
        postId: String,
        errorReason: String
    ) {
        tikTokLogDao.insert(
            TikTokLogEntity.fromDomain(
                TikTokLogEntry(
                    id = UUID.randomUUID().toString(),
                    timestampMs = System.currentTimeMillis(),
                    productId = item.productId,
                    productTitle = item.productTitle,
                    mode = mode,
                    outcomeStatus = status,
                    tiktokPostId = postId,
                    errorReason = errorReason
                )
            )
        )
    }

    fun exportPostingLogCsv() {
        viewModelScope.launch {
            val logs = tikTokLogDao.getAll().map { it.toDomain() }
            if (logs.isEmpty()) {
                _toastEvents.tryEmit("No posting log entries to export yet.")
                return@launch
            }
            try {
                val csv = TikTokScheduleHelper.exportLogsToCsv(logs)
                val result = ExportManager.exportPostingLogCsv(getApplication(), csv)
                _uiState.update { it.copy(exportState = ExportUiState.Completed(result)) }
            } catch (e: Exception) {
                Log.e(TAG, "CSV export failed", e)
                _toastEvents.tryEmit("Could not export CSV log: ${e.localizedMessage}")
            }
        }
    }
}
