package com.buffy.photomusic.viewmodel

import android.app.Application
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.Transformer
import com.buffy.photomusic.data.RecentStore
import com.buffy.photomusic.data.VideoInspectionException
import com.buffy.photomusic.data.VideoRepository
import com.buffy.photomusic.media.ExportFailedException
import com.buffy.photomusic.media.ExportPlanner
import com.buffy.photomusic.media.VideoExporter
import com.buffy.photomusic.model.AspectOption
import com.buffy.photomusic.model.AudioMode
import com.buffy.photomusic.model.CropState
import com.buffy.photomusic.model.EditorState
import com.buffy.photomusic.model.EditorTool
import com.buffy.photomusic.model.ExportPlan
import com.buffy.photomusic.model.ExportUiState
import com.buffy.photomusic.model.NormRect
import com.buffy.photomusic.model.RecentItem
import com.buffy.photomusic.model.SizeOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

class EditorViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = VideoRepository(application)
    private val recentStore = RecentStore(application)
    private val exporter = VideoExporter(application)

    private val _editor = MutableStateFlow<EditorState?>(null)
    val editor = _editor.asStateFlow()

    private val _recents = MutableStateFlow(recentStore.load())
    val recents = _recents.asStateFlow()

    private val _isInspecting = MutableStateFlow(false)
    val isInspecting = _isInspecting.asStateFlow()

    private val _export = MutableStateFlow<ExportUiState>(ExportUiState.Idle)
    val export = _export.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()

    private var exportJob: Job? = null
    private var activeTransformer: Transformer? = null
    private val cancelRequested = AtomicBoolean(false)
    private var exportStartedAt = 0L

    init {
        viewModelScope.launch(Dispatchers.IO) { repository.cleanTemp() }
    }

    // ---------------------------------------------------------------------------------------
    // Home -> editor
    // ---------------------------------------------------------------------------------------

    fun onVideoPicked(uri: Uri?) {
        if (uri == null || _isInspecting.value) return
        _isInspecting.value = true
        viewModelScope.launch {
            val result = runCatching { withContext(Dispatchers.IO) { repository.inspect(uri) } }
            result.onSuccess { info ->
                _editor.value = EditorState(info = info)
                _export.value = ExportUiState.Idle
            }.onFailure { error ->
                Log.w(TAG, "Video inspection failed", error)
                val message = (error as? VideoInspectionException)?.message
                    ?: "Bu video okunamadı. Lütfen başka bir video seçin."
                _messages.tryEmit(message)
            }
            _isInspecting.value = false
        }
    }

    fun closeEditor() {
        if (_export.value is ExportUiState.Running) return
        _editor.value = null
        _export.value = ExportUiState.Idle
    }

    // ---------------------------------------------------------------------------------------
    // Editor state changes
    // ---------------------------------------------------------------------------------------

    private inline fun mutate(block: (EditorState) -> EditorState) {
        _editor.update { current -> current?.let(block) }
    }

    fun selectTool(tool: EditorTool) = mutate { it.copy(tool = tool) }

    fun setFullscreen(fullscreen: Boolean) = mutate { it.copy(fullscreen = fullscreen) }

    fun togglePreviewMute() = mutate { it.copy(previewMuted = !it.previewMuted) }

    // ---- Trim -----------------------------------------------------------------------------

    fun setTrimStart(ms: Long) = mutate { s -> setTrimStartValue(s, ms) }

    fun setTrimEnd(ms: Long) = mutate { s -> setTrimEndValue(s, ms) }

    fun adjustStart(deltaMs: Long) = mutate { s -> setTrimStartValue(s, s.startMs + deltaMs) }

    fun adjustEnd(deltaMs: Long) = mutate { s -> setTrimEndValue(s, s.endMs + deltaMs) }

    private fun setTrimStartValue(state: EditorState, value: Long): EditorState {
        val minClip = ExportPlanner.minClipMs(state.info)
        val maxStart = (state.endMs - minClip).coerceAtLeast(0L)
        return state.copy(startMs = value.coerceIn(0L, maxStart))
    }

    private fun setTrimEndValue(state: EditorState, value: Long): EditorState {
        val minClip = ExportPlanner.minClipMs(state.info)
        val minEnd = (state.startMs + minClip).coerceAtMost(state.info.durationMs)
        return state.copy(endMs = value.coerceIn(minEnd, state.info.durationMs))
    }

    // ---- Crop / frame ---------------------------------------------------------------------

    fun selectAspect(option: AspectOption) = mutate { s ->
        val old = s.crop
        if (option == AspectOption.FREE) {
            val rect = ExportPlanner.normalizedCrop(s.info, old)
            s.copy(crop = old.copy(aspect = AspectOption.FREE, freeRect = rect, zoom = 1f, centerX = 0.5f, centerY = 0.5f))
        } else if (option == old.aspect) {
            s
        } else {
            s.copy(crop = old.copy(aspect = option, zoom = 1f, centerX = 0.5f, centerY = 0.5f))
        }
    }

    fun resetCrop() = mutate { s ->
        s.copy(crop = s.crop.copy(zoom = 1f, centerX = 0.5f, centerY = 0.5f, freeRect = NormRect()))
    }

    fun onCropGesture(panX: Float, panY: Float, zoomFactor: Float, frameWidth: Int, frameHeight: Int) {
        if (frameWidth <= 0 || frameHeight <= 0) return
        mutate { s ->
            val crop = s.crop
            if (crop.aspect == AspectOption.FREE) return@mutate s
            val info = s.info
            val currentRect = ExportPlanner.normalizedCrop(info, crop)
            val newZoom = (crop.zoom * zoomFactor).coerceIn(1f, MAX_ZOOM)
            val sourceAspect = info.width.toFloat() / info.height.toFloat()
            val targetAspect = ExportPlanner.aspectRatio(info, crop.aspect, crop.freeRect)
            val baseW = if (targetAspect >= sourceAspect) 1f else targetAspect / sourceAspect
            val baseH = if (targetAspect >= sourceAspect) sourceAspect / targetAspect else 1f
            val cropW = baseW / newZoom
            val cropH = baseH / newZoom
            // Moving a finger right moves the picture right, so the crop window moves left.
            val dx = -panX / frameWidth * currentRect.width
            val dy = -panY / frameHeight * currentRect.height
            val cx = (crop.centerX + dx).coerceIn(cropW / 2f, 1f - cropW / 2f)
            val cy = (crop.centerY + dy).coerceIn(cropH / 2f, 1f - cropH / 2f)
            s.copy(crop = crop.copy(zoom = newZoom, centerX = cx, centerY = cy))
        }
    }

    fun updateFreeRect(rect: NormRect) {
        val clean = rect.sanitized()
        if (clean.width < MIN_FREE_SIZE || clean.height < MIN_FREE_SIZE) return
        mutate { s -> s.copy(crop = s.crop.copy(freeRect = clean)) }
    }

    // ---- Resolution -----------------------------------------------------------------------

    fun selectSize(option: SizeOption) = mutate { it.copy(sizeOption = option) }

    // ---- Audio ----------------------------------------------------------------------------

    fun selectAudioMode(mode: AudioMode) = mutate { it.copy(audioMode = mode) }

    fun setCustomVolume(volume: Float) = mutate {
        it.copy(audioMode = AudioMode.CUSTOM, customVolume = volume.coerceIn(0f, 2f))
    }

    // ---------------------------------------------------------------------------------------
    // Export
    // ---------------------------------------------------------------------------------------

    fun save() {
        val snapshot = _editor.value ?: return
        if (_export.value is ExportUiState.Running) return
        val plan = ExportPlanner.plan(snapshot)
        val output = repository.newTempFile()
        cancelRequested.set(false)
        exportStartedAt = SystemClock.elapsedRealtime()
        _export.value = ExportUiState.Running(0f, null, "Dışa aktarılıyor…")

        exportJob = viewModelScope.launch {
            var finished = false
            try {
                val outcome = exporter.export(
                    state = snapshot,
                    plan = plan,
                    output = output,
                    onProgress = { progress -> publishProgress(progress * 0.96f) },
                    registerTransformer = { activeTransformer = it },
                    isCancelled = { cancelRequested.get() || !isActive },
                )
                if (!isActive || cancelRequested.get()) throw CancellationException("Export cancelled")

                publishProgress(0.97f, "Galeriye kaydediliyor…")
                val savedBase = withContext(Dispatchers.IO) {
                    repository.saveToGallery(
                        source = output,
                        durationMs = outcome.durationMs,
                        width = outcome.width,
                        height = outcome.height,
                    )
                }
                val saved = savedBase.copy(usedStreamCopy = outcome.usedStreamCopy)
                val recent = RecentItem(
                    uri = saved.uri.toString(),
                    displayName = saved.displayName,
                    savedAt = System.currentTimeMillis(),
                    durationMs = saved.durationMs,
                    width = saved.width,
                    height = saved.height,
                    sizeBytes = saved.sizeBytes,
                    streamCopy = saved.usedStreamCopy,
                )
                withContext(Dispatchers.IO) { recentStore.add(recent) }
                _recents.value = withContext(Dispatchers.IO) { recentStore.load() }
                _export.value = ExportUiState.Success(saved, plan)
                finished = true
            } catch (cancelled: CancellationException) {
                _export.value = ExportUiState.Idle
            } catch (error: Throwable) {
                if (cancelRequested.get()) {
                    // The user cancelled while the encoder was winding down.
                    _export.value = ExportUiState.Idle
                } else {
                    Log.e(TAG, "Export failed", error)
                    _export.value = ExportUiState.Failed(userMessage(error))
                }
            } finally {
                activeTransformer = null
                exportJob = null
                withContext(NonCancellable) { runCatching { output.delete() } }
                if (!finished && _export.value is ExportUiState.Running) {
                    _export.value = ExportUiState.Idle
                }
            }
        }
    }

    fun cancelExport() {
        if (_export.value !is ExportUiState.Running) return
        cancelRequested.set(true)
        val current = _export.value as ExportUiState.Running
        _export.value = current.copy(etaSeconds = null, message = "İptal ediliyor…")
        runCatching { activeTransformer?.cancel() }
        exportJob?.cancel()
    }

    fun dismissExportResult() {
        if (_export.value !is ExportUiState.Running) _export.value = ExportUiState.Idle
    }

    fun retrySave() {
        if (_export.value is ExportUiState.Failed) {
            _export.value = ExportUiState.Idle
            save()
        }
    }

    private fun publishProgress(progress: Float, message: String = "Dışa aktarılıyor…") {
        val p = progress.coerceIn(0f, 0.99f)
        val elapsedSeconds = (SystemClock.elapsedRealtime() - exportStartedAt) / 1000f
        val eta = if (p >= 0.04f) (elapsedSeconds / p * (1f - p)).toLong().coerceAtLeast(0L) else null
        _export.value = ExportUiState.Running(p, eta, message)
    }

    private fun userMessage(error: Throwable): String = when (error) {
        is ExportFailedException -> error.message ?: "Dışa aktarma tamamlanamadı."
        is ExportException -> when (error.errorCode) {
            ExportException.ERROR_CODE_DECODER_INIT_FAILED,
            ExportException.ERROR_CODE_DECODING_FAILED,
            ExportException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
            -> "Bu video cihazınızda çözülemedi. Farklı bir video deneyin."
            ExportException.ERROR_CODE_ENCODER_INIT_FAILED,
            ExportException.ERROR_CODE_ENCODING_FAILED,
            ExportException.ERROR_CODE_ENCODING_FORMAT_UNSUPPORTED,
            -> "Bu çözünürlük cihazınızda kodlanamadı. Daha düşük bir çözünürlük seçip tekrar deneyin."
            ExportException.ERROR_CODE_MUXING_FAILED,
            ExportException.ERROR_CODE_MUXING_TIMEOUT,
            ExportException.ERROR_CODE_MUXING_APPEND,
            -> "Video dosyası oluşturulamadı. Lütfen tekrar deneyin."
            else -> "Dışa aktarma tamamlanamadı. Lütfen tekrar deneyin."
        }
        else -> error.message?.takeIf { it.isNotBlank() && it.length < 140 }
            ?: "Dışa aktarma tamamlanamadı. Lütfen tekrar deneyin."
    }

    override fun onCleared() {
        cancelRequested.set(true)
        runCatching { activeTransformer?.cancel() }
        exportJob?.cancel()
        super.onCleared()
    }

    private companion object {
        const val TAG = "EditorViewModel"
        const val MAX_ZOOM = 8f
        const val MIN_FREE_SIZE = 0.06f
    }
}
