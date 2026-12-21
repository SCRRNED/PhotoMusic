package com.buffy.photomusic.ui

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Loads small frames for the visual timeline. Returns null entries for frames that fail. */
suspend fun loadTimelineThumbnails(
    context: Context,
    uri: Uri,
    durationMs: Long,
    count: Int = 10,
): List<ImageBitmap?> = withContext(Dispatchers.IO) {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(context, uri)
        val frames = ArrayList<ImageBitmap?>(count)
        for (i in 0 until count) {
            val fraction = (i + 0.5f) / count
            val timeUs = (durationMs.coerceAtLeast(1L) * 1000L * fraction).toLong()
            val bitmap = runCatching { frameAt(retriever, timeUs, 180, 100) }.getOrNull()
            frames.add(bitmap?.asImageBitmap())
        }
        frames
    } catch (_: Throwable) {
        List(count) { null }
    } finally {
        runCatching { retriever.release() }
    }
}

suspend fun loadSingleThumbnail(
    context: Context,
    uri: Uri,
    width: Int = 240,
    height: Int = 140,
): ImageBitmap? = withContext(Dispatchers.IO) {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(context, uri)
        runCatching { frameAt(retriever, 100_000L, width, height) }.getOrNull()?.asImageBitmap()
    } catch (_: Throwable) {
        null
    } finally {
        runCatching { retriever.release() }
    }
}

private fun frameAt(retriever: MediaMetadataRetriever, timeUs: Long, width: Int, height: Int): android.graphics.Bitmap? {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
        retriever.getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, width, height)
    } else {
        retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
    }
}
