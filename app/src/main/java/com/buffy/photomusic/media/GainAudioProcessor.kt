package com.buffy.photomusic.media

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Simple PCM gain stage used for the "Ses seviyesi" slider.
 * Media3's audio graph feeds 16-bit PCM, so every sample is scaled and clipped safely.
 */
@UnstableApi
class GainAudioProcessor(private val gain: Float) : BaseAudioProcessor() {

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return if (abs(gain - 1f) < 0.001f) AudioProcessor.AudioFormat.NOT_SET else inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) {
            replaceOutputBuffer(0).flip()
            return
        }
        val output = replaceOutputBuffer(remaining)
        val source = inputBuffer.order(ByteOrder.nativeOrder()).duplicate().order(ByteOrder.nativeOrder())
        val samples = source.asShortBuffer()
        while (samples.hasRemaining()) {
            val scaled = (samples.get().toInt() * gain).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            output.putShort(scaled.toShort())
        }
        inputBuffer.position(inputBuffer.limit())
        output.flip()
    }
}
