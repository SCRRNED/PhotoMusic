package com.buffy.photomusic.model

import android.net.Uri

/** Technical facts about the source video. The user never has to enter these. */
data class VideoInfo(
    val uri: Uri,
    val displayName: String,
    /** Display width, with rotation already applied. */
    val width: Int,
    /** Display height, with rotation already applied. */
    val height: Int,
    val rotationDegrees: Int,
    val durationMs: Long,
    val fps: Float,
    val videoBitrate: Int?,
    val audioBitrate: Int?,
    val audioChannels: Int,
    val audioSampleRate: Int,
    val hasAudio: Boolean,
    val videoMime: String?,
    val audioMime: String?,
    val sizeBytes: Long,
)

enum class AspectOption(val label: String, val ratio: Float?) {
    ORIGINAL("Orijinal", null),
    R16_9("16:9", 16f / 9f),
    R9_16("9:16", 9f / 16f),
    R1_1("1:1", 1f),
    R4_5("4:5", 4f / 5f),
    FREE("Serbest", null),
}

enum class SizeOption(val label: String, val shortSide: Int?) {
    AUTO("Otomatik (Orijinal)", null),
    P480("480p", 480),
    P720("720p HD", 720),
    P1080("1080p Full HD", 1080),
    P1440("1440p", 1440),
    P2160("2160p 4K", 2160),
}

enum class AudioMode { ORIGINAL, MUTED, CUSTOM }

enum class EditorTool(val label: String) {
    TRIM("Kes"),
    CROP("Kadraj"),
    RESIZE("Çözünürlük"),
    AUDIO("Ses"),
}

/** Rectangle in normalised source space: 0..1 from left/top. */
data class NormRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f,
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top

    fun sanitized(): NormRect {
        val l = left.coerceIn(0f, 1f)
        val t = top.coerceIn(0f, 1f)
        val r = right.coerceIn(0f, 1f)
        val b = bottom.coerceIn(0f, 1f)
        return NormRect(
            left = minOf(l, r),
            top = minOf(t, b),
            right = maxOf(l, r),
            bottom = maxOf(t, b),
        )
    }

    val isFull: Boolean
        get() = left <= 0.0005f && top <= 0.0005f && right >= 0.9995f && bottom >= 0.9995f
}

data class CropState(
    val aspect: AspectOption = AspectOption.ORIGINAL,
    /** 1 = the aspect frame is filled without extra zoom. */
    val zoom: Float = 1f,
    val centerX: Float = 0.5f,
    val centerY: Float = 0.5f,
    /** Only used when [aspect] is [AspectOption.FREE]. */
    val freeRect: NormRect = NormRect(),
)

data class EditorState(
    val info: VideoInfo,
    val startMs: Long = 0L,
    val endMs: Long = info.durationMs,
    val crop: CropState = CropState(),
    val sizeOption: SizeOption = SizeOption.AUTO,
    val audioMode: AudioMode = AudioMode.ORIGINAL,
    val customVolume: Float = 1f,
    val tool: EditorTool = EditorTool.TRIM,
    val previewMuted: Boolean = false,
    val fullscreen: Boolean = false,
) {
    val selectedDurationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
    val isTrimmed: Boolean get() = startMs > 0L || endMs < info.durationMs
}

data class RecentItem(
    val uri: String,
    val displayName: String,
    val savedAt: Long,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val streamCopy: Boolean,
)

data class SavedVideo(
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val usedStreamCopy: Boolean,
)

/** Result of the automatic export planner. */
data class ExportPlan(
    val targetWidth: Int,
    val targetHeight: Int,
    val outputAspect: Float,
    val cropRect: NormRect,
    val cropChanged: Boolean,
    val sizeChanged: Boolean,
    val videoWillChange: Boolean,
    val videoBitrate: Int,
    val audioBitrate: Int,
    val includeAudio: Boolean,
    val audioVolume: Float,
    val audioChanged: Boolean,
    /** Only trimming; codecs/streams can be copied if the cut starts on a key frame. */
    val streamCopyCandidate: Boolean,
    /** Trim-only export where Media3 may copy the untouched tail without recoding. */
    val trimOptimization: Boolean,
    val outputFps: Float,
    val durationMs: Long,
) {
    val targetLabel: String get() = "${targetWidth}×${targetHeight}"
    val fpsLabel: String
        get() = if (kotlin.math.abs(outputFps - outputFps.toInt()) < 0.05f) {
            outputFps.toInt().toString()
        } else {
            String.format(java.util.Locale.US, "%.2f", outputFps).trimEnd('0').trimEnd('.')
        }
}

sealed interface ExportUiState {
    data object Idle : ExportUiState
    data class Running(
        val progress: Float,
        val etaSeconds: Long?,
        val message: String,
    ) : ExportUiState

    data class Success(
        val video: SavedVideo,
        val plan: ExportPlan,
    ) : ExportUiState

    data class Failed(val message: String) : ExportUiState
}
