package com.buffy.photomusic.media

import com.buffy.photomusic.model.AspectOption
import com.buffy.photomusic.model.AudioMode
import com.buffy.photomusic.model.CropState
import com.buffy.photomusic.model.EditorState
import com.buffy.photomusic.model.ExportPlan
import com.buffy.photomusic.model.NormRect
import com.buffy.photomusic.model.SizeOption
import com.buffy.photomusic.model.VideoInfo
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Decides every technical export setting from the source video and the user's edits.
 *
 * Quality rules:
 *  - "Otomatik" keeps the source short side. 720p stays 720p, 1080p stays 1080p, 4K stays 4K.
 *  - The source frame rate is kept.
 *  - The bitrate is never lower than a high-quality H.264 target for the output size.
 *  - Audio bitrate follows the source, within AAC limits.
 *  - A trim-only edit is a stream-copy candidate; no generation loss when the cut allows it.
 */
object ExportPlanner {

    private const val MAX_ZOOM = 8f

    fun aspectRatio(info: VideoInfo, option: AspectOption, freeRect: NormRect): Float =
        aspectRatioFor(info.width, info.height, option, freeRect)

    fun normalizedCrop(info: VideoInfo, crop: CropState): NormRect =
        normalizedCropFor(info.width, info.height, crop)

    fun plan(state: EditorState): ExportPlan {
        val info = state.info
        return planFor(
            width = info.width,
            height = info.height,
            fps = info.fps,
            videoBitrate = info.videoBitrate,
            videoMime = info.videoMime,
            hasAudio = info.hasAudio,
            audioBitrate = info.audioBitrate,
            audioChannels = info.audioChannels,
            startMs = state.startMs,
            endMs = state.endMs,
            crop = state.crop,
            sizeOption = state.sizeOption,
            audioMode = state.audioMode,
            customVolume = state.customVolume,
        )
    }

    /** Pure planning function. Kept free of Android types so it can be unit tested on the JVM. */
    fun planFor(
        width: Int,
        height: Int,
        fps: Float,
        videoBitrate: Int?,
        videoMime: String?,
        hasAudio: Boolean,
        audioBitrate: Int?,
        audioChannels: Int,
        startMs: Long,
        endMs: Long,
        crop: CropState,
        sizeOption: SizeOption,
        audioMode: AudioMode,
        customVolume: Float,
    ): ExportPlan {
        val cropRect = normalizedCropFor(width, height, crop)
        val aspect = aspectRatioFor(width, height, crop.aspect, crop.freeRect)
        val autoShortSide = min(width, height)

        // ---- Output resolution -------------------------------------------------------------
        val (targetWidth, targetHeight) = when {
            // Free crop keeps exactly the pixels inside the rectangle (never upscaled).
            sizeOption == SizeOption.AUTO && crop.aspect == AspectOption.FREE -> {
                even(cropRect.width * width) to even(cropRect.height * height)
            }
            sizeOption == SizeOption.AUTO -> {
                if (aspect >= 1f) {
                    even(autoShortSide * aspect) to even(autoShortSide)
                } else {
                    even(autoShortSide) to even(autoShortSide / aspect)
                }
            }
            else -> {
                val short = sizeOption.shortSide ?: autoShortSide
                if (aspect >= 1f) {
                    even(short * aspect) to even(short)
                } else {
                    even(short) to even(short / aspect)
                }
            }
        }

        val cropChanged = !cropRect.isFull
        val sizeChanged = targetWidth != width || targetHeight != height
        val videoWillChange = cropChanged || sizeChanged

        // ---- Frame rate & bitrates ----------------------------------------------------------
        val safeFps = if (fps.isFinite() && fps > 0f) fps.coerceIn(1f, 120f) else 30f
        val sourcePixels = width.toFloat() * height.toFloat()
        val sourceBpp = videoBitrate
            ?.takeIf { it > 0 }
            ?.toFloat()
            ?.div(sourcePixels * safeFps)
        val isH264Source = videoMime?.contains("avc", ignoreCase = true) == true ||
            videoMime?.contains("h264", ignoreCase = true) == true
        // 0.10–0.12 bits/pixel/frame is a high-quality H.264 target. A high-bitrate source
        // keeps its full quality budget (plus a little headroom for the H.264 encoder).
        // For a smaller output the budget scales with the output pixel count; the total is
        // capped far above practical phone/camera bitrates.
        val bpp = ((sourceBpp ?: 0.12f) * (if (isH264Source) 1.12f else 1.06f))
            .coerceIn(0.10f, 0.60f)
        val targetVideoBitrate = (bpp * targetWidth.toFloat() * targetHeight.toFloat() * safeFps)
            .roundToInt()
            .coerceIn(1_500_000, 150_000_000)

        val audioVolume = when (audioMode) {
            AudioMode.ORIGINAL -> 1f
            AudioMode.MUTED -> 0f
            AudioMode.CUSTOM -> customVolume.coerceIn(0f, 2f)
        }
        val includeAudio = hasAudio && audioVolume > 0.0001f
        val audioChanged = hasAudio && audioMode != AudioMode.ORIGINAL
        val targetAudioBitrate = if (!includeAudio) 0 else {
            val mono = audioChannels <= 1
            val fallback = if (mono) 128_000 else 192_000
            val floor = if (mono) 96_000 else 128_000
            val ceiling = when {
                audioChannels >= 6 -> 512_000
                audioChannels >= 3 -> 384_000
                mono -> 192_000
                else -> 320_000
            }
            (audioBitrate?.takeIf { it > 0 } ?: fallback).coerceIn(floor, ceiling)
        }

        val trimOnly = !videoWillChange && audioMode == AudioMode.ORIGINAL
        val duration = (endMs - startMs).coerceAtLeast(0L)
        return ExportPlan(
            targetWidth = targetWidth,
            targetHeight = targetHeight,
            outputAspect = aspect,
            cropRect = cropRect,
            cropChanged = cropChanged,
            sizeChanged = sizeChanged,
            videoWillChange = videoWillChange,
            videoBitrate = targetVideoBitrate,
            audioBitrate = targetAudioBitrate,
            includeAudio = includeAudio,
            audioVolume = audioVolume,
            audioChanged = audioChanged,
            streamCopyCandidate = trimOnly,
            // Media3 can only save work on a trim that starts inside the file.
            trimOptimization = trimOnly && startMs > 0L,
            outputFps = safeFps,
            durationMs = duration,
        )
    }

