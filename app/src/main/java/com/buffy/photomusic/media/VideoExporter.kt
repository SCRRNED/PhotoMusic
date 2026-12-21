package com.buffy.photomusic.media

import android.content.Context
import android.media.MediaCodecInfo
import android.net.Uri
import android.util.Log
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.effect.Crop
import androidx.media3.effect.Presentation
import androidx.media3.transformer.AudioEncoderSettings
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.TransformationRequest
import androidx.media3.transformer.VideoEncoderSettings
import com.buffy.photomusic.model.AudioMode
import com.buffy.photomusic.model.EditorState
import com.buffy.photomusic.model.ExportPlan
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

class ExportFailedException(message: String, cause: Throwable? = null) : Exception(message, cause)

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class VideoExporter(private val context: Context) {

    data class Outcome(
        val width: Int,
        val height: Int,
        val durationMs: Long,
        val fileSizeBytes: Long,
        val usedStreamCopy: Boolean,
        val trimOptimized: Boolean,
    )

    private val trimmer = StreamCopyTrimmer(context)

    /**
     * Exports [state] into [output]. Must be called on the main thread because Media3
     * Transformer is thread-confined. Blocking stream copy runs on Dispatchers.IO.
     *
     * @param onProgress 0..1
     * @param registerTransformer lets the caller cancel the active Transformer.
     */
    suspend fun export(
        state: EditorState,
        plan: ExportPlan,
        output: File,
        onProgress: (Float) -> Unit,
        registerTransformer: (Transformer?) -> Unit,
        isCancelled: () -> Boolean,
    ): Outcome {
        val info = state.info
        val uri = info.uri

        // 1) Smart path: trim only, no filters, cut starts on a key frame -> stream copy.
        if (plan.streamCopyCandidate) {
            val copy = withContext(Dispatchers.IO) {
                trimmer.tryCopy(
                    uri = uri,
                    startMs = state.startMs,
                    endMs = state.endMs,
                    displayWidth = info.width,
                    displayHeight = info.height,
                    output = output,
                    onProgress = { progress -> onProgress(progress.coerceIn(0f, 1f)) },
                    isCancelled = isCancelled,
                )
            }
            when (copy) {
                is StreamCopyTrimmer.Result.Success -> {
                    onProgress(1f)
                    return Outcome(
                        width = copy.width,
                        height = copy.height,
                        durationMs = copy.durationMs,
                        fileSizeBytes = output.length(),
                        usedStreamCopy = true,
                        trimOptimized = false,
                    )
                }
                StreamCopyTrimmer.Result.Cancelled -> throw CancellationException("Export cancelled")
                is StreamCopyTrimmer.Result.Failed -> {
                    Log.w(TAG, "Stream copy failed, falling back to Media3", copy.cause)
                    runCatching { output.delete() }
                }
                StreamCopyTrimmer.Result.NotAligned -> {
                    // Precise cut is not on a key frame: let Media3 trim and re-encode.
                    runCatching { output.delete() }
                }
            }
        }
        if (isCancelled()) throw CancellationException("Export cancelled")
        onProgress(0f)
        runCatching { output.delete() }

        // 2) Media3 Transformer path.
        var attemptedTrimOptimization = plan.trimOptimization
        try {
            return exportWithTransformer(
                state, plan, uri, output, onProgress, registerTransformer,
                trimOptimization = attemptedTrimOptimization,
            )
        } catch (e: ExportException) {
            if (attemptedTrimOptimization && isCancelled().not()) {
                // The experimental trim optimization can refuse an unusual container. Retry once
                // with a normal, fully precise export rather than failing the user's save.
                Log.w(TAG, "Trim optimization failed, retrying without it", e)
                runCatching { output.delete() }
                onProgress(0f)
                attemptedTrimOptimization = false
                return exportWithTransformer(
                    state, plan, uri, output, onProgress, registerTransformer,
                    trimOptimization = false,
                )
            }
            throw e
        }
    }

    private suspend fun exportWithTransformer(
        state: EditorState,
        plan: ExportPlan,
        uri: Uri,
        output: File,
        onProgress: (Float) -> Unit,
        registerTransformer: (Transformer?) -> Unit,
        trimOptimization: Boolean,
    ): Outcome = coroutineScope {
        val info = state.info
        val clip = MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(state.startMs.coerceAtLeast(0L))
            .setEndPositionMs(state.endMs.coerceAtMost(info.durationMs).coerceAtLeast(state.startMs + 1L))
            .build()
        val mediaItem = MediaItem.Builder()
            .setUri(uri)
            .setClippingConfiguration(clip)
            .build()

        // ---- Video effects: crop first, then exact output size ------------------------------
        val videoEffects = mutableListOf<Effect>()
        if (plan.cropChanged) {
            val ndc = ExportPlanner.toNdc(plan.cropRect)
            videoEffects += Crop(ndc[0], ndc[1], ndc[2], ndc[3])
        }
        if (plan.cropChanged || plan.sizeChanged) {
            val layout = if (plan.cropChanged) {
                Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP
            } else {
                Presentation.LAYOUT_SCALE_TO_FIT
            }
            videoEffects += Presentation.createForWidthAndHeight(
                plan.targetWidth,
                plan.targetHeight,
                layout,
            )
        }

        // ---- Audio --------------------------------------------------------------------------
        val removeAudio = !plan.includeAudio
        val audioProcessors = mutableListOf<AudioProcessor>()
        if (plan.includeAudio && state.audioMode == AudioMode.CUSTOM &&
            abs(plan.audioVolume - 1f) > 0.001f
        ) {
            audioProcessors += GainAudioProcessor(plan.audioVolume)
        }

        val editedBuilder = EditedMediaItem.Builder(mediaItem)
            .setRemoveAudio(removeAudio)
            .setRemoveVideo(false)
        if (audioProcessors.isNotEmpty() || videoEffects.isNotEmpty()) {
            editedBuilder.setEffects(Effects(audioProcessors, videoEffects))
        }
        val editedItem = editedBuilder.build()
        val composition = Composition.Builder(
            EditedMediaItemSequence.Builder(editedItem).build()
        ).build()

        // ---- Encoder settings decided by the planner ----------------------------------------
        val videoSettings = VideoEncoderSettings.Builder()
            .setBitrate(plan.videoBitrate)
            .setBitrateMode(MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR)
            .build()
        val encoderBuilder = DefaultEncoderFactory.Builder(context)
            .setRequestedVideoEncoderSettings(videoSettings)
            .setEnableFallback(true)
        if (plan.includeAudio && plan.audioBitrate > 0) {
            encoderBuilder.setRequestedAudioEncoderSettings(
                AudioEncoderSettings.Builder().setBitrate(plan.audioBitrate).build()
            )
        }
        val encoderFactory = encoderBuilder.build()

        val transformerBuilder = Transformer.Builder(context)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .setEncoderFactory(encoderFactory)
            .experimentalSetTrimOptimizationEnabled(trimOptimization)
        if (plan.includeAudio) transformerBuilder.setAudioMimeType(MimeTypes.AUDIO_AAC)

        val transformer = transformerBuilder.build()
        registerTransformer(transformer)

        val completion = CompletableDeferred<ExportResult>()
        val listener = object : Transformer.Listener {
            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                completion.complete(exportResult)
            }

            override fun onError(
                composition: Composition,
                exportResult: ExportResult,
                exportException: ExportException,
            ) {
                completion.completeExceptionally(exportException)
            }

            override fun onFallbackApplied(
                composition: Composition,
                originalTransformationRequest: TransformationRequest,
                fallbackTransformationRequest: TransformationRequest,
            ) {
                Log.w(TAG, "Transformer fallback applied: $originalTransformationRequest -> $fallbackTransformationRequest")
            }
        }
        transformer.addListener(listener)

        val progressJob = launch {
            val holder = ProgressHolder()
            try {
                while (isActive && !completion.isCompleted) {
                    val progressState = transformer.getProgress(holder)
                    if (progressState == Transformer.PROGRESS_STATE_AVAILABLE) {
                        onProgress((holder.progress / 100f).coerceIn(0f, 0.999f))
                    }
                    delay(PROGRESS_POLL_MS)
                }
            } catch (_: Throwable) {
                // The transformer may already be released when the export finishes.
            }
        }

        try {
            transformer.start(composition, output.absolutePath)
            val result = completion.await()
            if (!output.exists() || output.length() == 0L) {
                throw ExportFailedException("Dışa aktarma boş bir dosya üretti.")
            }
            onProgress(1f)
            val duration = if (result.durationMs > 0) result.durationMs else plan.durationMs
            // ExportResult can report encoded (rotated) dimensions. The planned display
            // dimensions are authoritative for gallery metadata.
            val trimOptimized = result.optimizationResult == ExportResult.OPTIMIZATION_SUCCEEDED
            return@coroutineScope Outcome(
                width = plan.targetWidth,
                height = plan.targetHeight,
                durationMs = duration,
                fileSizeBytes = output.length(),
                usedStreamCopy = false,
                trimOptimized = trimOptimized,
            )
        } finally {
            progressJob.cancel()
            transformer.removeListener(listener)
            if (!completion.isCompleted) runCatching { transformer.cancel() }
            registerTransformer(null)
        }
    }

    private companion object {
        const val TAG = "VideoExporter"
        const val PROGRESS_POLL_MS = 120L
    }
}
