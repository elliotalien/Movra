package com.movra.android.ui

import android.net.Uri
import android.view.TextureView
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
import androidx.compose.runtime.key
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
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import com.movra.android.ui.components.MovraIcon
import kotlinx.coroutines.delay
import java.io.File
import java.util.Locale

/**
 * Plays a downloaded video inside the app with an in-process player.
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
    var controlsVisible by remember(uriString) { mutableStateOf(true) }
    var positionMs by remember(uriString) { mutableStateOf(0L) }
    var durationMs by remember(uriString) { mutableStateOf(0L) }
    var seeking by remember(uriString) { mutableStateOf(false) }
    var videoAspect by remember(uriString) { mutableStateOf<Float?>(null) }

    val player = remember(videoUri) {
        ExoPlayer.Builder(context).build().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true,
            )
        }
    }

    DisposableEffect(player, videoUri) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_READY -> {
                        prepared = true
                        playing = player.playWhenReady
                        val duration = player.duration
                        if (duration != C.TIME_UNSET && duration > 0) durationMs = duration
                        val size = player.videoSize
                        if (size.width > 0 && size.height > 0) {
                            videoAspect = size.width.toFloat() / size.height
                        }
                    }
                    Player.STATE_ENDED -> {
                        playing = false
                        finished = true
                        controlsVisible = true
                    }
                    else -> Unit
                }
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (prepared && !finished) playing = playWhenReady
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoAspect = videoSize.width.toFloat() / videoSize.height
                }
            }

            override fun onPlayerError(playbackError: PlaybackException) {
                error = "This video cannot be played on this device."
                playing = false
            }
        }
        player.addListener(listener)
        player.setMediaItem(MediaItem.fromUri(videoUri))
        player.prepare()
        player.playWhenReady = true
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    // Poll playback position while the dialog is open.
    LaunchedEffect(player, prepared, error) {
        while (true) {
            if (prepared && error == null) {
                val duration = player.duration
                if (duration != C.TIME_UNSET && duration > 0) durationMs = duration
                if (!seeking) {
                    positionMs = player.currentPosition.coerceAtLeast(0)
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
        if (finished) {
            player.seekTo(0)
            player.play()
            positionMs = 0L
            finished = false
            playing = true
            controlsVisible = true
            return
        }
        if (player.isPlaying) {
            player.pause()
            playing = false
        } else {
            player.play()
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
            key(videoUri) {
                AndroidView(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .systemBarsPadding()
                        .then(if (aspect != null) Modifier.aspectRatio(aspect) else Modifier.fillMaxSize()),
                    factory = { ctx ->
                        TextureView(ctx).apply {
                            isOpaque = true
                            keepScreenOn = true
                            player.setVideoTextureView(this)
                        }
                    },
                    onRelease = { view ->
                        runCatching { player.clearVideoTextureView(view) }
                    },
                )
            }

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
                            if (durationMs > 0) {
                                player.seekTo(positionMs)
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
