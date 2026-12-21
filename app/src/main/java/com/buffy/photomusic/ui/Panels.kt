package com.buffy.photomusic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Hd
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.buffy.photomusic.media.ExportPlanner
import com.buffy.photomusic.model.AspectOption
import com.buffy.photomusic.model.AudioMode
import com.buffy.photomusic.model.CropState
import com.buffy.photomusic.model.EditorState
import com.buffy.photomusic.model.EditorTool
import com.buffy.photomusic.model.SizeOption
import com.buffy.photomusic.model.VideoInfo
import com.buffy.photomusic.ui.theme.AccentBlue
import com.buffy.photomusic.ui.theme.AccentViolet
import com.buffy.photomusic.ui.theme.AppMuted
import com.buffy.photomusic.ui.theme.AppStroke
import com.buffy.photomusic.ui.theme.AppSurface
import com.buffy.photomusic.ui.theme.AppSurfaceHigh
import com.buffy.photomusic.ui.theme.AppText
import kotlin.math.roundToInt

@Composable
fun ToolPanel(
    state: EditorState,
    startMs: Long,
    endMs: Long,
    playheadMs: Long,
    thumbnails: List<ImageBitmap?>,
    onScrubStart: () -> Unit,
    onStartChange: (Long) -> Unit,
    onEndChange: (Long) -> Unit,
    onAdjustStart: (Long) -> Unit,
    onAdjustEnd: (Long) -> Unit,
    onAspectSelected: (AspectOption) -> Unit,
    onResetCrop: () -> Unit,
    onSizeSelected: (SizeOption) -> Unit,
    onModeSelected: (AudioMode) -> Unit,
    onVolumeChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        when (state.tool) {
            EditorTool.TRIM -> TrimPanel(
                info = state.info,
                startMs = startMs,
                endMs = endMs,
                playheadMs = playheadMs,
                thumbnails = thumbnails,
                onScrubStart = onScrubStart,
                onStartChange = onStartChange,
                onEndChange = onEndChange,
                onAdjustStart = onAdjustStart,
                onAdjustEnd = onAdjustEnd,
            )
            EditorTool.CROP -> CropPanel(
                info = state.info,
                crop = state.crop,
                onAspectSelected = onAspectSelected,
                onResetCrop = onResetCrop,
            )
            EditorTool.RESIZE -> ResizePanel(
                state = state,
                onSizeSelected = onSizeSelected,
            )
            EditorTool.AUDIO -> AudioPanel(
                hasAudio = state.info.hasAudio,
                audioMode = state.audioMode,
                customVolume = state.customVolume,
                onModeSelected = onModeSelected,
                onVolumeChange = onVolumeChange,
            )
        }
    }
}

@Composable
private fun TrimPanel(
    info: VideoInfo,
    startMs: Long,
    endMs: Long,
    playheadMs: Long,
    thumbnails: List<ImageBitmap?>,
    onScrubStart: () -> Unit,
    onStartChange: (Long) -> Unit,
    onEndChange: (Long) -> Unit,
    onAdjustStart: (Long) -> Unit,
    onAdjustEnd: (Long) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        TrimTimeline(
            uri = info.uri.toString(),
            durationMs = info.durationMs,
            startMs = startMs,
            endMs = endMs,
            playheadMs = playheadMs,
            thumbnails = thumbnails,
            onScrubStart = onScrubStart,
            onStartChange = onStartChange,
            onEndChange = onEndChange,
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                ExportPlanner.formatTime(startMs),
                style = MaterialTheme.typography.labelMedium,
                color = AppText,
            )
            Spacer(Modifier.weight(1f))
            Text(
                "Seçilen süre  ${ExportPlanner.formatTime((endMs - startMs).coerceAtLeast(0L))}",
                style = MaterialTheme.typography.labelSmall,
                color = AppMuted,
            )
            Spacer(Modifier.weight(1f))
            Text(
                ExportPlanner.formatTime(endMs),
                style = MaterialTheme.typography.labelMedium,
                color = AppText,
            )
        }
        TimeStepper(
            label = "Başlangıç",
            color = AccentBlue,
            onMinus = { onAdjustStart(-1000L) },
            onPlus = { onAdjustStart(1000L) },
        )
        TimeStepper(
            label = "Bitiş",
            color = AccentViolet,
            onMinus = { onAdjustEnd(-1000L) },
            onPlus = { onAdjustEnd(1000L) },
        )
    }
}

@Composable
private fun TimeStepper(
    label: String,
    color: Color,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(
                modifier = Modifier
                    .size(7.dp)
                    .background(color, CircleShape)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "$label  ±1 sn",
                style = MaterialTheme.typography.labelMedium,
                color = AppMuted,
                maxLines = 1,
            )
        }
        StepButton(icon = Icons.Rounded.Remove, description = "$label 1 saniye geri", onClick = onMinus)
        Spacer(Modifier.width(10.dp))
        StepButton(icon = Icons.Rounded.Add, description = "$label 1 saniye ileri", onClick = onPlus)
    }
}

@Composable
private fun StepButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
) {
    CircleIconButton(
        icon = icon,
        contentDescription = description,
        onClick = onClick,
        size = 36.dp,
        background = AppSurfaceHigh,
        tint = AppText,
    )
}

