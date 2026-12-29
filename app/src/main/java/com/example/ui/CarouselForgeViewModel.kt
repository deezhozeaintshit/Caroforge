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
import com.example.data.model.SlideType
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
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

private const val TAG = "CarouselForgeVM"
const val MAX_BATCH_SIZE = 60

enum class MobileStudioTab { QUEUE, PREVIEW, INSPECT }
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
    val isBatchRunning: Boolean = false,
    val isBatchPaused: Boolean = false,
    val activeProcessingId: String? = null,
    val isRegeneratingCopy: Boolean = false,
    val isRegeneratingSlide: Boolean = false,
    val isRegeneratingHooks: Boolean = false,
    val renderRevision: Int = 0,
    val exportState: ExportUiState = ExportUiState.Idle,
    val showClearConfirmDialog: Boolean = false,
    val showCropEditor: Boolean = false
)

class CarouselForgeViewModel(application: Application) : AndroidViewModel(application) {

    private val database = AppDatabase.getInstance(application)
    val imageStorage = ImageStorageManager(application)
    private val repository = BatchRepository(application, database.productDao(), imageStorage)
    private val aiService = CarouselAiService()

    val products: StateFlow<List<ProductItem>> = repository.productsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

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
                        statusDetail = "Writing 6 slides & caption…",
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
        _uiState.update { it.copy(selectedSlideIndex = index.coerceIn(0, 5)) }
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

    fun updateExtractedField(productId: String, updater: (ExtractedProductData) -> ExtractedProductData) {
        viewModelScope.launch {
            val item = repository.getProduct(productId) ?: return@launch
            val updatedExtracted = updater(item.extracted)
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
                _toastEvents.tryEmit("Generated 6 slides & caption (${tone.displayName}).")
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
                it.copy(exportState = ExportUiState.Running("Preparing ZIP…", 0, 6))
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
                it.copy(exportState = ExportUiState.Running("Starting batch ZIP…", 0, exportable.size * 6))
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
}
