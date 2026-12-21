package com.buffy.photomusic

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.lifecycle.viewmodel.compose.viewModel
import com.buffy.photomusic.ui.EditorRoute
import com.buffy.photomusic.ui.HomeScreen
import com.buffy.photomusic.ui.openVideoExternally
import com.buffy.photomusic.ui.theme.AccentBlue
import com.buffy.photomusic.ui.theme.AppBackground
import com.buffy.photomusic.ui.theme.AppMuted
import com.buffy.photomusic.ui.theme.AppStroke
import com.buffy.photomusic.ui.theme.AppSurface
import com.buffy.photomusic.ui.theme.AppSurfaceHigh
import com.buffy.photomusic.ui.theme.AppText
import com.buffy.photomusic.viewmodel.EditorViewModel

@Composable
fun PhotoMusicApp(viewModel: EditorViewModel = viewModel()) {
    val context = LocalContext.current
    val editor by viewModel.editor.collectAsState()
    val recents by viewModel.recents.collectAsState()
    val isInspecting by viewModel.isInspecting.collectAsState()
    val exportState by viewModel.export.collectAsState()
    val snackbarHost = remember { SnackbarHostState() }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        viewModel.onVideoPicked(uri)
    }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { message ->
            snackbarHost.currentSnackbarData?.dismiss()
            snackbarHost.showSnackbar(message)
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(AppBackground)) {
        val currentEditor = editor
        if (currentEditor == null) {
            HomeScreen(
                recents = recents,
                onPickVideo = {
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                },
                onOpenRecent = { item ->
                    openVideoExternally(context, Uri.parse(item.uri), "video/mp4")
                },
            )
        } else {
            EditorRoute(
                viewModel = viewModel,
                state = currentEditor,
                exportState = exportState,
            )
        }

        if (isInspecting) {
            InspectingOverlay()
        }

        SnackbarHost(
            hostState = snackbarHost,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(16.dp),
        ) { data ->
            Snackbar(
                snackbarData = data,
                containerColor = AppSurfaceHigh,
                contentColor = AppText,
                actionColor = AccentBlue,
                shape = RoundedCornerShape(16.dp),
            )
        }
    }
}

@Composable
private fun InspectingOverlay() {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f))
            .clickable(interactionSource = interaction, indication = null, onClick = {}),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = AppSurface,
            border = androidx.compose.foundation.BorderStroke(1.dp, AppStroke),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 36.dp),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                CircularProgressIndicator(
                    color = AccentBlue,
                    trackColor = AppSurfaceHigh,
                    strokeWidth = 4.dp,
                    modifier = Modifier.size(42.dp),
                )
                Spacer(Modifier.size(16.dp))
                Text("Preparing video", style = MaterialTheme.typography.titleMedium, color = AppText)
                Spacer(Modifier.size(5.dp))
                Text(
                    "Resolution, FPS and audio details are read automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AppMuted,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
