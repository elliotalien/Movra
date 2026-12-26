package com.movra.android.ui

import android.net.Uri
import android.view.HapticFeedbackConstants
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.movra.android.data.formatPlaybackSpeed
import com.movra.android.domain.MediaRequest
import com.movra.android.domain.MediaRuntime
import com.movra.android.domain.SaveKind
import com.movra.android.ui.components.MovraIcon
import com.movra.android.ui.components.MovraSpinner
import kotlinx.coroutines.delay
import java.io.File
import java.util.Locale

/**
 * Full-screen player. Saved files play locally; everything else streams from
 * TDLib through a bounded-range DataSource (no complete-file download).
 * Tap the video to show or hide the controls.
 */
@OptIn(UnstableApi::class)
@Composable
internal fun VideoPlayerScreen(
    request: MediaRequest,
    playbackSpeed: Float = 1.0f,
    onPlaybackSpeedChange: (Float) -> Unit = {},
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var error by remember(request) { mutableStateOf<String?>(null) }
    var prepared by remember(request) { mutableStateOf(false) }
    var playing by remember(request) { mutableStateOf(false) }
    var finished by remember(request) { mutableStateOf(false) }
    var controlsVisible by remember(request) { mutableStateOf(true) }
    var positionMs by remember(request) { mutableStateOf(0L) }
    var durationMs by remember(request) { mutableStateOf(0L) }
    var seeking by remember(request) { mutableStateOf(false) }
    var videoAspect by remember(request) { mutableStateOf<Float?>(null) }
    var showLoading by remember(request) { mutableStateOf(false) }
    var buffering by remember(request) { mutableStateOf(true) }
    var retryToken by remember(request) { mutableIntStateOf(0) }
    val cacheKey = remember(request) { request.stableCacheKey("video") }
    val streaming = request.savedUri == null
    rememberVideoCacheLease(cacheKey, streaming)

    val player = remember(request.savedUri, request.fileId, retryToken, cacheKey) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = if (request.loop || request.kind == SaveKind.VIDEO && request.loop) {
                Player.REPEAT_MODE_ONE
            } else {
                Player.REPEAT_MODE_OFF
            }
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true,
            )
            val saved = request.savedUri
            if (!saved.isNullOrBlank()) {
                val uri = if (saved.startsWith("/")) Uri.fromFile(File(saved)) else Uri.parse(saved)
                setMediaItem(MediaItem.fromUri(uri))
            } else {
                val client = MediaRuntime.client
                val cache = MediaRuntime.cache
                if (client != null && cache != null && request.fileId != 0) {
                    val factory = cache.videoDataSourceFactory(
                        client = client,
                        fileId = request.fileId,
                        fallbackSizeBytes = request.sizeBytes,
                        cacheKey = cacheKey,
                    )
                    val mediaSource = ProgressiveMediaSource.Factory(factory)
                        .createMediaSource(
                            MediaItem.Builder()
                                .setUri("td://file/${request.fileId}")
                                .setMimeType(request.mimeType.takeIf { it.isNotBlank() })
                                .build(),
                        )
                    setMediaSource(mediaSource)
                }
            }
            prepare()
            setPlaybackSpeed(playbackSpeed)
            playWhenReady = true
        }
    }

    LaunchedEffect(player, playbackSpeed) {
        player.setPlaybackSpeed(playbackSpeed)
    }

    DisposableEffect(player, request) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> {
                        buffering = true
                    }
                    Player.STATE_READY -> {
                        buffering = false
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
                        buffering = false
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
                error = if (request.savedUri == null) {
                    "Couldn't stream this video. Check your connection."
                } else {
                    "This video cannot be played on this device."
                }
                buffering = false
                playing = false
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    BackHandler(onBack = onDismiss)

    LaunchedEffect(prepared, buffering, error) {
        if ((!prepared || buffering) && error == null) {
            delay(200)
            showLoading = true
        } else {
            showLoading = false
        }
    }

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

    LaunchedEffect(controlsVisible, playing, prepared, seeking) {
        if (controlsVisible && playing && prepared && !seeking) {
            delay(3500)
            if (!seeking) controlsVisible = false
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        val aspect = videoAspect
        key(request.savedUri, request.fileId, retryToken) {
            AndroidView(
                modifier = Modifier
                    .align(Alignment.Center)
                    .then(
                        if (aspect != null) Modifier.aspectRatio(aspect)
                        else Modifier.fillMaxSize(),
                    ),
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

        if (showLoading && error == null) {
            MovraSpinner(
                modifier = Modifier.align(Alignment.Center),
                color = Color.White.copy(alpha = 0.85f),
                size = 28.dp,
                strokeWidth = 2.dp,
            )
        }

        AnimatedVisibility(
            visible = prepared && error == null && (!playing || finished) &&
                (controlsVisible || finished),
            enter = fadeIn(tween(200)) + scaleIn(tween(200), initialScale = 0.9f),
            exit = fadeOut(tween(150)) + scaleOut(tween(150), targetScale = 0.94f),
            modifier = Modifier.align(Alignment.Center),
        ) {
            val playInteraction = remember { MutableInteractionSource() }
            val playPressed by playInteraction.collectIsPressedAsState()
            val playScale by animateFloatAsState(
                targetValue = if (playPressed) 0.93f else 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
                label = "videoCenterPlayScale",
            )
            val playView = LocalView.current
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .graphicsLayer {
                        scaleX = playScale
                        scaleY = playScale
                    }
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.65f), CircleShape)
                    .border(0.75.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                    .clickable(
                        interactionSource = playInteraction,
                        indication = null,
                        role = Role.Button,
                        onClickLabel = if (finished) "Replay" else "Play",
                    ) {
                        playView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        togglePlayPause()
                    }
                    .semantics { contentDescription = if (finished) "Replay" else "Play" },
                contentAlignment = Alignment.Center,
            ) {
                MovraIcon(
                    icon = if (finished) MovraIcon.Retry else MovraIcon.Play,
                    contentDescription = null,
                    modifier = if (finished) Modifier else Modifier.offset(x = 1.5.dp),
                    size = if (finished) 26.dp else 28.dp,
                    tint = Color.White,
                )
            }
        }

        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(180)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(140.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.68f),
                                    Color.Transparent,
                                ),
                            ),
                        ),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(220.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.88f),
                                ),
                            ),
                        ),
                )

                MediaDownloadButton(
                    request = request,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .then(Modifier.displayCutoutPadding())
                        .statusBarsPadding()
                        .padding(end = 10.dp, top = 6.dp),
                )

                val closeInteraction = remember { MutableInteractionSource() }
                val closePressed by closeInteraction.collectIsPressedAsState()
                val closeScale by animateFloatAsState(
                    targetValue = if (closePressed) 0.93f else 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
                    label = "videoCloseScale",
                )
                val closeView = LocalView.current
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .then(Modifier.displayCutoutPadding())
                        .statusBarsPadding()
                        .padding(start = 10.dp, top = 6.dp)
                        .size(48.dp)
                        .graphicsLayer {
                            scaleX = closeScale
                            scaleY = closeScale
                        }
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.65f), CircleShape)
                        .border(0.75.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                        .clickable(
                            interactionSource = closeInteraction,
                            indication = null,
                            role = Role.Button,
                            onClickLabel = "Close",
                        ) {
                            closeView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            onDismiss()
                        }
                        .semantics { contentDescription = "Close" },
                    contentAlignment = Alignment.Center,
                ) {
                    MovraIcon(
                        icon = MovraIcon.Close,
                        contentDescription = null,
                        size = 18.dp,
                        tint = Color.White,
                    )
                }

                if (prepared && error == null) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(start = 20.dp, end = 20.dp, bottom = 14.dp),
                    ) {
                        VideoSeekBar(
                            positionMs = positionMs,
                            durationMs = durationMs,
                            scrubbing = seeking,
                            onScrubStart = { seeking = true },
                            onScrub = { positionMs = it },
                            onScrubEnd = { targetMs ->
                                if (durationMs > 0) {
                                    player.seekTo(targetMs.coerceIn(0L, durationMs))
                                    if (finished && targetMs < durationMs) finished = false
                                }
                                seeking = false
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(30.dp),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable(role = Role.Button) { togglePlayPause() },
                                contentAlignment = Alignment.Center,
                            ) {
                                MovraIcon(
                                    icon = when {
                                        finished -> MovraIcon.Retry
                                        playing -> MovraIcon.Pause
                                        else -> MovraIcon.Play
                                    },
                                    contentDescription = when {
                                        finished -> "Replay"
                                        playing -> "Pause"
                                        else -> "Play"
                                    },
                                    modifier = if (!playing && !finished) {
                                        Modifier.offset(x = 1.dp)
                                    } else {
                                        Modifier
                                    },
                                    size = 22.dp,
                                    tint = Color.White,
                                )
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            val speedInteraction = remember { MutableInteractionSource() }
                            val speedPressed by speedInteraction.collectIsPressedAsState()
                            val speedScale by animateFloatAsState(
                                targetValue = if (speedPressed) 0.95f else 1f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMedium,
                                ),
                                label = "speedPillScale",
                            )
                            val speedView = LocalView.current
                            Box(
                                modifier = Modifier
                                    .height(48.dp)
                                    .widthIn(min = 48.dp)
                                    .clip(CircleShape)
                                    .clickable(
                                        interactionSource = speedInteraction,
                                        indication = null,
                                        role = Role.Button,
                                    ) {
                                        speedView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        val cycle = listOf(1.0f, 1.25f, 1.5f, 2.0f, 0.5f, 0.75f)
                                        val idx = cycle.indexOf(playbackSpeed)
                                        val next = if (idx >= 0) cycle[(idx + 1) % cycle.size] else 1.0f
                                        onPlaybackSpeedChange(next)
                                        controlsVisible = true
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .graphicsLayer {
                                            scaleX = speedScale
                                            scaleY = speedScale
                                        }
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.65f), CircleShape)
                                        .border(0.75.dp, Color.White.copy(alpha = 0.22f), CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = formatPlaybackSpeed(playbackSpeed),
                                        color = if (playbackSpeed != 1.0f) {
                                            XBlue
                                        } else {
                                            Color.White
                                        },
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.Medium,
                                            fontFeatureSettings = "tnum",
                                        ),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.weight(1f))
                            Text(
                                text = buildAnnotatedString {
                                    withStyle(
                                        SpanStyle(color = Color.White.copy(alpha = 0.94f)),
                                    ) {
                                        append(formatTime(positionMs))
                                    }
                                    withStyle(
                                        SpanStyle(color = Color.White.copy(alpha = 0.42f)),
                                    ) {
                                        append("  /  ${formatTime(durationMs)}")
                                    }
                                },
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Medium,
                                    letterSpacing = 0.6.sp,
                                    fontFeatureSettings = "tnum",
                                ),
                            )
                        }
                    }
                }
            }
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
                TextButton(
                    onClick = {
                        error = null
                        prepared = false
                        finished = false
                        buffering = true
                        retryToken += 1
                    },
                ) {
                    Text(
                        text = "Try again",
                        color = Color.White.copy(alpha = 0.85f),
                    )
                }
            }
        }
    }
}

