package com.buffy.photomusic.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.buffy.photomusic.model.RecentItem
import com.buffy.photomusic.model.SavedVideo
import com.buffy.photomusic.model.VideoInfo
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

class VideoInspectionException(message: String) : Exception(message)

class VideoRepository(private val context: Context) {

    private val resolver = context.contentResolver
    private val tempDir: File get() = File(context.cacheDir, "export_tmp").apply { mkdirs() }

    // ---------------------------------------------------------------------------------------
    // Source analysis
    // ---------------------------------------------------------------------------------------

    /** Reads resolution, rotation, FPS, duration, bitrates and audio layout from the source. */
    fun inspect(uri: Uri): VideoInfo {
        val retriever = MediaMetadataRetriever()
        val extractor = MediaExtractor()
        try {
            try {
                retriever.setDataSource(context, uri)
            } catch (e: Exception) {
                throw VideoInspectionException("Bu video açılamadı. Lütfen başka bir video seçin.")
            }
            extractor.setDataSource(context, uri, null)

            val hasVideo = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes"
            if (!hasVideo) throw VideoInspectionException("Seçilen dosya bir video değil.")

            var videoFormat: MediaFormat? = null
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/") && videoFormat == null) videoFormat = format
                if (mime.startsWith("audio/") && audioFormat == null) audioFormat = format
            }
            val vf = videoFormat ?: throw VideoInspectionException("Videoda görüntü akışı bulunamadı.")

            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            if (durationMs <= 0L) throw VideoInspectionException("Videonun süresi okunamadı.")

            val rawWidth = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: vf.intOrNull(MediaFormat.KEY_WIDTH) ?: 0
            val rawHeight = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: vf.intOrNull(MediaFormat.KEY_HEIGHT) ?: 0
            if (rawWidth <= 0 || rawHeight <= 0) {
                throw VideoInspectionException("Videonun çözünürlüğü okunamadı.")
            }

            val metaRotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0
            val trackRotation = vf.intOrNull(MediaFormat.KEY_ROTATION) ?: 0
            val rotation = normalizeRotation(if (trackRotation != 0) trackRotation else metaRotation)
            val displayWidth = if (rotation == 90 || rotation == 270) rawHeight else rawWidth
            val displayHeight = if (rotation == 90 || rotation == 270) rawWidth else rawHeight

            val trackFps = vf.floatOrNull(MediaFormat.KEY_FRAME_RATE)
            val captureFps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)
                ?.toFloatOrNull()
            val fps = chooseFps(trackFps, captureFps, rawWidth, rawHeight, retriever, durationMs)

            val overallBitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                ?.toIntOrNull()
            val videoBitrate = vf.intOrNull(MediaFormat.KEY_BIT_RATE) ?: overallBitrate

            val audioMime = audioFormat?.getString(MediaFormat.KEY_MIME)
            val channels = audioFormat?.intOrNull(MediaFormat.KEY_CHANNEL_COUNT) ?: 0
            val sampleRate = audioFormat?.intOrNull(MediaFormat.KEY_SAMPLE_RATE) ?: 0
            val hasAudio = audioFormat != null && channels > 0
            val audioBitrate = audioFormat?.intOrNull(MediaFormat.KEY_BIT_RATE)

            val mime = resolver.getType(uri).orEmpty().ifBlank { "video/mp4" }
            val extractedName = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            val (queriedName, queriedSize) = queryNameAndSize(uri)

