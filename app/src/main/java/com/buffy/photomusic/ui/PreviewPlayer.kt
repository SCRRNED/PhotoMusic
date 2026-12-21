package com.buffy.photomusic.ui

import android.app.Activity
import android.graphics.Matrix
import android.view.TextureView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.exoplayer.ExoPlayer
import com.buffy.photomusic.media.ExportPlanner
import com.buffy.photomusic.model.AspectOption
import com.buffy.photomusic.model.CropState
import com.buffy.photomusic.model.NormRect
import com.buffy.photomusic.model.VideoInfo
import com.buffy.photomusic.ui.theme.AccentBlue
import kotlin.math.max

/**
 * TextureView bound to ExoPlayer. The matrix maps the crop window of the (already
 * rotation-corrected) video onto the view. Works for both inline framing and full screen.
 */
@Composable
fun PreviewTexture(
    player: ExoPlayer,
    info: VideoInfo,
    cropRect: NormRect,
    modifier: Modifier = Modifier,
) {
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    val textureHolder = remember { arrayOfNulls<TextureView>(1) }
    val matrix = remember(cropRect, viewSize, info.width, info.height) {
        if (viewSize.width <= 0 || viewSize.height <= 0) {
            Matrix()
        } else {
            previewMatrix(
                viewSize.width.toFloat(),
                viewSize.height.toFloat(),
                info.width.toFloat(),
                info.height.toFloat(),
                cropRect,
            )
        }
    }

    Box(modifier = modifier.onSizeChanged { viewSize = it }) {
        AndroidView(
            factory = { context ->
                TextureView(context).also { view ->
                    textureHolder[0] = view
                    player.setVideoTextureView(view)
                }
            },
            update = { view ->
                if (viewSize.width > 0 && viewSize.height > 0) view.setTransform(matrix)
            },
            modifier = Modifier.matchParentSize(),
        )
    }

    LaunchedEffect(matrix, viewSize) {
        if (viewSize.width > 0 && viewSize.height > 0) textureHolder[0]?.setTransform(matrix)
    }
    DisposableEffect(player) {
        onDispose {
            textureHolder[0]?.let { player.clearVideoTextureView(it) }
            textureHolder[0] = null
        }
    }
}

/**
 * Builds the TextureView matrix that shows exactly [rect] from the source.
 * The texture is stretched to the view by default, so coordinates start in view space.
 * `scale` uses cover semantics: the crop centre goes to the view centre and any excess is
 * cropped equally (used in full-screen where the screen aspect differs from the video).
 */
fun previewMatrix(
    viewWidth: Float,
    viewHeight: Float,
    sourceWidth: Float,
    sourceHeight: Float,
    rect: NormRect,
): Matrix {
    val clean = rect.sanitized()
    val w = clean.width.coerceAtLeast(0.001f)
    val h = clean.height.coerceAtLeast(0.001f)
    val centerX = clean.left + w / 2f
    val centerY = clean.top + h / 2f
    val scalePx = max(viewWidth / (w * sourceWidth), viewHeight / (h * sourceHeight))
    val scaleX = scalePx * sourceWidth / viewWidth
    val scaleY = scalePx * sourceHeight / viewHeight
    val tx = viewWidth / 2f - centerX * sourceWidth * scalePx
    val ty = viewHeight / 2f - centerY * sourceHeight * scalePx
    return Matrix().apply {
        setScale(scaleX, scaleY)
        postTranslate(tx, ty)
    }
}

/**
 * Inline preview stage. In fixed-aspect modes the rounded frame itself has the target
 * aspect and shows exactly the export framing. In "Serbest" mode the whole source is shown
 * with a draggable crop rectangle.
 */