@Composable
private fun VideoSeekBar(
    positionMs: Long,
    durationMs: Long,
    scrubbing: Boolean,
    onScrubStart: () -> Unit,
    onScrub: (Long) -> Unit,
    onScrubEnd: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val fraction = if (durationMs > 0) {
        (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
    } else {
        0f
    }
    val animatedFraction by animateFloatAsState(
        targetValue = fraction,
        animationSpec = tween(
            durationMillis = if (scrubbing) 0 else 180,
            easing = LinearEasing,
        ),
        label = "seekProgress",
    )
    val progress = if (scrubbing) fraction else animatedFraction
    var widthPx by remember { mutableFloatStateOf(0f) }
    val currentOnScrubStart by rememberUpdatedState(onScrubStart)
    val currentOnScrub by rememberUpdatedState(onScrub)
    val currentOnScrubEnd by rememberUpdatedState(onScrubEnd)
    val currentDuration by rememberUpdatedState(durationMs)

    Canvas(
        modifier = modifier
            .onSizeChanged { widthPx = it.width.toFloat() }
            .semantics {
                contentDescription = "Video position"
                progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f)
                stateDescription = "${formatTime(positionMs)} of ${formatTime(durationMs)}"
                setProgress { value ->
                    val total = currentDuration
                    if (total > 0) {
                        val target = (value.coerceIn(0f, 1f) * total).toLong()
                        currentOnScrub(target)
                        currentOnScrubEnd(target)
                        true
                    } else {
                        false
                    }
                }
            }
            .pointerInput(widthPx, durationMs) {
                if (widthPx <= 0f || durationMs <= 0L) return@pointerInput
                val inset = 6.dp.toPx()
                val usableWidth = (size.width - inset * 2f).coerceAtLeast(1f)
                fun msAt(x: Float): Long =
                    ((x - inset) / usableWidth).coerceIn(0f, 1f).let { (it * durationMs).toLong() }

                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    currentOnScrubStart()
                    var lastMs = msAt(down.position.x)
                    currentOnScrub(lastMs)
                    down.consume()
                    drag(down.id) { change ->
                        lastMs = msAt(change.position.x)
                        currentOnScrub(lastMs)
                        change.consume()
                    }
                    currentOnScrubEnd(lastMs)
                }
            },
    ) {
        val inset = 6.dp.toPx()
        val startX = inset
        val endX = size.width - inset
        val centerY = size.height / 2f
        val stroke = 3.dp.toPx()
        val thumbRadius = if (scrubbing) 6.5.dp.toPx() else 4.5.dp.toPx()

        drawLine(
            color = Color.White.copy(alpha = 0.22f),
            start = Offset(startX, centerY),
            end = Offset(endX, centerY),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        val thumbX = startX + (endX - startX) * progress
        if (progress > 0f) {
            drawLine(
                color = XBlue,
                start = Offset(startX, centerY),
                end = Offset(thumbX, centerY),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
        }
        if (scrubbing) {
            drawCircle(
                color = XBlue.copy(alpha = 0.22f),
                radius = 14.dp.toPx(),
                center = Offset(thumbX, centerY),
                style = androidx.compose.ui.graphics.drawscope.Fill,
            )
        }
        drawCircle(
            color = XBlue,
            radius = thumbRadius,
            center = Offset(thumbX, centerY),
        )
    }
}

private val XBlue = Color(0xFF1D9BF0)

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
