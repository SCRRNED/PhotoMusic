package com.buffy.photomusic.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Hd
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.buffy.photomusic.media.ExportPlanner
import com.buffy.photomusic.model.AspectOption
import com.buffy.photomusic.model.AudioMode
import com.buffy.photomusic.model.EditorState
import com.buffy.photomusic.model.EditorTool
import com.buffy.photomusic.model.ExportUiState
import com.buffy.photomusic.model.SizeOption
import com.buffy.photomusic.ui.theme.AccentBlue
import com.buffy.photomusic.ui.theme.AppBackground
import com.buffy.photomusic.ui.theme.AppBrandBrush
import com.buffy.photomusic.ui.theme.AppError
import com.buffy.photomusic.ui.theme.AppMuted
import com.buffy.photomusic.ui.theme.AppStroke
import com.buffy.photomusic.ui.theme.AppSuccess
import com.buffy.photomusic.ui.theme.AppSurface
import com.buffy.photomusic.ui.theme.AppSurfaceHigh
import com.buffy.photomusic.ui.theme.AppText
import com.buffy.photomusic.viewmodel.EditorViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun EditorRoute(
    viewModel: EditorViewModel,
    state: EditorState,
    exportState: ExportUiState,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val player = remember {
        ExoPlayer.Builder(context)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true,
            )
            .build()
            .apply {
                setHandleAudioBecomingNoisy(true)
                repeatMode = Player.REPEAT_MODE_OFF
            }
    }

    var isPlaying by remember { mutableStateOf(false) }
    var playheadMs by remember { mutableLongStateOf(0L) }
    var thumbnails by remember { mutableStateOf<List<ImageBitmap?>>(emptyList()) }

    DisposableEffect(player) {
        onDispose { player.release() }
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                isPlaying = false
                toast(context, "Bu video önizlenemedi, yine de düzenleyip kaydedebilirsin.")
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    DisposableEffect(lifecycleOwner, player) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) player.pause()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(state.info.uri) {
        player.setMediaItem(MediaItem.fromUri(state.info.uri))
        player.prepare()
        player.seekTo(state.startMs)
    }
    LaunchedEffect(state.info.uri, state.info.durationMs) {
        thumbnails = loadTimelineThumbnails(context, state.info.uri, state.info.durationMs, 10)
    }
    LaunchedEffect(state.startMs) {
        if (!player.isPlaying) player.seekTo(state.startMs)
    }
    LaunchedEffect(player, state.startMs, state.endMs) {
        while (isActive) {
            val pos = player.currentPosition.coerceAtLeast(0L)
            playheadMs = pos
            if (player.playWhenReady && (pos >= state.endMs || pos < state.startMs - 150L)) {
                // Preview loops inside the selected range so the cut can be judged.
                player.seekTo(state.startMs)
            }
            delay(55L)
        }
    }

    val running = exportState is ExportUiState.Running
    LaunchedEffect(running) {
        if (running) player.pause()
    }

    // Android 8–9 need a runtime storage permission for Movies/PhotoMusic.
    // Android 10+ saves through MediaStore without any permission.
    val legacyPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.save()
        } else {
            toast(context, "Galeriye kaydetmek için depolama izni gerekli.")
        }
    }
    fun requestSave() {
        player.pause()
        val needsPermission = Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            legacyPermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            viewModel.save()
        }
    }

    val hasAudio = state.info.hasAudio
    val effectiveMuted = !hasAudio || state.previewMuted || state.audioMode == AudioMode.MUTED ||
        (state.audioMode == AudioMode.CUSTOM && state.customVolume <= 0.001f)
    val previewVolume = when {
        effectiveMuted -> 0f
        state.audioMode == AudioMode.ORIGINAL -> 1f
        else -> state.customVolume.coerceIn(0f, 1f)
    }
    LaunchedEffect(previewVolume) { player.volume = previewVolume }

    fun togglePlayback() {
        if (player.isPlaying) {
            player.pause()
        } else {
            val pos = player.currentPosition
            if (pos < state.startMs - 100L || pos >= state.endMs - 35L) player.seekTo(state.startMs)
            player.play()
        }
    }

    fun toggleMute() {
        if (!hasAudio) return
        if (effectiveMuted) {
            if (state.previewMuted) viewModel.togglePreviewMute()
            if (state.audioMode == AudioMode.MUTED) viewModel.selectAudioMode(AudioMode.ORIGINAL)
            if (state.audioMode == AudioMode.CUSTOM && state.customVolume <= 0.001f) viewModel.setCustomVolume(1f)
        } else {
            viewModel.togglePreviewMute()
        }
    }

    BackHandler(enabled = true) {
        when {
            state.fullscreen -> viewModel.setFullscreen(false)
            exportState is ExportUiState.Running -> Unit // Cancel from the progress card.
            exportState is ExportUiState.Success || exportState is ExportUiState.Failed -> viewModel.dismissExportResult()
            else -> {
                player.pause()
                viewModel.closeEditor()
            }
        }
    }

    if (state.fullscreen) {
        FullscreenPreview(
            player = player,
            info = state.info,
            crop = state.crop,
            isPlaying = isPlaying,
            muted = effectiveMuted,
            onTogglePlay = { togglePlayback() },
            onToggleMute = { toggleMute() },
            onClose = { viewModel.setFullscreen(false) },
        )
    } else {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(AppBackground)
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            EditorTopBar(
                fileName = state.info.displayName,
                onBack = {
                    player.pause()
                    viewModel.closeEditor()
                },
            )

            // ---- Preview stage -------------------------------------------------------------
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(Brush.verticalGradient(listOf(Color(0xFF04050B), Color(0xFF0A0D17)))),
            ) {
                InlinePreview(
                    player = player,
                    info = state.info,
                    crop = state.crop,
                    cropEnabled = state.tool == EditorTool.CROP && !running,
                    onCropGesture = viewModel::onCropGesture,
                    onFreeRectChange = viewModel::updateFreeRect,
                    modifier = Modifier.fillMaxSize(),
                )

                if (!isPlaying && state.tool != EditorTool.CROP && !running) {
                    CircleIconButton(
                        icon = Icons.Rounded.PlayArrow,
                        contentDescription = "Oynat",
                        onClick = { togglePlayback() },
                        size = 66.dp,
                        background = Color.Transparent,
                        tint = Color.White,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .background(AppBrandBrush, CircleShape),
                    )
                }

                // Bottom preview controls: play/pause, sound, full screen.
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.Black.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 12.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircleIconButton(
                            icon = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Duraklat" else "Oynat",
                            onClick = { togglePlayback() },
                            size = 42.dp,
                            background = Color.Transparent,
                            tint = Color.White,
                            enabled = !running,
                        )
                        CircleIconButton(
                            icon = if (effectiveMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                            contentDescription = if (effectiveMuted) "Sesi aç" else "Sesi kapat",
                            onClick = { toggleMute() },
                            size = 42.dp,
                            background = Color.Transparent,
                            tint = Color.White,
                            enabled = hasAudio && !running,
                        )
                        CircleIconButton(
                            icon = Icons.Rounded.Fullscreen,
                            contentDescription = "Tam ekran",
                            onClick = { viewModel.setFullscreen(true) },
                            size = 42.dp,
                            background = Color.Transparent,
                            tint = Color.White,
                            enabled = !running,
                        )
                    }
                }
            }

            // ---- Tool tabs -----------------------------------------------------------------
            ToolTabRow(
                selected = state.tool,
                enabled = !running,
                onSelect = viewModel::selectTool,
            )

            // ---- Active tool panel ---------------------------------------------------------
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(206.dp),
            ) {
                ToolPanel(
                    state = state,
                    startMs = state.startMs,
                    endMs = state.endMs,
                    playheadMs = playheadMs,
                    thumbnails = thumbnails,
                    onScrubStart = {
                        player.pause()
                        player.seekTo(state.startMs)
                    },
                    onStartChange = { ms ->
                        player.pause()
                        viewModel.setTrimStart(ms)
                    },
                    onEndChange = { ms ->
                        player.pause()
                        viewModel.setTrimEnd(ms)
                    },
                    onAdjustStart = { delta ->
                        player.pause()
                        viewModel.adjustStart(delta)
                    },
                    onAdjustEnd = { delta ->
                        player.pause()
                        viewModel.adjustEnd(delta)
                    },
                    onAspectSelected = viewModel::selectAspect,
                    onResetCrop = viewModel::resetCrop,
                    onSizeSelected = viewModel::selectSize,
                    onModeSelected = viewModel::selectAudioMode,
                    onVolumeChange = viewModel::setCustomVolume,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // ---- Single save button --------------------------------------------------------
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                GradientButton(
                    text = "KAYDET",
                    icon = Icons.Rounded.Save,
                    onClick = { requestSave() },
                    enabled = !running,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (exportState !is ExportUiState.Idle) {
        ExportOverlay(
            state = state,
            exportState = exportState,
            onCancel = viewModel::cancelExport,
            onDismiss = viewModel::dismissExportResult,
            onRetry = viewModel::retrySave,
        )
    }
}

@Composable
private fun EditorTopBar(fileName: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .padding(start = 6.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(44.dp)) {
            Icon(Icons.Rounded.ArrowBack, contentDescription = "Geri", tint = AppText)
        }
        Spacer(Modifier.width(2.dp))
        Column(Modifier.weight(1f)) {
            Text("Düzenle", style = MaterialTheme.typography.titleLarge, color = AppText, maxLines = 1)
            Text(
                fileName,
                style = MaterialTheme.typography.labelSmall,
                color = AppMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        InfoPill(
            text = "Otomatik kalite",
            icon = Icons.Rounded.AutoAwesome,
            tint = AccentBlue,
        )
    }
}

@Composable
private fun ToolTabRow(
    selected: EditorTool,
    enabled: Boolean,
    onSelect: (EditorTool) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        EditorTool.entries.forEach { tool ->
            val active = tool == selected
            val icon = when (tool) {
                EditorTool.TRIM -> Icons.Rounded.ContentCut
                EditorTool.CROP -> Icons.Rounded.Crop
                EditorTool.RESIZE -> Icons.Rounded.Hd
                EditorTool.AUDIO -> Icons.Rounded.MusicNote
            }
            val contentColor by animateColorAsState(
                if (active) Color(0xFFDCE6FF) else AppMuted,
                label = "toolColor",
            )
            Surface(
                onClick = { if (enabled) onSelect(tool) },
                enabled = enabled,
                shape = RoundedCornerShape(15.dp),
                color = if (active) AccentBlue.copy(alpha = 0.16f) else Color.Transparent,
                contentColor = contentColor,
                border = if (active) BorderStroke(1.dp, AccentBlue.copy(alpha = 0.75f)) else null,
                modifier = Modifier.weight(1f).height(54.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(icon, contentDescription = null, modifier = Modifier.size(21.dp))
                    Spacer(Modifier.height(2.dp))
                    Text(
                        tool.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Export overlay: progress, success and error states
// ---------------------------------------------------------------------------------------------

@Composable
private fun ExportOverlay(
    state: EditorState,
    exportState: ExportUiState,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
) {
    val context = LocalContext.current
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.78f))
            .clickable(interactionSource = interaction, indication = null, onClick = {})
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = AppSurface,
            border = BorderStroke(1.dp, AppStroke),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 640.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                when (exportState) {
                    is ExportUiState.Running -> RunningContent(exportState, onCancel)
                    is ExportUiState.Success -> SuccessContent(exportState, context, onDismiss)
                    is ExportUiState.Failed -> FailedContent(exportState.message, onRetry, onDismiss)
                    ExportUiState.Idle -> Unit
                }
            }
        }
    }
}

@Composable
private fun RunningContent(state: ExportUiState.Running, onCancel: () -> Unit) {
    val percent = (state.progress * 100f).roundToInt().coerceIn(0, 99)
    Box(contentAlignment = Alignment.Center) {
        CircularProgressIndicator(
            progress = { state.progress.coerceIn(0f, 1f) },
            modifier = Modifier.size(84.dp),
            color = AccentBlue,
            trackColor = AppSurfaceHigh,
            strokeWidth = 7.dp,
        )
        Text(
            "$percent%",
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = AppText,
        )
    }
    Spacer(Modifier.height(18.dp))
    Text("Videon hazırlanıyor", style = MaterialTheme.typography.titleLarge, color = AppText)
    Spacer(Modifier.height(5.dp))
    Text(
        state.message,
        style = MaterialTheme.typography.bodyMedium,
        color = AppMuted,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(16.dp))
    LinearProgressIndicator(
        progress = { state.progress.coerceIn(0f, 1f) },
        modifier = Modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(50)),
        color = AccentBlue,
        trackColor = AppSurfaceHigh,
    )
    Spacer(Modifier.height(10.dp))
    Text(
        when {
            state.message.startsWith("Galeriye") -> "Galeriye kaydediliyor…"
            state.message.startsWith("İptal") -> "İşlem iptal ediliyor…"
            state.etaSeconds == null -> "Tahmini kalan süre hesaplanıyor…"
            else -> "Tahmini kalan süre: ${formatEta(state.etaSeconds)}"
        },
        style = MaterialTheme.typography.labelMedium,
        color = AppMuted,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(20.dp))
    SecondaryButton(
        text = "İptal Et",
        icon = Icons.Rounded.Close,
        onClick = onCancel,
        enabled = !state.message.startsWith("İptal") && !state.message.startsWith("Galeriye"),
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
    Text(
        "İşlem sırasında uygulamada kalmalısın. Orijinal videona dokunulmaz.",
        style = MaterialTheme.typography.labelSmall,
        color = AppMuted.copy(alpha = 0.85f),
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun SuccessContent(state: ExportUiState.Success, context: Context, onDismiss: () -> Unit) {
    val video = state.video
    val plan = state.plan
    Box(
        modifier = Modifier
            .size(72.dp)
            .clip(CircleShape)
            .background(Color(0xFF1A3A2D)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = AppSuccess, modifier = Modifier.size(46.dp))
    }
    Spacer(Modifier.height(14.dp))
    Text("Video kaydedildi", style = MaterialTheme.typography.headlineMedium, color = AppText, textAlign = TextAlign.Center)
    Spacer(Modifier.height(5.dp))
    Text(
        "Movies/PhotoMusic klasörüne eklendi ve galerine kaydedildi.",
        style = MaterialTheme.typography.bodyMedium,
        color = AppMuted,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(16.dp))

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = AppSurfaceHigh,
        border = BorderStroke(1.dp, AppStroke.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                video.displayName,
                style = MaterialTheme.typography.titleSmall,
                color = AppText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${video.width}×${video.height}",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFFDCE6FF),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "${ExportPlanner.formatTime(video.durationMs)}  •  ${ExportPlanner.formatBytes(video.sizeBytes)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = AppMuted,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (video.usedStreamCopy) Icons.Rounded.AutoAwesome else Icons.Rounded.Hd,
                    contentDescription = null,
                    tint = AppSuccess,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    when {
                        video.usedStreamCopy -> "Akıllı kesim: orijinal görüntü ve ses akışları korundu."
                        plan.trimOptimization -> "Akıllı kesim: yalnızca gerekli bölüm yeniden kodlandı."
                        else -> "H.264 • ${plan.fpsLabel} fps • kaynak kalitesi korundu."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = AppSuccess,
                )
            }
        }
    }

    Spacer(Modifier.height(16.dp))
    GradientButton(
        text = "Videoyu Aç",
        icon = Icons.Rounded.PlayArrow,
        onClick = { openVideoExternally(context, video.uri) },
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(9.dp))
    SecondaryButton(
        text = "Paylaş",
        icon = Icons.Rounded.Share,
        onClick = { shareVideo(context, video.uri) },
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(9.dp))
    SecondaryButton(
        text = "Galeride Görüntüle",
        icon = Icons.Rounded.PhotoLibrary,
        onClick = { openInGallery(context, video.uri) },
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(8.dp))
    TextButton(onClick = onDismiss) {
        Text("Kapat", style = MaterialTheme.typography.labelLarge, color = AppMuted)
    }
}

@Composable
private fun FailedContent(message: String, onRetry: () -> Unit, onDismiss: () -> Unit) {
    Box(
        modifier = Modifier
            .size(68.dp)
            .clip(CircleShape)
            .background(AppError.copy(alpha = 0.15f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = AppError, modifier = Modifier.size(38.dp))
    }
    Spacer(Modifier.height(14.dp))
    Text("Kaydedilemedi", style = MaterialTheme.typography.headlineMedium, color = AppText, textAlign = TextAlign.Center)
    Spacer(Modifier.height(6.dp))
    Text(
        message,
        style = MaterialTheme.typography.bodyMedium,
        color = AppMuted,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(18.dp))
    GradientButton(
        text = "Tekrar Dene",
        icon = Icons.Rounded.RestartAlt,
        onClick = onRetry,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(9.dp))
    SecondaryButton(
        text = "Vazgeç",
        icon = Icons.Rounded.Close,
        onClick = onDismiss,
        modifier = Modifier.fillMaxWidth(),
    )
}

private fun formatEta(seconds: Long): String {
    val s = seconds.coerceAtLeast(0L)
    return if (s >= 60L) {
        String.format(Locale.US, "%d dk %02d sn", s / 60L, s % 60L)
    } else {
        "$s sn"
    }
}