@Composable
fun InlinePreview(
    player: ExoPlayer,
    info: VideoInfo,
    crop: CropState,
    cropEnabled: Boolean,
    onCropGesture: (panX: Float, panY: Float, zoom: Float, frameW: Int, frameH: Int) -> Unit,
    onFreeRectChange: (NormRect) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (crop.aspect == AspectOption.FREE) {
        FreePreview(player, info, crop.freeRect, cropEnabled, onFreeRectChange, modifier)
    } else {
        FixedPreview(player, info, crop, cropEnabled, onCropGesture, modifier)
    }
}

@Composable
private fun FixedPreview(
    player: ExoPlayer,
    info: VideoInfo,
    crop: CropState,
    cropEnabled: Boolean,
    onCropGesture: (panX: Float, panY: Float, zoom: Float, frameW: Int, frameH: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val aspect = ExportPlanner.aspectRatio(info, crop.aspect, crop.freeRect).coerceIn(0.2f, 5f)
    val cropRect = ExportPlanner.normalizedCrop(info, crop)
    val gestureCallback by rememberUpdatedState(onCropGesture)
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        val (frameW, frameH) = fitSize(maxWidth, maxHeight, aspect)
        var framePx by remember { mutableStateOf(IntSize.Zero) }
        Box(
            modifier = Modifier
                .size(frameW, frameH)
                .clip(RoundedCornerShape(16.dp))
                .background(Color.Black)
                .then(
                    if (cropEnabled) {
                        Modifier
                            .pointerInput(info.uri, crop.aspect, framePx) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    if (framePx.width > 0 && framePx.height > 0) {
                                        gestureCallback(pan.x, pan.y, zoom, framePx.width, framePx.height)
                                    }
                                }
                            }
                    } else Modifier
                ),
        ) {
            PreviewTexture(player, info, cropRect, Modifier.matchParentSize())
            // Invisible layer that reports the frame size in pixels for gesture math.
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .onSizeChanged { framePx = it }
            )
            if (cropEnabled) {
                CropFrameOverlay(
                    modifier = Modifier.matchParentSize(),
                    lineWidth = with(density) { 1.dp.toPx() },
                )
            }
        }
    }
}

