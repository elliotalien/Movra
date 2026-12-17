package com.movra.android.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import android.widget.ImageView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.airbnb.lottie.LottieComposition
import com.airbnb.lottie.LottieCompositionFactory
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieConstants
import com.movra.android.domain.MediaUi
import com.movra.android.domain.StickerFormat
import com.movra.android.domain.ThumbnailLoader
import com.movra.android.domain.ThumbnailState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors
import java.util.zip.GZIPInputStream
import kotlin.math.min

private val STICKER_MAX_SIDE = 180.dp

private val releaseExecutor = Executors.newSingleThreadExecutor()

/** Display size for a sticker: its own aspect ratio, longest side [maxSide]. */
internal fun stickerSize(width: Int, height: Int, maxSide: Dp = STICKER_MAX_SIDE): DpSize {
    val ratio = aspectRatioOf(width, height) ?: 1f
    return if (ratio >= 1f) DpSize(maxSide, maxSide / ratio) else DpSize(maxSide * ratio, maxSide)
}

/**
 * Renders a sticker in any format Telegram sends: static or animated WebP,
 * Lottie-based TGS and WebM video stickers. Animated formats loop forever.
 */
@Composable
internal fun StickerContent(
    sticker: MediaUi.Sticker,
    loader: ThumbnailLoader?,
    modifier: Modifier = Modifier,
) {
    val flow = remember(loader, sticker.fileId) { loader?.observe(sticker.fileId, complete = true) }
    val state: ThumbnailState? by (
        flow?.collectAsState() ?: remember { mutableStateOf<ThumbnailState?>(null) }
    )
    val path = (state as? ThumbnailState.Ready)?.path
    var failed by remember(path) { mutableStateOf(false) }
    val onError = { failed = true }
    val label = sticker.emoji?.let { "$it sticker" } ?: "Sticker"

    Box(
        modifier = modifier
            .size(stickerSize(sticker.width, sticker.height))
            .clearAndSetSemantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        when {
            path == null || failed || state is ThumbnailState.Failed ->
                StickerPlaceholder(sticker.emoji)
            sticker.format == StickerFormat.WEBP -> WebpSticker(path, onError)
            sticker.format == StickerFormat.TGS -> TgsSticker(path, onError)
            sticker.format == StickerFormat.WEBM -> WebmSticker(path, onError)
        }
    }
}

@Composable
private fun StickerPlaceholder(emoji: String?) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(MaterialTheme.shapes.medium)
            .background(colors.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (emoji != null) {
            Text(text = emoji, fontSize = 48.sp)
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                MovraIcon(
                    icon = MovraIcon.Image,
                    contentDescription = null,
                    size = 28.dp,
                    tint = colors.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text = "Sticker",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

/** Static and animated WebP through the platform decoder (API 28+). */
@Composable
private fun WebpSticker(path: String, onError: () -> Unit) {
    val drawable by produceState<Drawable?>(initialValue = null, path) {
        value = withContext(Dispatchers.IO) {
            runCatching { ImageDecoder.decodeDrawable(ImageDecoder.createSource(File(path))) }
                .getOrNull()
        }
        if (value == null) onError()
    }
    val current = drawable ?: return
    DisposableEffect(current) {
        (current as? AnimatedImageDrawable)?.apply {
            repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
            start()
        }
        onDispose { (current as? AnimatedImageDrawable)?.stop() }
    }
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            ImageView(ctx).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                setImageDrawable(current)
            }
        },
        update = { view -> if (view.drawable !== current) view.setImageDrawable(current) },
        onRelease = { view -> view.setImageDrawable(null) },
    )
}

/** TGS is a gzipped Lottie JSON document. */
@Composable
private fun TgsSticker(path: String, onError: () -> Unit) {
    val composition by produceState<LottieComposition?>(initialValue = null, path) {
        value = withContext(Dispatchers.IO) { loadTgs(path) }
        if (value == null) onError()
    }
    LottieAnimation(
        composition = composition,
        modifier = Modifier.fillMaxSize(),
        iterations = LottieConstants.IterateForever,
        contentScale = ContentScale.Fit,
    )
}

internal fun readTgsJson(bytes: ByteArray): String {
    val gzipped = bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()
    return if (gzipped) {
        GZIPInputStream(bytes.inputStream()).bufferedReader().use { it.readText() }
    } else {
        String(bytes, Charsets.UTF_8)
    }
}

private fun loadTgs(path: String): LottieComposition? = runCatching {
    val json = readTgsJson(File(path).readBytes())
    LottieCompositionFactory.fromJsonStringSync(json, "tgs:$path").value
}.getOrNull()

/** Muted, looping WebM playback on a TextureView, scaled to fit. */
@Composable
private fun WebmSticker(path: String, onError: () -> Unit) {
    val currentOnError by rememberUpdatedState(onError)
    var view by remember(path) { mutableStateOf<LoopingVideoView?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, view) {
        val target = view
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> target?.pause()
                Lifecycle.Event.ON_RESUME -> target?.resume()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx -> LoopingVideoView(ctx, path) { currentOnError() }.also { view = it } },
        onRelease = { it.release() },
    )
}

@SuppressLint("ViewConstructor")
private class LoopingVideoView(
    context: Context,
    private val path: String,
    private val onError: () -> Unit,
) : TextureView(context), TextureView.SurfaceTextureListener {

    private var player: MediaPlayer? = null
    private var surface: Surface? = null
    private var videoWidth = 0
    private var videoHeight = 0
    private var prepared = false
    private var paused = false

    init {
        isOpaque = false
        surfaceTextureListener = this
    }

    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
        val s = Surface(texture)
        surface = s
        val mp = MediaPlayer()
        player = mp
        try {
            mp.setSurface(s)
            mp.setDataSource(path)
            mp.isLooping = true
            mp.setVolume(0f, 0f)
            mp.setOnVideoSizeChangedListener { _, w, h ->
                videoWidth = w
                videoHeight = h
                applyFit()
            }
            mp.setOnPreparedListener {
                prepared = true
                if (!paused) it.start()
            }
            mp.setOnErrorListener { _, _, _ ->
                onError()
                true
            }
            mp.prepareAsync()
        } catch (e: Exception) {
            release()
            onError()
        }
    }

    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = applyFit()

    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
        release()
        return true
    }

    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        applyFit()
    }

    fun pause() {
        paused = true
        player?.takeIf { prepared && it.isPlaying }?.pause()
    }

    fun resume() {
        paused = false
        player?.takeIf { prepared && !it.isPlaying }?.start()
    }

    fun release() {
        prepared = false
        val oldPlayer = player
        val oldSurface = surface
        player = null
        surface = null
        if (oldPlayer == null && oldSurface == null) return
        // MediaPlayer.release() can block for a while; keep it off the UI thread.
        releaseExecutor.execute {
            oldPlayer?.release()
            oldSurface?.release()
        }
    }

    /** TextureView stretches frames to its bounds; undo that so the video fits. */
    private fun applyFit() {
        val viewW = width.toFloat()
        val viewH = height.toFloat()
        if (videoWidth <= 0 || videoHeight <= 0 || viewW <= 0f || viewH <= 0f) return
        val scale = min(viewW / videoWidth, viewH / videoHeight)
        val sx = videoWidth * scale / viewW
        val sy = videoHeight * scale / viewH
        setTransform(Matrix().apply { setScale(sx, sy, viewW / 2f, viewH / 2f) })
    }
}