            return VideoInfo(
                uri = uri,
                displayName = (queriedName ?: extractedName ?: "video.mp4").trim().ifBlank { "video.mp4" },
                width = displayWidth,
                height = displayHeight,
                rotationDegrees = rotation,
                durationMs = durationMs,
                fps = fps,
                videoBitrate = videoBitrate?.takeIf { it > 0 },
                audioBitrate = audioBitrate?.takeIf { it > 0 },
                audioChannels = channels,
                audioSampleRate = sampleRate,
                hasAudio = hasAudio,
                videoMime = vf.getString(MediaFormat.KEY_MIME),
                audioMime = audioMime,
                sizeBytes = queriedSize,
            )
        } finally {
            runCatching { retriever.release() }
            runCatching { extractor.release() }
        }
    }

    private fun normalizeRotation(value: Int): Int {
        val mod = ((value % 360) + 360) % 360
        return ((mod + 45) / 90 * 90) % 360
    }

    private fun chooseFps(
        trackFps: Float?,
        captureFps: Float?,
        width: Int,
        height: Int,
        retriever: MediaMetadataRetriever,
        durationMs: Long,
    ): Float {
        var fps = trackFps?.takeIf { it.isFinite() && it > 0f } ?: 0f
        if (fps <= 0f && captureFps != null && captureFps.isFinite() && captureFps > 0f) {
            fps = captureFps
        }
        if (fps <= 0f) {
            val frames = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)
                ?.toLongOrNull() ?: 0L
            if (frames > 0 && durationMs > 0) fps = frames * 1000f / durationMs
        }
        if (captureFps != null && captureFps.isFinite() && captureFps > 0f && fps > 0f &&
            abs(captureFps - fps) <= fps * 0.05f
        ) {
            // Capture FPS keeps fractional rates such as 29.97 when available.
            fps = captureFps
        }
        if (fps <= 0f || !fps.isFinite()) fps = 30f
        return (Math.round(fps * 1000f) / 1000f).coerceIn(1f, 120f)
    }

    private fun MediaFormat.intOrNull(key: String): Int? =
        if (containsKey(key)) runCatching { getInteger(key) }.getOrNull() else null

    private fun MediaFormat.floatOrNull(key: String): Float? =
        if (containsKey(key)) {
            runCatching { getFloat(key) }.getOrNull()
                ?: runCatching { getInteger(key).toFloat() }.getOrNull()
                ?: runCatching { getLong(key).toFloat() }.getOrNull()
        } else null

    private fun queryNameAndSize(uri: Uri): Pair<String?, Long> {
        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                        val name = if (nameIndex >= 0 && !cursor.isNull(nameIndex)) cursor.getString(nameIndex) else null
                        val size = if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) cursor.getLong(sizeIndex) else 0L
                        return@use name to size
                    }
                }
        }
        return null to 0L
    }

    // ---------------------------------------------------------------------------------------
    // Temporary files
    // ---------------------------------------------------------------------------------------

    fun newTempFile(): File {
        val stamp = System.currentTimeMillis()
        return File(tempDir, "export_$stamp.mp4")
    }

    /** Removes leftovers from a previous crashed or cancelled export. Never touches the source. */
    fun cleanTemp(keep: File? = null) {
        runCatching {
            tempDir.listFiles()?.forEach { file ->
                if (file != keep && file.isFile && System.currentTimeMillis() - file.lastModified() > 60_000L) {
                    file.delete()
                }
            }
        }
    }

    // ---------------------------------------------------------------------------------------
    // Gallery export through MediaStore
    // ---------------------------------------------------------------------------------------

    fun buildOutputName(): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return "MinimalEdit_$stamp.mp4"
    }

    /**
     * Copies the finished export into Movies/PhotoMusic through MediaStore.
     * On Android 10+ this needs no storage permission.
     */
    fun saveToGallery(
        source: File,
        durationMs: Long,
        width: Int,
        height: Int,
    ): SavedVideo {
        if (!source.exists() || source.length() == 0L) throw IOException("Dışa aktarılan dosya bulunamadı.")
        val displayName = buildOutputName()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveScoped(source, displayName, durationMs, width, height)
        } else {
            saveLegacy(source, displayName, durationMs, width, height)
        }
    }

    private fun saveScoped(
        source: File,
        displayName: String,
        durationMs: Long,
        width: Int,
        height: Int,
    ): SavedVideo {
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/PhotoMusic")
            put(MediaStore.Video.Media.IS_PENDING, 1)
            put(MediaStore.Video.Media.DURATION, durationMs)
            put(MediaStore.Video.Media.WIDTH, width)
            put(MediaStore.Video.Media.HEIGHT, height)
            put(MediaStore.Video.Media.DATE_ADDED, System.currentTimeMillis() / 1000L)
            put(MediaStore.Video.Media.DATE_TAKEN, System.currentTimeMillis())
        }
        val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(collection, values)
            ?: throw IOException("Galeri konumu oluşturulamadı.")
        try {
            resolver.openOutputStream(uri, "w")?.use { output ->
                source.inputStream().use { input -> input.copyTo(output) }
            } ?: throw IOException("Galeri dosyası yazılamadı.")
            val finish = ContentValues().apply {
                put(MediaStore.Video.Media.IS_PENDING, 0)
                put(MediaStore.Video.Media.SIZE, source.length())
            }
            resolver.update(uri, finish, null, null)
            return SavedVideo(
                uri = uri,
                displayName = displayName,
                sizeBytes = source.length(),
                durationMs = durationMs,
                width = width,
                height = height,
                usedStreamCopy = false,
            )
        } catch (t: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw if (t is IOException) t else IOException("Video galeriye kaydedilemedi.", t)
        }
    }

    @Suppress("DEPRECATION")
    private fun saveLegacy(
        source: File,
        requestedName: String,
        durationMs: Long,
        width: Int,
        height: Int,
    ): SavedVideo {
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "PhotoMusic")
        if (!dir.exists() && !dir.mkdirs()) throw IOException("Movies/PhotoMusic klasörü oluşturulamadı.")
        var destination = File(dir, requestedName)
        var suffix = 1
        while (destination.exists()) {
            destination = File(dir, requestedName.removeSuffix(".mp4") + "_${suffix++}.mp4")
        }
        source.copyTo(destination, overwrite = false)
        val displayName = destination.name
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.DATA, destination.absolutePath)
            put(MediaStore.Video.Media.DURATION, durationMs)
            put(MediaStore.Video.Media.WIDTH, width)
            put(MediaStore.Video.Media.HEIGHT, height)
            put(MediaStore.Video.Media.DATE_ADDED, System.currentTimeMillis() / 1000L)
        }
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: run {
                destination.delete()
                throw IOException("Video galeri veritabanına eklenemedi.")
            }
        runCatching {
            MediaScannerConnection.scanFile(context, arrayOf(destination.absolutePath), arrayOf("video/mp4"), null)
        }
        return SavedVideo(
            uri = uri,
            displayName = displayName,
            sizeBytes = destination.length(),
            durationMs = durationMs,
            width = width,
            height = height,
            usedStreamCopy = false,
        )
    }

    @Suppress("unused")
    private fun itemUri(id: Long): Uri =
        ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
}