@Composable
private fun FreePreview(
    player: ExoPlayer,
    info: VideoInfo,
    freeRect: NormRect,
    cropEnabled: Boolean,
    onFreeRectChange: (NormRect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sourceAspect = info.width.toFloat() / info.height.toFloat()
    val rectState = rememberUpdatedState(freeRect.sanitized())
    val changeState = rememberUpdatedState(onFreeRectChange)
    val density = LocalDensity.current
    val cornerRadiusPx = with(density) { 8.dp.toPx() }
    val touchRadiusPx = with(density) { 34.dp.toPx() }
    val strokePx = with(density) { 2.dp.toPx() }
    val handleStrokePx = with(density) { 2.5.dp.toPx() }
    val gridPx = with(density) { 1.dp.toPx() }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        val (frameW, frameH) = fitSize(maxWidth, maxHeight, sourceAspect.coerceIn(0.2f, 5f))
        var framePx by remember { mutableStateOf(IntSize.Zero) }
        Box(
            modifier = Modifier
                .size(frameW, frameH)
                .clip(RoundedCornerShape(16.dp))
                .background(Color.Black)
                .onSizeChanged { framePx = it },
        ) {
            PreviewTexture(player, info, NormRect(), Modifier.matchParentSize())
            Canvas(
                modifier = Modifier
                    .matchParentSize()
                    .then(
                        if (cropEnabled) {
                            Modifier.pointerInput(info.uri, framePx) {
                                if (framePx.width <= 0 || framePx.height <= 0) return@pointerInput
                                val w = framePx.width.toFloat()
                                val h = framePx.height.toFloat()
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val startRect = rectState.value
                                    val corners = listOf(
                                        Offset(startRect.left * w, startRect.top * h),
                                        Offset(startRect.right * w, startRect.top * h),
                                        Offset(startRect.right * w, startRect.bottom * h),
                                        Offset(startRect.left * w, startRect.bottom * h),
                                    )
                                    val corner = corners.indices
                                        .minByOrNull { (corners[it] - down.position).getDistance() }
                                        ?.takeIf { (corners[it] - down.position).getDistance() <= touchRadiusPx }
                                    val inside = down.position.x in (startRect.left * w)..(startRect.right * w) &&
                                        down.position.y in (startRect.top * h)..(startRect.bottom * h)
                                    if (corner == null && !inside) return@awaitEachGesture
                                    down.consume()
                                    drag(down.id) { change ->
                                        val delta = change.positionChange()
                                        val r = rectState.value
                                        val dxN = delta.x * r.width / w
                                        val dyN = delta.y * r.height / h
                                        val minSize = 0.08f
                                        var l = r.left
                                        var t = r.top
                                        var right = r.right
                                        var bottom = r.bottom
                                        if (corner == null) {
                                            // Move the whole window without changing its size.
                                            val shiftX = dxN.coerceIn(-r.left, 1f - r.right)
                                            val shiftY = dyN.coerceIn(-r.top, 1f - r.bottom)
                                            l += shiftX; right += shiftX
                                            t += shiftY; bottom += shiftY
                                        } else {
                                            when (corner) {
                                                0 -> {
                                                    l = (r.left + dxN).coerceIn(0f, r.right - minSize)
                                                    t = (r.top + dyN).coerceIn(0f, r.bottom - minSize)
                                                }
                                                1 -> {
                                                    right = (r.right + dxN).coerceIn(r.left + minSize, 1f)
                                                    t = (r.top + dyN).coerceIn(0f, r.bottom - minSize)
                                                }
                                                2 -> {
                                                    right = (r.right + dxN).coerceIn(r.left + minSize, 1f)
                                                    bottom = (r.bottom + dyN).coerceIn(r.top + minSize, 1f)
                                                }
                                                3 -> {
                                                    l = (r.left + dxN).coerceIn(0f, r.right - minSize)
                                                    bottom = (r.bottom + dyN).coerceIn(r.top + minSize, 1f)
                                                }
                                            }
                                        }
                                        changeState.value(NormRect(l, t, right, bottom))
                                        change.consume()
                                    }
                                }
                            }
                        } else Modifier
                    )
            ) {
                val r = rectState.value
                val left = r.left * size.width
                val top = r.top * size.height
                val right = r.right * size.width
                val bottom = r.bottom * size.height
                val mask = Color.Black.copy(alpha = 0.66f)
                // Darken everything outside the crop rectangle.
                drawRect(mask, Offset(0f, 0f), Size(size.width, top))
                drawRect(mask, Offset(0f, bottom), Size(size.width, size.height - bottom))
                drawRect(mask, Offset(0f, top), Size(left, bottom - top))
                drawRect(mask, Offset(right, top), Size(size.width - right, bottom - top))

                // Rule-of-thirds grid inside the crop.
                for (i in 1..2) {
                    val x = left + (right - left) * i / 3f
                    val y = top + (bottom - top) * i / 3f
                    drawLine(Color.White.copy(alpha = 0.30f), Offset(x, top), Offset(x, bottom), gridPx)
                    drawLine(Color.White.copy(alpha = 0.30f), Offset(left, y), Offset(right, y), gridPx)
                }
                drawRect(
                    color = AccentBlue,
                    topLeft = Offset(left, top),
                    size = Size(right - left, bottom - top),
                    style = Stroke(strokePx),
                )
                val handles = listOf(
                    Offset(left, top), Offset(right, top), Offset(right, bottom), Offset(left, bottom),
                )
                handles.forEach { point ->
                    drawCircle(Color.White, radius = cornerRadiusPx, center = point)
                    drawCircle(AccentBlue, radius = cornerRadiusPx, center = point, style = Stroke(handleStrokePx))
                }
            }
        }
    }
}

