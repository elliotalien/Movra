package com.movra.android.ui

import android.net.Uri
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import kotlinx.coroutines.delay
import java.io.File
import java.util.Locale

/**
 * Plays a downloaded video inside the app with the platform player.
 * Tap the video to show or hide the controls. Controls auto-hide while playing.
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
    var controlsVisible by remember(uriString) { mutableStateOf(true) }
    var positionMs by remember(uriString) { mutableStateOf(0L) }
    var durationMs by remember(uriString) { mutableStateOf(0L) }
    var seeking by remember(uriString) { mutableStateOf(false) }
    var videoAspect by remember(uriString) { mutableStateOf<Float?>(null) }

    // Poll playback position while the dialog is open.
    LaunchedEffect(videoView, prepared, error) {
        val view = videoView ?: return@LaunchedEffect
        while (true) {
            if (prepared && error == null) {
                val duration = view.duration
                if (duration > 0) durationMs = duration.toLong()
                if (!seeking) {
                    positionMs = view.currentPosition.coerceAtLeast(0).toLong()
                }
            }
            delay(250)
        }
    }

    // Hide the controls after a short time while the video plays.
    LaunchedEffect(controlsVisible, playing, prepared) {
        if (controlsVisible && playing && prepared) {
            delay(3000)
            controlsVisible = false
        }
    }

    fun togglePlayPause() {
        val view = videoView ?: return
        if (finished) {
            view.seekTo(0)
            view.start()
            positionMs = 0L
            finished = false
            playing = true
            return
        }
        if (view.isPlaying) {
            view.pause()
            playing = false
        } else {
            view.start()
            playing = true
        }
        controlsVisible = true
    }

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
            // Letterbox the video at its own aspect ratio (rotation already
            // applied by the platform) so it is never cropped or stretched.
            val aspect = videoAspect
            AndroidView(
                modifier = Modifier
                    .align(Alignment.Center)
                    .systemBarsPadding()
                    .then(if (aspect != null) Modifier.aspectRatio(aspect) else Modifier.fillMaxSize()),
                factory = { ctx ->
                    VideoView(ctx).apply {
                        setKeepScreenOn(true)
                        setVideoURI(videoUri)
                        setOnPreparedListener { player ->
                            fun updateAspect(width: Int, height: Int) {
                                if (width > 0 && height > 0) videoAspect = width.toFloat() / height
                            }
                            updateAspect(player.videoWidth, player.videoHeight)
                            player.setOnVideoSizeChangedListener { _, width, height ->
                                updateAspect(width, height)
                            }
                            prepared = true
                            start()
                            playing = true
                            controlsVisible = true
                        }
                        setOnCompletionListener {
                            playing = false
                            finished = true
                            controlsVisible = true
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

            // Tap anywhere on the video to show or hide the controls.
            if (prepared && error == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            controlsVisible = !controlsVisible
                        },
                )
            }

            if (prepared && error == null && (!playing || finished) && (controlsVisible || finished)) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .clickable { togglePlayPause() },
                    contentAlignment = Alignment.Center,
                ) {
                    MovraIcon(
                        icon = MovraIcon.Play,
                        contentDescription = if (finished) "Replay" else "Play",
                        size = 28.dp,
                        tint = Color.White,
                    )
                }
            }

            if (prepared && error == null && controlsVisible) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.55f))
                        .navigationBarsPadding()
                        .padding(start = 8.dp, end = 16.dp, top = 6.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = { togglePlayPause() },
                        modifier = Modifier.size(48.dp),
                    ) {
                        MovraIcon(
                            icon = if (playing && !finished) MovraIcon.Pause else MovraIcon.Play,
                            contentDescription = if (playing && !finished) "Pause" else "Play",
                            tint = Color.White,
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Slider(
                        value = if (durationMs > 0) {
                            (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
                        } else {
                            0f
                        },
                        onValueChange = { fraction ->
                            seeking = true
                            if (durationMs > 0) {
                                positionMs = (fraction * durationMs).toLong()
                            }
                        },
                        onValueChangeFinished = {
                            val view = videoView
                            if (view != null && durationMs > 0) {
                                view.seekTo(positionMs.toInt())
                                if (finished && positionMs < durationMs) {
                                    finished = false
                                }
                            }
                            seeking = false
                        },
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color.White,
                            inactiveTrackColor = Color.White.copy(alpha = 0.3f),
                        ),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${formatTime(positionMs)} / ${formatTime(durationMs)}",
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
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

private fun formatTime(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0) / 1000)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}
