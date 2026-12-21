package com.buffy.photomusic.media

import com.buffy.photomusic.model.AspectOption
import com.buffy.photomusic.model.AudioMode
import com.buffy.photomusic.model.CropState
import com.buffy.photomusic.model.NormRect
import com.buffy.photomusic.model.SizeOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ExportPlannerTest {

    private fun plan(
        width: Int = 1920,
        height: Int = 1080,
        fps: Float = 30f,
        videoBitrate: Int? = 10_000_000,
        videoMime: String? = "video/avc",
        hasAudio: Boolean = true,
        audioBitrate: Int? = 192_000,
        audioChannels: Int = 2,
        startMs: Long = 0L,
        endMs: Long = 60_000L,
        crop: CropState = CropState(),
        size: SizeOption = SizeOption.AUTO,
        audioMode: AudioMode = AudioMode.ORIGINAL,
        customVolume: Float = 1f,
    ) = ExportPlanner.planFor(
        width = width,
        height = height,
        fps = fps,
        videoBitrate = videoBitrate,
        videoMime = videoMime,
        hasAudio = hasAudio,
        audioBitrate = audioBitrate,
        audioChannels = audioChannels,
        startMs = startMs,
        endMs = endMs,
        crop = crop,
        sizeOption = size,
        audioMode = audioMode,
        customVolume = customVolume,
    )

    @Test
    fun `1080p source stays 1080p`() {
        val p = plan(width = 1920, height = 1080)
        assertEquals(1920, p.targetWidth)
        assertEquals(1080, p.targetHeight)
        assertFalse(p.sizeChanged)
    }

    @Test
    fun `4K source stays 4K`() {
        val p = plan(width = 3840, height = 2160, videoBitrate = 40_000_000)
        assertEquals(3840, p.targetWidth)
        assertEquals(2160, p.targetHeight)
        assertFalse(p.sizeChanged)
    }

    @Test
    fun `720p source is not upscaled to 1080p`() {
        val p = plan(width = 1280, height = 720, videoBitrate = 5_000_000)
        assertEquals(1280, p.targetWidth)
        assertEquals(720, p.targetHeight)
        assertFalse(p.sizeChanged)
    }

    @Test
    fun `source fps is preserved`() {
        val p = plan(fps = 29.97f)
        assertEquals(29.97f, p.outputFps, 0.0001f)
    }

    @Test
    fun `portrait 9x16 keeps source short side`() {
        val p = plan(crop = CropState(aspect = AspectOption.R9_16))
        assertEquals(1080, p.targetWidth)
        assertEquals(1920, p.targetHeight)
        assertTrue(p.cropChanged)
        assertTrue(p.videoWillChange)
        assertFalse(p.streamCopyCandidate)
    }

    @Test
    fun `square and 4x5 use source short side`() {
        val square = plan(crop = CropState(aspect = AspectOption.R1_1))
        assertEquals(1080, square.targetWidth)
        assertEquals(1080, square.targetHeight)

        val fourFive = plan(crop = CropState(aspect = AspectOption.R4_5))
        assertEquals(1080, fourFive.targetWidth)
        assertEquals(1350, fourFive.targetHeight)
    }

    @Test
    fun `manual resolutions are even and preserve aspect`() {
        val p720 = plan(size = SizeOption.P720)
        assertEquals(1280, p720.targetWidth)
        assertEquals(720, p720.targetHeight)

        val p1080 = plan(size = SizeOption.P1080)
        assertEquals(1920, p1080.targetWidth)
        assertEquals(1080, p1080.targetHeight)

        val p480 = plan(size = SizeOption.P480)
        assertEquals(854, p480.targetWidth)
        assertEquals(480, p480.targetHeight)

        val p4k = plan(size = SizeOption.P2160, crop = CropState(aspect = AspectOption.R9_16))
        assertEquals(2160, p4k.targetWidth)
        assertEquals(3840, p4k.targetHeight)
    }

    @Test
    fun `trim only with original sound is a stream copy candidate`() {
        val p = plan(startMs = 2_000L, endMs = 8_000L)
        assertTrue(p.streamCopyCandidate)
        assertTrue(p.trimOptimization)
        assertEquals(6_000L, p.durationMs)
        assertEquals(1920, p.targetWidth)
    }

    @Test
    fun `audio edits and geometry changes disable stream copy`() {
        assertFalse(plan(audioMode = AudioMode.MUTED).streamCopyCandidate)
        assertFalse(plan(audioMode = AudioMode.CUSTOM, customVolume = 0.5f).streamCopyCandidate)
        assertFalse(plan(size = SizeOption.P720).streamCopyCandidate)
        assertFalse(plan(crop = CropState(aspect = AspectOption.R16_9, zoom = 1.5f)).streamCopyCandidate)
        // Selecting the source's own resolution is not a change, so copy stays possible.
        assertTrue(plan(size = SizeOption.P1080).streamCopyCandidate)
    }

    @Test
    fun `original aspect at exact 16x9 remains lossless-capable`() {
        val p = plan(crop = CropState(aspect = AspectOption.R16_9))
        assertFalse(p.cropChanged)
        assertFalse(p.videoWillChange)
        assertTrue(p.streamCopyCandidate)
    }

    @Test
    fun `mute removes audio and zero custom volume removes audio`() {
        val muted = plan(audioMode = AudioMode.MUTED)
        assertFalse(muted.includeAudio)
        assertEquals(0, muted.audioBitrate)
        assertEquals(0f, muted.audioVolume, 0.0001f)

        val zero = plan(audioMode = AudioMode.CUSTOM, customVolume = 0f)
        assertFalse(zero.includeAudio)

        val boosted = plan(audioMode = AudioMode.CUSTOM, customVolume = 1.5f)
        assertTrue(boosted.includeAudio)
        assertEquals(1.5f, boosted.audioVolume, 0.0001f)
    }

    @Test
    fun `audio bitrate follows the source within AAC limits`() {
        assertEquals(256_000, plan(audioBitrate = 256_000).audioBitrate)
        assertEquals(320_000, plan(audioBitrate = 640_000, audioChannels = 2).audioBitrate)
        assertEquals(128_000, plan(audioBitrate = 48_000, audioChannels = 2).audioBitrate)
        assertEquals(96_000, plan(audioBitrate = 48_000, audioChannels = 1).audioBitrate)
        assertEquals(160_000, plan(audioBitrate = 160_000, audioChannels = 1).audioBitrate)
        assertEquals(128_000, plan(audioBitrate = null, audioChannels = 1).audioBitrate)
        assertEquals(192_000, plan(audioBitrate = null, audioChannels = 2).audioBitrate)
    }

    @Test
    fun `video bitrate keeps high quality and never drops below source quality budget`() {
        val fullHd = plan(videoBitrate = null)
        val fullHdPixels = 1920f * 1080f * 30f
        assertTrue(fullHd.videoBitrate >= (0.10f * fullHdPixels).toInt())

        val highBitrateSource = plan(videoBitrate = 20_000_000)
        assertTrue(highBitrateSource.videoBitrate >= 20_000_000)

        val fourK = plan(width = 3840, height = 2160, videoBitrate = 40_000_000)
        assertTrue(fourK.videoBitrate >= 35_000_000)

        val lowBitrateSource = plan(videoBitrate = 1_000_000)
        assertTrue(lowBitrateSource.videoBitrate >= (0.10f * fullHdPixels).toInt())
    }

    @Test
    fun `free crop keeps native crop pixels without upscaling`() {
        val rect = NormRect(0.25f, 0.25f, 0.75f, 0.75f)
        val p = plan(crop = CropState(aspect = AspectOption.FREE, freeRect = rect))
        assertEquals(960, p.targetWidth)
        assertEquals(540, p.targetHeight)
        assertEquals(16f / 9f, p.outputAspect, 0.001f)
        val square = plan(crop = CropState(aspect = AspectOption.FREE, freeRect = NormRect(0.25f, 0.2f, 0.25f + 0.28125f, 0.7f)))
        assertEquals(540, square.targetWidth)
        assertEquals(540, square.targetHeight)
        assertEquals(1f, square.outputAspect, 0.001f)
    }

    @Test
    fun `zoomed crop stays inside the source and keeps target aspect`() {
        val crop = CropState(aspect = AspectOption.R9_16, zoom = 2.5f, centerX = 0.05f, centerY = 0.98f)
        val p = plan(crop = crop)
        assertEquals(9f / 16f, p.outputAspect, 0.001f)
        assertTrue(p.cropRect.left >= -0.0001f)
        assertTrue(p.cropRect.top >= -0.0001f)
        assertTrue(p.cropRect.right <= 1.0001f)
        assertTrue(p.cropRect.bottom <= 1.0001f)
        val pixelAspect = (p.cropRect.width * 1920f) / (p.cropRect.height * 1080f)
        assertTrue(abs(pixelAspect - 9f / 16f) < 0.01f)
    }

    @Test
    fun `ndc conversion flips the y axis`() {
        val ndc = ExportPlanner.toNdc(NormRect(0.1f, 0.2f, 0.9f, 0.8f))
        assertEquals(-0.8f, ndc[0], 0.0001f)
        assertEquals(0.8f, ndc[1], 0.0001f)
        assertEquals(-0.6f, ndc[2], 0.0001f)
        assertEquals(0.6f, ndc[3], 0.0001f)
    }
}
