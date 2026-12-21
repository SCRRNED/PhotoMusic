package com.buffy.photomusic.media

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import java.io.File
import java.nio.ByteBuffer

object AudioExtractor {
    fun extract(context: Context, videoUri: Uri): Pair<Uri?, Long?> {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(context, videoUri, null)
            var audioIndex = -1
            for (i in 0 until extractor.trackCount) {
                val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) { audioIndex = i; break }
            }
            if (audioIndex < 0) return Pair(null, null)
            extractor.selectTrack(audioIndex)
            val format = extractor.getTrackFormat(audioIndex)
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L
            val outFile = File(context.cacheDir, "extracted_audio_${System.currentTimeMillis()}.mp4")
            val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val dstTrack = muxer.addTrack(format)
            muxer.start()
            val buffer = ByteBuffer.allocate(1024 * 1024)
            val info = android.media.MediaCodec.BufferInfo()
            while (true) {
                info.size = extractor.readSampleData(buffer, 0)
                if (info.size < 0) break
                info.presentationTimeUs = extractor.sampleTime
                info.flags = extractor.sampleFlags
                muxer.writeSampleData(dstTrack, buffer, info)
                extractor.advance()
            }
            muxer.stop()
            muxer.release()
            extractor.release()
            Pair(Uri.fromFile(outFile), durationUs / 1000)
        } catch (e: Exception) {
            try { extractor.release() } catch (_: Exception) {}
            Pair(null, null)
        }
    }
}
