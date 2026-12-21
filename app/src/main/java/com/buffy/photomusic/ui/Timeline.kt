package com.buffy.photomusic.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.buffy.photomusic.ui.theme.AccentBlue
import com.buffy.photomusic.ui.theme.AppSurfaceHigh
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Visual trim bar with start/end handles, frame thumbnails and a live playhead.
 * Touching near a handle and dragging moves only that handle; updates are clamped upstream.
 */
@Composable
fun TrimTimeline(
    uri: String,
    durationMs: Long,
    startMs: Long,
    endMs: Long,
    playheadMs: Long,
    thumbnails: List<ImageBitmap?>,
    onScrubStart: () -> Unit,
    onStartChange: (Long) -> Unit,
    onEndChange: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val startState = rememberUpdatedState(startMs)
    val endState = rememberUpdatedState(endMs)
    val scrubState = rememberUpdatedState(onScrubStart)
    val startCallback = rememberUpdatedState(onStartChange)
    val endCallback = rememberUpdatedState(onEndChange)
    val safeDuration = durationMs.coerceAtLeast(1L)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(76.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(AppSurfaceHigh)
            .pointerInput(uri, safeDuration) {
                val edge = 11.dp.toPx()
                val handleGrab = 46.dp.toPx()
                var activeHandle = 0 // -1 = start, 1 = end
                fun xFor(ms: Long): Float =
                    edge + (ms.toFloat() / safeDuration).coerceIn(0f, 1f) * (size.width - 2f * edge)

                fun msFor(x: Float): Long =
                    (((x - edge) / (size.width - 2f * edge)).coerceIn(0f, 1f) * safeDuration).toLong()

                detectDragGestures(
                    onDragStart = { position ->
                        val sx = xFor(startState.value)
                        val ex = xFor(endState.value)
                        val distStart = abs(position.x - sx)
                        val distEnd = abs(position.x - ex)
                        activeHandle = when {
                            distStart <= handleGrab && distStart <= distEnd -> -1
                            distEnd <= handleGrab -> 1
                            else -> 0
                        }
                        if (activeHandle != 0) {
                            scrubState.value()
                            if (activeHandle == -1) startCallback.value(msFor(position.x))
                            else endCallback.value(msFor(position.x))
                        }
                    },
                    onDrag = { change, _ ->
                        if (activeHandle != 0) {
                            change.consume()
                            val ms = msFor(change.position.x)
                            if (activeHandle == -1) startCallback.value(ms) else endCallback.value(ms)
                        }
                    },
                    onDragEnd = { activeHandle = 0 },
                    onDragCancel = { activeHandle = 0 },
                )
            },
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(76.dp)) {
            val w = size.width
            val h = size.height
            val edge = 11.dp.toPx()
            val usable = (w - 2f * edge).coerceAtLeast(1f)
            val startX = edge + (startState.value.toFloat() / safeDuration).coerceIn(0f, 1f) * usable
            val endX = edge + (endState.value.toFloat() / safeDuration).coerceIn(0f, 1f) * usable

            // Thumbnail strip across the full source duration.
            val frameCount = thumbnails.size.coerceAtLeast(1)
            val cellW = usable / frameCount
            if (thumbnails.isEmpty()) {
                drawRect(Color(0xFF232A3B), Offset(edge, 0f), Size(usable, h))
            } else {
                for (i in thumbnails.indices) {
                    val cellLeft = (edge + i * cellW).roundToInt()
                    val cellRight = (edge + (i + 1) * cellW).roundToInt()
                    val cw = (cellRight - cellLeft).coerceAtLeast(1)
                    val frame = thumbnails[i]
                    if (frame != null) {
                        drawImage(
                            image = frame,
                            srcOffset = IntOffset.Zero,
                            srcSize = IntSize(frame.width, frame.height),
                            dstOffset = IntOffset(cellLeft, 0),
                            dstSize = IntSize(cw, h.roundToInt()),
                            filterQuality = FilterQuality.Low,
                        )
                    } else {
                        drawRect(Color(0xFF232A3B), Offset(cellLeft.toFloat(), 0f), Size(cw.toFloat(), h))
                    }
                }
            }

            // Dim the parts that will be removed.
            val dim = Color.Black.copy(alpha = 0.66f)
            drawRect(dim, Offset(0f, 0f), Size(startX.coerceAtLeast(0f), h))
            drawRect(dim, Offset(endX, 0f), Size((w - endX).coerceAtLeast(0f), h))

            // Selection outline.
            drawRect(
                color = AccentBlue.copy(alpha = 0.85f),
                topLeft = Offset(startX, 0f),
                size = Size((endX - startX).coerceAtLeast(1f), h),
                style = Stroke(width = 2.dp.toPx()),
            )

            // Handles.
            val handleW = 9.dp.toPx()
            val handleColor = AccentBlue
            val handleRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
            val startRect = Offset((startX - handleW / 2f).coerceIn(0f, w - handleW), 0f)
            val endRect = Offset((endX - handleW / 2f).coerceIn(0f, w - handleW), 0f)
            drawRoundRect(handleColor, startRect, Size(handleW, h), handleRadius)
            drawRoundRect(handleColor, endRect, Size(handleW, h), handleRadius)
            val grip = Color.White.copy(alpha = 0.92f)
            val gripHalf = 2.5.dp.toPx()
            for (cx in listOf(startRect.x + handleW / 2f, endRect.x + handleW / 2f)) {
                drawLine(grip, Offset(cx, h / 2f - 8.dp.toPx()), Offset(cx, h / 2f + 8.dp.toPx()), 2.dp.toPx())
            }

            // Live playhead, only while it is inside the selected range.
            val head = playheadMs
            if (head in startState.value..endState.value) {
                val hx = edge + (head.toFloat() / safeDuration).coerceIn(0f, 1f) * usable
                drawLine(Color.White, Offset(hx, 0f), Offset(hx, h), 2.dp.toPx())
                drawCircle(Color.White, radius = 4.dp.toPx(), center = Offset(hx, 5.dp.toPx()))
            }
        }
    }
}