@Composable
private fun CropPanel(
    info: VideoInfo,
    crop: CropState,
    onAspectSelected: (AspectOption) -> Unit,
    onResetCrop: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PanelHeader(
            title = "Kadraj ve kırpma",
            subtitle = if (crop.aspect == AspectOption.FREE) {
                "Serbest oran"
            } else if (crop.zoom > 1.02f) {
                "Yakınlaştırma %${(crop.zoom * 100).roundToInt()}"
            } else {
                "Oranı seç, parmaklarınla ayarla"
            },
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AspectOption.entries.forEach { option ->
                AppChip(
                    label = option.label,
                    selected = crop.aspect == option,
                    onClick = { onAspectSelected(option) },
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = AccentBlue,
                modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(7.dp))
            Text(
                when (crop.aspect) {
                    AspectOption.FREE -> "Köşeleri sürükleyerek alanı boyutlandır. İçeriden sürükleyerek taşı."
                    AspectOption.ORIGINAL -> "İki parmakla yakınlaştır, sürükleyerek kadrajı kaydır."
                    else -> "Oran hazır. İki parmakla yakınlaştır, sürükleyerek kaydır."
                },
                style = MaterialTheme.typography.bodySmall,
                color = AppMuted,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onResetCrop,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
            ) {
                Icon(Icons.Rounded.RestartAlt, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Sıfırla", style = MaterialTheme.typography.labelMedium, color = AccentBlue)
            }
        }
    }
}

@Composable
private fun ResizePanel(
    state: EditorState,
    onSizeSelected: (SizeOption) -> Unit,
) {
    val plan = ExportPlanner.plan(state)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PanelHeader(
            title = "Çözünürlük",
            subtitle = if (state.sizeOption == SizeOption.AUTO) "Otomatik kalite" else "Elle seçildi",
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SizeOption.entries.forEach { option ->
                AppChip(
                    label = option.label,
                    selected = state.sizeOption == option,
                    onClick = { onSizeSelected(option) },
                    icon = if (option == SizeOption.AUTO) Icons.Rounded.AutoAwesome else Icons.Rounded.Hd,
                )
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
        ) {
            Text(
                "Çıktı: ${plan.targetLabel}  •  ${plan.fpsLabel} fps  •  H.264",
                style = MaterialTheme.typography.titleSmall,
                color = AppText,
                maxLines = 1,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                if (state.sizeOption == SizeOption.AUTO) {
                    "Kaynak çözünürlüğü ve FPS korunur. Gereksiz yükseltme veya sıkıştırma yapılmaz."
                } else {
                    "Çıktı seçtiğin çözünürlükte oluşturulur. FPS ve kalite ayarları otomatik belirlenir."
                },
                style = MaterialTheme.typography.bodySmall,
                color = AppMuted,
                maxLines = 2,
            )
        }
    }
}

@Composable
private fun AudioPanel(
    hasAudio: Boolean,
    audioMode: AudioMode,
    customVolume: Float,
    onModeSelected: (AudioMode) -> Unit,
    onVolumeChange: (Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PanelHeader(
            title = "Ses",
            subtitle = when {
                !hasAudio -> "Bu videoda ses yok"
                audioMode == AudioMode.ORIGINAL -> "Orijinal ses korunuyor"
                audioMode == AudioMode.MUTED -> "Ses kapatıldı"
                else -> "Özel seviye %${(customVolume * 100).roundToInt()}"
            },
        )
        if (!hasAudio) {
            Text(
                "Kaynak videoda ses akışı bulunmuyor. Dışa aktarma sessiz olacak.",
                style = MaterialTheme.typography.bodySmall,
                color = AppMuted,
            )
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppChip(
                    label = "Orijinal ses",
                    selected = audioMode == AudioMode.ORIGINAL,
                    onClick = { onModeSelected(AudioMode.ORIGINAL) },
                    icon = Icons.Rounded.VolumeUp,
                )
                AppChip(
                    label = "Sessiz",
                    selected = audioMode == AudioMode.MUTED,
                    onClick = { onModeSelected(AudioMode.MUTED) },
                    icon = Icons.Rounded.VolumeOff,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val sliderValue = when (audioMode) {
                    AudioMode.ORIGINAL -> 1f
                    AudioMode.MUTED -> 0f
                    AudioMode.CUSTOM -> customVolume
                }
                val muted = audioMode == AudioMode.MUTED
                Slider(
                    value = sliderValue,
                    onValueChange = { onVolumeChange(it) },
                    enabled = !muted,
                    valueRange = 0f..2f,
                    steps = 19,
                    colors = SliderDefaults.colors(
                        thumbColor = AccentBlue,
                        activeTrackColor = AccentBlue,
                        inactiveTrackColor = AppStroke,
                        disabledThumbColor = AppMuted.copy(alpha = 0.5f),
                        disabledActiveTrackColor = AppStroke,
                        disabledInactiveTrackColor = AppStroke.copy(alpha = 0.5f),
                    ),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    if (muted) "Kapalı" else "%${(sliderValue * 100).roundToInt()}",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (muted) AppMuted else AppText,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(56.dp),
                )
            }
            Text(
                "Sesi kaydırarak %0–%200 arasında ayarla. Orijinal seçiliyken kaynak ses kanalları korunur.",
                style = MaterialTheme.typography.bodySmall,
                color = AppMuted,
                maxLines = 2,
            )
        }
    }
}
