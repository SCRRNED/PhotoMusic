package com.buffy.photomusic

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import com.buffy.photomusic.media.AudioExtractor
import com.buffy.photomusic.ui.theme.AccentBlue
import com.buffy.photomusic.ui.theme.AppBackground
import com.buffy.photomusic.ui.theme.AppBrandBrush
import com.buffy.photomusic.ui.theme.AppMuted
import com.buffy.photomusic.ui.theme.AppStroke
import com.buffy.photomusic.ui.theme.AppSurface
import com.buffy.photomusic.ui.theme.AppSurfaceHigh
import com.buffy.photomusic.ui.theme.AppText
import com.buffy.photomusic.ui.theme.PhotoMusicTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import androidx.media3.common.MediaItem
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            PhotoMusicTheme {
                AppScreen()
            }
        }
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun AppScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var imageUri by remember { mutableStateOf<Uri?>(null) }
    var audioUri by remember { mutableStateOf<Uri?>(null) }
    var durationMs by remember { mutableStateOf<Long?>(null) }
    var status by remember { mutableStateOf("") }
    var progress by remember { mutableFloatStateOf(0f) }
    var isWorking by remember { mutableStateOf(false) }
    var outputUri by remember { mutableStateOf<Uri?>(null) }
    var visible by remember { mutableStateOf(false) }
    remember { scope.launch { delay(50); visible = true } }

    fun durationOf(uri: Uri): Long? {
        return try {
            val r = MediaMetadataRetriever()
            r.setDataSource(context, uri)
            val d = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
            r.release()
            d
        } catch (_: Exception) { null }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            imageUri = uri
            status = "Photo selected"
            outputUri = null
        }
    }
    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            audioUri = uri
            durationMs = durationOf(uri)
            status = "Music selected"
            outputUri = null
        }
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val (u, d) = AudioExtractor.extract(context, uri)
                withContext(Dispatchers.Main) {
                    if (u != null) {
                        audioUri = u
                        durationMs = d ?: durationOf(u)
                        status = "Audio extracted"
                        outputUri = null
                    } else {
                        status = "Could not extract audio"
                    }
                }
            }
        }
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun generate() {
        val img = imageUri
        val aud = audioUri
        val dur = durationMs
        if (img == null || aud == null || dur == null || dur <= 0) {
            status = "Select a photo and music first"
            return
        }
        isWorking = true
        progress = 0f
        status = "Creating video..."
        outputUri = null
        scope.launch(Dispatchers.Main) {
            try {
                val imageItem = MediaItem.Builder().setUri(img).setImageDurationMs(dur).build()
                val editedImage = EditedMediaItem.Builder(imageItem).setFrameRate(30).build()
                val audioItem = MediaItem.Builder().setUri(aud).build()
                val editedAudio = EditedMediaItem.Builder(audioItem).build()
                val videoSeq = EditedMediaItemSequence(listOf(editedImage))
                val audioSeq = EditedMediaItemSequence(listOf(editedAudio))
                val composition = Composition.Builder(listOf(videoSeq, audioSeq)).build()
                val outFile = File(context.cacheDir, "output_${System.currentTimeMillis()}.mp4")
                val transformer = Transformer.Builder(context)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            scope.launch(Dispatchers.IO) {
                                val saved = saveToMediaStore(context, outFile)
                                withContext(Dispatchers.Main) {
                                    outputUri = saved ?: Uri.fromFile(outFile)
                                    status = "Done"
                                    isWorking = false
                                }
                            }
                        }
                        override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                            status = "Error: ${exportException.message}"
                            isWorking = false
                        }
                    })
                    .build()
                scope.launch {
                    while (isWorking) {
                        val holder = ProgressHolder()
                        transformer.getProgress(holder)
                        progress = (holder.progress / 100f).coerceIn(0f, 1f)
                        delay(300)
                    }
                }
                transformer.start(composition, outFile.absolutePath)
            } catch (e: Exception) {
                status = "Error: ${e.message}"
                isWorking = false
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AnimatedVisibility(visible = visible, enter = fadeIn(tween(300)) + slideInVertically(tween(300)) { -it / 4 }) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(AppBrandBrush),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
                    }
                    Text("Photo Music Video", style = MaterialTheme.typography.titleLarge, color = AppText, textAlign = TextAlign.Center)
                    Text(
                        "Add music to a photo and export a video.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AppMuted,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            AnimatedVisibility(visible = visible, enter = fadeIn(tween(350))) {
                SelectionCard(
                    title = "Photo",
                    subtitle = if (imageUri == null) "Not selected" else "Photo selected",
                    icon = Icons.Rounded.Image,
                    selected = imageUri != null,
                    onClick = { imagePicker.launch("image/*") },
                )
            }

            AnimatedVisibility(visible = visible, enter = fadeIn(tween(400))) {
                SelectionCard(
                    title = "Music",
                    subtitle = if (audioUri == null) "Not selected" else "Audio: ${durationMs ?: 0} ms",
                    icon = Icons.Rounded.MusicNote,
                    selected = audioUri != null,
                    onClick = { audioPicker.launch("audio/*") },
                )
            }

            AnimatedVisibility(visible = visible, enter = fadeIn(tween(450))) {
                OutlinedButton(
                    onClick = { videoPicker.launch("video/*") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(Icons.Rounded.AudioFile, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Extract audio from video")
                }
            }

            AnimatedVisibility(visible = visible, enter = fadeIn(tween(500))) {
                Button(
                    onClick = { generate() },
                    enabled = !isWorking,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(Icons.Rounded.Movie, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Create video", fontWeight = FontWeight.SemiBold)
                }
            }

            if (isWorking) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    Text(status, style = MaterialTheme.typography.bodySmall, color = AppMuted)
                }
            } else if (status.isNotEmpty()) {
                Text(status, style = MaterialTheme.typography.bodySmall, color = AppText, textAlign = TextAlign.Center)
            }

            if (outputUri != null) {
                AnimatedVisibility(visible = true, enter = fadeIn(tween(300)) + slideInVertically(tween(300)) { it / 8 }) {
                    ResultCard(outputUri!!, context)
                }
            }
        }
    }
}

@Composable
private fun SelectionCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = AppSurface,
        border = BorderStroke(1.dp, if (selected) AccentBlue.copy(alpha = 0.6f) else AppStroke),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(if (selected) AccentBlue.copy(alpha = 0.2f) else AppSurfaceHigh),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = if (selected) AccentBlue else AppMuted, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = AppText)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = AppMuted)
            }
            Icon(
                if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.Add,
                contentDescription = null,
                tint = if (selected) AccentBlue else AppMuted,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun ResultCard(uri: Uri, context: Context) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = AppSurfaceHigh),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.VideoLibrary, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Video ready", style = MaterialTheme.typography.titleSmall, color = AppText)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "video/mp4"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(intent, "Share"))
                }) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share")
                }
                OutlinedButton(onClick = {
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, "video/mp4")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(intent)
                }) {
                    Text("Open")
                }
            }
        }
    }
}

private fun saveToMediaStore(context: Context, file: File): Uri? {
    return try {
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, file.name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/PhotoMusic")
        }
        val uri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
        uri?.let {
            context.contentResolver.openOutputStream(it)?.use { os ->
                file.inputStream().copyTo(os)
            }
        }
        uri
    } catch (_: Exception) { null }
}