    private fun aspectRatioFor(width: Int, height: Int, option: AspectOption, freeRect: NormRect): Float {
        val source = width.toFloat() / height.toFloat()
        return when (option) {
            AspectOption.ORIGINAL -> source
            AspectOption.FREE -> {
                val rect = freeRect.sanitized()
                val pixelWidth = rect.width * width
                val pixelHeight = rect.height * height
                if (pixelWidth > 0f && pixelHeight > 0f) pixelWidth / pixelHeight else source
            }
            else -> option.ratio ?: source
        }
    }

    private fun normalizedCropFor(width: Int, height: Int, crop: CropState): NormRect {
        if (crop.aspect == AspectOption.FREE) {
            val rect = crop.freeRect.sanitized()
            return if (rect.width < 0.01f || rect.height < 0.01f) NormRect() else rect
        }
        val sourceAspect = width.toFloat() / height.toFloat()
        val targetAspect = aspectRatioFor(width, height, crop.aspect, crop.freeRect)
        val base = baseCoverRect(sourceAspect, targetAspect)
        val zoom = crop.zoom.coerceIn(1f, MAX_ZOOM)
        val cropWidth = base.width / zoom
        val cropHeight = base.height / zoom
        val halfW = cropWidth / 2f
        val halfH = cropHeight / 2f
        val cx = crop.centerX.coerceIn(halfW, 1f - halfW)
        val cy = crop.centerY.coerceIn(halfH, 1f - halfH)
        return NormRect(cx - halfW, cy - halfH, cx + halfW, cy + halfH)
    }

    /** Largest rectangle with the target aspect that fits inside the source. */
    private fun baseCoverRect(sourceAspect: Float, targetAspect: Float): NormRect {
        return if (targetAspect >= sourceAspect) {
            val h = sourceAspect / targetAspect
            NormRect(0f, (1f - h) / 2f, 1f, (1f + h) / 2f)
        } else {
            val w = targetAspect / sourceAspect
            NormRect((1f - w) / 2f, 0f, (1f + w) / 2f, 1f)
        }
    }

    private fun even(value: Float): Int {
        val rounded = value.roundToInt().coerceAtLeast(2)
        return if (rounded % 2 == 0) rounded else rounded + 1
    }

    private fun even(value: Int): Int = even(value.toFloat())

    /** Crop rectangle in Media3 normalised device coordinates (y points up). */
    fun toNdc(rect: NormRect): FloatArray = floatArrayOf(
        rect.left * 2f - 1f,
        rect.right * 2f - 1f,
        1f - rect.bottom * 2f,
        1f - rect.top * 2f,
    )

    fun minClipMs(info: VideoInfo): Long = min(1000L, info.durationMs).coerceAtLeast(200L)

    fun formatTime(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val totalSeconds = safe / 1000L
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        val tenths = (safe % 1000L) / 100L
        return String.format(Locale.US, "%02d:%02d.%d", minutes, seconds, tenths)
    }

    fun formatFps(fps: Float): String {
        return if (abs(fps - fps.toInt()) < 0.05f) {
            fps.toInt().toString()
        } else {
            String.format(Locale.US, "%.2f", fps).trimEnd('0').trimEnd('.')
        }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = 1024.0
        return when {
            bytes < kb -> "$bytes B"
            bytes < kb * kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            bytes < kb * kb * kb -> String.format(Locale.US, "%.1f MB", bytes / (kb * kb))
            else -> String.format(Locale.US, "%.2f GB", bytes / (kb * kb * kb))
        }
    }

    fun formatBitrate(bps: Int): String {
        return if (bps >= 1_000_000) {
            String.format(Locale.US, "%.1f Mbps", bps / 1_000_000f)
        } else {
            String.format(Locale.US, "%.0f kbps", bps / 1000f)
        }
    }
}
