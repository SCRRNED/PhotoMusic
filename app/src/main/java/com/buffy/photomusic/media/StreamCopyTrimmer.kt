package com.buffy.photomusic.media

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import kotlin.math.abs

/**
 * Lossless trim path.
 *
 * MediaExtractor/MediaMuxer copy the original video and audio samples without decoding or
 * encoding them. This is only valid when the requested start is on (or within 50 ms of) a
 * key frame. Otherwise the caller falls back to Media3, which re-encodes precisely.
 */
class StreamCopyTrimmer(private val context: Context) {

    sealed interface Result {
        data class Success(
            val width: Int,
            val height: Int,
            val durationMs: Long,
        ) : Result

        /** The cut does not start on a key frame; a precise transcode is needed. */
        data object NotAligned : Result

        data object Cancelled : Result

        data class Failed(val cause: Throwable) : Result
    }

    fun tryCopy(
        uri: Uri,
        startMs: Long,
        endMs: Long,
        displayWidth: Int,
        displayHeight: Int,
        output: File,
        onProgress: (Float) -> Unit,
        isCancelled: () -> Boolean,
    ): Result {
        val extractor = MediaExtractor()
        val retriever = MediaMetadataRetriever()
        var muxer: MediaMuxer? = null
        var started = false
        var success = false
        try {
            extractor.setDataSource(context, uri, null)
            retriever.setDataSource(context, uri)

            var videoTrack = -1
            var audioTrack = -1
            var videoFormat: MediaFormat? = null
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/") && videoTrack < 0) {
                    videoTrack = i
                    videoFormat = format
                } else if (mime.startsWith("audio/") && audioTrack < 0) {
                    audioTrack = i
                    audioFormat = format
                }
            }
            val vf = videoFormat ?: return Result.Failed(IOException("No video track"))
            extractor.selectTrack(videoTrack)
            if (audioTrack >= 0) extractor.selectTrack(audioTrack)

            val startUs = (startMs * 1000L).coerceAtLeast(0L)
            val endUs = endMs * 1000L
            if (endUs <= startUs) return Result.Failed(IOException("Empty trim"))

            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val firstTimeUs = extractor.sampleTime
            if (firstTimeUs < 0L) return Result.Failed(IOException("No samples after seek"))
            // Only use stream copy when the first video sample is the requested cut point.
            if (abs(firstTimeUs - startUs) > KEYFRAME_TOLERANCE_US) return Result.NotAligned

            val baselineUs = firstTimeUs
            val rotation = readRotation(vf, retriever)
            val mute = audioTrack >= 0

            muxer = MediaMuxer(output.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val muxVideoTrack = muxer.addTrack(vf)
            val muxAudioTrack = if (mute) muxer.addTrack(audioFormat!!) else -1
            if (rotation != 0) muxer.setOrientationHint(rotation)
            muxer.start()
            started = true

            var buffer = ByteBuffer.allocateDirect(INITIAL_BUFFER_BYTES)
            val info = MediaCodec.BufferInfo()
            var wroteVideo = false
            var wroteAudio = false
            var lastProgress = -1f
            val totalUs = (endUs - baselineUs).coerceAtLeast(1L)

            while (true) {
                if (isCancelled()) return Result.Cancelled
                val track = extractor.sampleTrackIndex
                if (track < 0) break
                val timeUs = extractor.sampleTime
                if (timeUs >= endUs) break
                if ((track == videoTrack || track == audioTrack) && timeUs >= baselineUs) {
                    val sampleSize = extractor.sampleSize
                    if (sampleSize > 0L) {
                        val size = sampleSize.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                        if (buffer.capacity() < size) {
                            buffer = ByteBuffer.allocateDirect(size + (size / 4))
                        }
                        buffer.clear()
                        val read = extractor.readSampleData(buffer, 0)
                        if (read > 0) {
                            val flags = if (track == videoTrack &&
                                (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0
                            ) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                            info.set(0, read, (timeUs - baselineUs).coerceAtLeast(0L), flags)
                            muxer.writeSampleData(
                                if (track == videoTrack) muxVideoTrack else muxAudioTrack,
                                buffer,
                                info,
                            )
                            if (track == videoTrack) wroteVideo = true else wroteAudio = true
                        }
                    }
                }
                extractor.advance()
                val progress = ((timeUs - baselineUs).toFloat() / totalUs).coerceIn(0f, 1f)
                if (progress - lastProgress >= 0.01f) {
                    lastProgress = progress
                    onProgress(progress)
                }
            }

            if (!wroteVideo || (mute && !wroteAudio)) {
                return Result.Failed(IOException("No samples were written for one or more tracks"))
            }
            muxer.stop()
            started = false
            success = true
            onProgress(1f)
            return Result.Success(
                width = displayWidth,
                height = displayHeight,
                durationMs = ((endUs - baselineUs) / 1000L).coerceAtLeast(1L),
            )
        } catch (t: Throwable) {
            return if (isCancelled()) Result.Cancelled else Result.Failed(t)
        } finally {
            if (started) runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
            runCatching { retriever.release() }
            if (!success) runCatching { output.delete() }
        }
    }

    private fun readRotation(format: MediaFormat, retriever: MediaMetadataRetriever): Int {
        val fromFormat = runCatching {
            if (format.containsKey(MediaFormat.KEY_ROTATION)) format.getInteger(MediaFormat.KEY_ROTATION) else 0
        }.getOrDefault(0)
        val fromMeta = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
            ?.toIntOrNull() ?: 0
        val raw = if (fromFormat != 0) fromFormat else fromMeta
        val mod = ((raw % 360) + 360) % 360
        return ((mod + 45) / 90 * 90) % 360
    }

    private companion object {
        const val KEYFRAME_TOLERANCE_US = 50_000L
        const val INITIAL_BUFFER_BYTES = 4 * 1024 * 1024
    }
}
