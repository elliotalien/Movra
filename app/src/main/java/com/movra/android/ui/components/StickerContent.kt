package com.movra.android.ui.components

import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.widget.ImageView
import androidx.compose.foundation.Image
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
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
import java.util.zip.GZIPInputStream

private val STICKER_MAX_SIDE = 180.dp

/** Display size for a sticker: its own aspect ratio, longest side [maxSide]. */
internal fun stickerSize(width: Int, height: Int, maxSide: Dp = STICKER_MAX_SIDE): DpSize {
    val ratio = aspectRatioOf(width, height) ?: 1f
    return if (ratio >= 1f) DpSize(maxSide, maxSide / ratio) else DpSize(maxSide * ratio, maxSide)
}

/**
 * Renders a sticker in any format Telegram sends: static or animated WebP,
 * Lottie-based TGS and WebM video stickers.
 *
 * WebM stickers show their static thumbnail instead of starting a platform
 * MediaPlayer for every sticker in view. Sticker lists can hold dozens of
 * players at once, and tearing those down on this device's MediaTek/ColorOS
 * stack can wedge the shared MediaPlayer service for the whole phone.
 */
@Composable
internal fun StickerContent(
    sticker: MediaUi.Sticker,
    loader: ThumbnailLoader?,
    modifier: Modifier = Modifier,
) {
    val label = sticker.emoji?.let { "$it sticker" } ?: "Sticker"
    Box(
        modifier = modifier
            .size(stickerSize(sticker.width, sticker.height))
            .clearAndSetSemantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        when (sticker.format) {
            StickerFormat.WEBP, StickerFormat.TGS -> AnimatedStickerFile(sticker, loader)
            StickerFormat.WEBM -> WebmStickerThumbnail(sticker, loader)
        }
    }
}

@Composable
private fun AnimatedStickerFile(sticker: MediaUi.Sticker, loader: ThumbnailLoader?) {
    val flow = remember(loader, sticker.fileId) { loader?.observe(sticker.fileId, complete = true) }
    val state: ThumbnailState? by (
        flow?.collectAsState() ?: remember { mutableStateOf<ThumbnailState?>(null) }
    )
    val path = (state as? ThumbnailState.Ready)?.path
    var failed by remember(path) { mutableStateOf(false) }
    val onError = { failed = true }
    when {
        path == null || failed || state is ThumbnailState.Failed ->
            StickerPlaceholder(sticker.emoji)
        sticker.format == StickerFormat.WEBP -> WebpSticker(path, onError)
        else -> TgsSticker(path, onError)
    }
}

/**
 * WebM stickers are videos, but this UI only needs a still preview. Telegram
 * supplies a small image thumbnail for them, which avoids involving
 * MediaPlayer/MediaCodec just to render a chat row.
 */
@Composable
private fun WebmStickerThumbnail(sticker: MediaUi.Sticker, loader: ThumbnailLoader?) {
    val thumbId = sticker.thumbFileId
    val flow = remember(loader, thumbId) {
        if (thumbId != null) loader?.observe(thumbId, complete = false) else null
    }
    val state: ThumbnailState? by (
        flow?.collectAsState() ?: remember { mutableStateOf<ThumbnailState?>(null) }
    )
    val path = (state as? ThumbnailState.Ready)?.path
    val bitmap by produceState<ImageBitmap?>(initialValue = null, path) {
        value = path?.let { withContext(Dispatchers.IO) { decodeStaticThumbnail(it) } }
    }
    val image = bitmap
    if (path == null || image == null || state is ThumbnailState.Failed) {
        StickerPlaceholder(sticker.emoji)
    } else {
        Image(
            bitmap = image,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

private fun decodeStaticThumbnail(path: String): ImageBitmap? = runCatching {
    BitmapFactory.decodeFile(path)?.asImageBitmap()
}.getOrNull()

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
