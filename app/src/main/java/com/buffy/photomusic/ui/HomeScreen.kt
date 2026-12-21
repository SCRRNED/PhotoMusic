package com.buffy.photomusic.ui

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import com.buffy.photomusic.media.ExportPlanner
import com.buffy.photomusic.model.RecentItem
import com.buffy.photomusic.ui.theme.AccentBlue
import com.buffy.photomusic.ui.theme.AppBackground
import com.buffy.photomusic.ui.theme.AppBrandBrush
import com.buffy.photomusic.ui.theme.AppCardBrush
import com.buffy.photomusic.ui.theme.AppMuted
import com.buffy.photomusic.ui.theme.AppStroke
import com.buffy.photomusic.ui.theme.AppSuccess
import com.buffy.photomusic.ui.theme.AppSurface
import com.buffy.photomusic.ui.theme.AppSurfaceHigh
import com.buffy.photomusic.ui.theme.AppText
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(
    recents: List<RecentItem>,
    onPickVideo: () -> Unit,
    onOpenRecent: (RecentItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showHeader by remember { mutableStateOf(false) }
    var showPick by remember { mutableStateOf(false) }
    var showRecents by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        showHeader = true
        delay(70)
        showPick = true
        delay(70)
        showRecents = true
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(AppBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "header") {
                AnimatedVisibility(
                    visible = showHeader,
                    enter = fadeIn(tween(350)) + slideInVertically(tween(350)) { -it / 4 },
                ) {
                    HomeHeader()
                }
            }
            item(key = "pick") {
                AnimatedVisibility(
                    visible = showPick,
                    enter = fadeIn(tween(400)) + slideInVertically(tween(400)) { it / 5 },
                ) {
                    PickVideoCard(onClick = onPickVideo)
                }
            }
            item(key = "recents-title") {
                AnimatedVisibility(visible = showRecents, enter = fadeIn(tween(350))) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp, start = 2.dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Recent Videos", style = MaterialTheme.typography.titleLarge, color = AppText)
                        if (recents.isNotEmpty()) {
                            InfoPill(text = "${recents.size} video")
                        }
                    }
                }
            }
            if (recents.isEmpty()) {
                item(key = "empty") {
                    AnimatedVisibility(
                        visible = showRecents,
                        enter = fadeIn(tween(350)) + slideInVertically(tween(350)) { it / 8 },
                    ) {
                        EmptyRecents()
                    }
                }
            } else {
                items(recents, key = { it.uri }) { item ->
                    AnimatedVisibility(
                        visible = showRecents,
                        enter = fadeIn(tween(300)) + slideInVertically(tween(300)) { it / 8 },
                    ) {
                        RecentCard(item = item, onClick = { onOpenRecent(item) })
                    }
                }
            }
            item(key = "privacy") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = AppMuted.copy(alpha = 0.7f), modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "All processing stays on your device. No internet needed.",
                        style = MaterialTheme.typography.labelSmall,
                        color = AppMuted.copy(alpha = 0.75f),
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeHeader() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(AppBrandBrush),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.Movie,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(27.dp),
            )
        }
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "Minimal Editor",
                style = MaterialTheme.typography.headlineMedium,
                color = AppText,
                maxLines = 1,
            )
            Text(
                "Less effort. Full quality.",
                style = MaterialTheme.typography.bodyMedium,
                color = AppMuted,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun PickVideoCard(onClick: () -> Unit) {
    val shape = RoundedCornerShape(26.dp)
    Surface(
        onClick = onClick,
        shape = shape,
        color = Color.Transparent,
        border = BorderStroke(1.dp, Color(0xFF2D3D6C)),
        modifier = Modifier
            .fillMaxWidth()
            .background(AppCardBrush, shape),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // Soft decorative glow; purely visual and kept out of the way.
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 0.dp, end = 0.dp)
                    .size(150.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(AccentBlue.copy(alpha = 0.22f), Color.Transparent)
                        )
                    )
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 22.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = AccentBlue.copy(alpha = 0.18f),
                    ) {
                        Text(
                            "NEW EDIT",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp,
                            ),
                            color = Color(0xFFB9CCFF),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Select Video",
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold, fontSize = 27.sp),
                        color = Color.White,
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        "Pick a video from your gallery. Quality is handled automatically.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFB7C3E0),
                    )
                }
                Spacer(Modifier.width(14.dp))
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(AppBrandBrush),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Add,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(30.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyRecents() {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = AppSurface,
        border = BorderStroke(1.dp, AppStroke),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(AppSurfaceHigh),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.History, contentDescription = null, tint = AppMuted, modifier = Modifier.size(28.dp))
            }
            Spacer(Modifier.height(14.dp))
            Text("No edited videos yet", style = MaterialTheme.typography.titleMedium, color = AppText)
            Spacer(Modifier.height(5.dp))
            Text(
                "Your first edited video will appear here.",
                style = MaterialTheme.typography.bodyMedium,
                color = AppMuted,
            )
        }
    }
}

@Composable
private fun RecentCard(item: RecentItem, onClick: () -> Unit) {
    val context = LocalContext.current
    var thumbnail by remember(item.uri) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(item.uri) {
        thumbnail = loadSingleThumbnail(context, Uri.parse(item.uri))
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = AppSurface,
        border = BorderStroke(1.dp, AppStroke.copy(alpha = 0.85f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(width = 104.dp, height = 70.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF1D2740), Color(0xFF121622)))),
                contentAlignment = Alignment.Center,
            ) {
                val frame = thumbnail
                if (frame != null) {
                    Image(
                        bitmap = frame,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(Icons.Rounded.Movie, contentDescription = null, tint = AppMuted.copy(alpha = 0.6f), modifier = Modifier.size(26.dp))
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    item.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = AppText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    buildString {
                        append(formatSavedAt(item.savedAt))
                        append("  •  ")
                        append(ExportPlanner.formatTime(item.durationMs))
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = AppMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${item.width}×${item.height}",
                        style = MaterialTheme.typography.labelSmall,
                        color = AppMuted,
                    )
                    if (item.streamCopy) {
                        Spacer(Modifier.width(7.dp))
                        InfoPill(
                            text = "Akıllı kesim",
                            icon = Icons.Rounded.FlashOn,
                            tint = AppSuccess,
                            modifier = Modifier,
                        )
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(AppSurfaceHigh),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Videoyu aç", tint = AppText, modifier = Modifier.size(20.dp))
            }
        }
    }
}