@Composable
private fun CropFrameOverlay(modifier: Modifier = Modifier, lineWidth: Float) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val grid = Color.White.copy(alpha = 0.22f)
        for (i in 1..2) {
            drawLine(grid, Offset(w * i / 3f, 0f), Offset(w * i / 3f, h), lineWidth)
            drawLine(grid, Offset(0f, h * i / 3f), Offset(w, h * i / 3f), lineWidth)
        }
        val corner = 20.dp.toPx()
        val inset = 10.dp.toPx()
        val stroke = Stroke(width = 2.5.dp.toPx())
        val blue = AccentBlue.copy(alpha = 0.95f)
        // Corner brackets
        drawLine(blue, Offset(inset, inset + corner), Offset(inset, inset), stroke.width)
        drawLine(blue, Offset(inset, inset), Offset(inset + corner, inset), stroke.width)
        drawLine(blue, Offset(w - inset - corner, inset), Offset(w - inset, inset), stroke.width)
        drawLine(blue, Offset(w - inset, inset), Offset(w - inset, inset + corner), stroke.width)
        drawLine(blue, Offset(inset, h - inset - corner), Offset(inset, h - inset), stroke.width)
        drawLine(blue, Offset(inset, h - inset), Offset(inset + corner, h - inset), stroke.width)
        drawLine(blue, Offset(w - inset - corner, h - inset), Offset(w - inset, h - inset), stroke.width)
        drawLine(blue, Offset(w - inset, h - inset), Offset(w - inset, h - inset - corner), stroke.width)
    }
}

/** Full-screen playback that still shows the current framing. */
@Composable
fun FullscreenPreview(
    player: ExoPlayer,
    info: VideoInfo,
    crop: CropState,
    isPlaying: Boolean,
    muted: Boolean,
    onTogglePlay: () -> Unit,
    onToggleMute: () -> Unit,
    onClose: () -> Unit,
) {
    val cropRect = ExportPlanner.normalizedCrop(info, crop)
    val view = LocalView.current
    DisposableEffect(Unit) {
        val activity = view.context as? Activity
        val controller = activity?.window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()) }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        PreviewTexture(player, info, cropRect, Modifier.fillMaxSize())
        // Top and bottom scrims keep controls readable on bright videos.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
                .align(Alignment.TopCenter)
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent)))
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .align(Alignment.BottomCenter)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))))
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircleIconButton(
                icon = Icons.Rounded.FullscreenExit,
                contentDescription = "Tam ekrandan çık",
                onClick = onClose,
                size = 46.dp,
                background = Color.Black.copy(alpha = 0.45f),
            )
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    info.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    maxLines = 1,
                )
                Text(
                    "${info.width}×${info.height} • ${ExportPlanner.formatFps(info.fps)} fps",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.72f),
                )
            }
        }
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(bottom = 22.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            CircleIconButton(
                icon = if (muted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                contentDescription = if (muted) "Sesi aç" else "Sesi kapat",
                onClick = onToggleMute,
                size = 52.dp,
                background = Color.White.copy(alpha = 0.16f),
            )
            CircleIconButton(
                icon = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (isPlaying) "Duraklat" else "Oynat",
                onClick = onTogglePlay,
                size = 68.dp,
                background = Color.Transparent,
                tint = Color.White,
                modifier = Modifier.background(com.buffy.photomusic.ui.theme.AppBrandBrush, CircleShape),
            )
            CircleIconButton(
                icon = Icons.Rounded.Close,
                contentDescription = "Kapat",
                onClick = onClose,
                size = 52.dp,
                background = Color.White.copy(alpha = 0.16f),
            )
        }
    }
}

private fun fitSize(maxWidth: Dp, maxHeight: Dp, aspect: Float): Pair<Dp, Dp> {
    if (maxWidth.value <= 0f || maxHeight.value <= 0f) return 0.dp to 0.dp
    return if (maxWidth / maxHeight > aspect) {
        val h = maxHeight
        val w = h * aspect
        w to h
    } else {
        val w = maxWidth
        val h = w / aspect
        w to h
    }
}
