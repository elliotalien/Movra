package com.movra.android.ui

import android.net.Uri
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.movra.android.ui.components.MovraIcon
import java.io.File

/**
 * Plays a downloaded video inside the app with the platform player.
 * Tap the video to pause or resume. Falls back to an external app on error.
 */
@Composable
internal fun VideoPlayerDialog(
    uriString: String,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val videoUri = remember(uriString) {
        if (uriString.startsWith("/")) Uri.fromFile(File(uriString)) else Uri.parse(uriString)
    }
    var error by remember(uriString) { mutableStateOf<String?>(null) }
    var prepared by remember(uriString) { mutableStateOf(false) }
    var playing by remember(uriString) { mutableStateOf(false) }
    var finished by remember(uriString) { mutableStateOf(false) }
    var videoView by remember(uriString) { mutableStateOf<VideoView?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    VideoView(ctx).apply {
                        setKeepScreenOn(true)
                        setVideoURI(videoUri)
                        setOnPreparedListener {
                            prepared = true
                            start()
                            playing = true
                        }
                        setOnCompletionListener {
                            playing = false
                            finished = true
                        }
                        setOnErrorListener { _, _, _ ->
                            error = "This video cannot be played on this device."
                            playing = false
                            true
                        }
                        videoView = this
                    }
                },
                onRelease = { view ->
                    view.stopPlayback()
                    if (videoView === view) videoView = null
                },
            )

            // Tap anywhere on the video to pause or resume.
            if (prepared && error == null && !finished) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            val view = videoView ?: return@clickable
                            if (view.isPlaying) {
                                view.pause()
                                playing = false
                            } else {
                                view.start()
                                playing = true
                            }
                        },
                )
            }

            if (prepared && error == null && !playing && !finished) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .clickable {
                            videoView?.start()
                            playing = true
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    MovraIcon(
                        icon = MovraIcon.Play,
                        contentDescription = "Play",
                        size = 28.dp,
                        tint = Color.White,
                    )
                }
            }

            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(8.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f)),
            ) {
                MovraIcon(
                    icon = MovraIcon.Close,
                    contentDescription = "Close",
                    tint = Color.White,
                )
            }

            error?.let { message ->
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                    )
                    if (uriString.startsWith("content://")) {
                        TextButton(
                            onClick = {
                                if (openSavedMedia(context, uriString, "video/*")) onDismiss()
                            },
                        ) {
                            Text(
                                text = "Open with another app",
                                color = MaterialTheme.colorScheme.inversePrimary,
                            )
                        }
                    }
                }
            }
        }
    }
}
