package com.movra.android.ui

import android.content.Context
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.view.HapticFeedbackConstants
import android.widget.ImageView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.movra.android.MovraApplication
import com.movra.android.domain.CacheBucket
import com.movra.android.domain.DownloadState
import com.movra.android.domain.DownloadStatus
import com.movra.android.domain.MediaRequest
import com.movra.android.domain.MediaRuntime
import com.movra.android.domain.SaveKind
import com.movra.android.domain.TdImage
import com.movra.android.ui.components.MovraIcon
import com.movra.android.ui.components.MovraSpinner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Full-screen image viewer with Telegram-style progressive previews: cached
 * thumbnails/previews load through Coil's memory + disk cache first, then
 * progressively better preview sizes are fetched. The original file is only
 * fetched and saved to the gallery when the user presses download.
 */
@Composable
internal fun ImageViewerScreen(
    request: MediaRequest,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val manager = MediaRuntime.downloadManager
    val states by (
        manager?.states?.collectAsState()
            ?: remember { mutableStateOf(emptyMap<Int, DownloadState>()) }
    )
    val downloadState = if (request.fileId > 0) states[request.fileId] else null
    val imageLoader = remember(context) {
        (context.applicationContext as? MovraApplication)?.currentImageLoader()
            ?: context.imageLoader
    }

    var sourceUri by remember(request) { mutableStateOf(request.savedUri) }
    val gifCacheKey = remember(request) { request.stableCacheKey("gif") }
    val gifPreviewActive = sourceUri == null && request.fileId > 0 &&
        request.kind == SaveKind.IMAGE && request.mimeType.startsWith("image/gif")
    rememberImageCacheLease(gifCacheKey, gifPreviewActive)
    var drawable by remember(request) { mutableStateOf<Drawable?>(null) }
    var failed by remember(request) { mutableStateOf(false) }
    var loading by remember(request) { mutableStateOf(true) }

    // Once an explicit download finishes, show the saved original.
    LaunchedEffect(downloadState?.status) {
        if (request.fileId > 0 && downloadState?.status == DownloadStatus.DONE) {
            MediaRuntime.savedUriFor(request.chatId, request.messageId, request.fileId)
                ?.let { if (it != sourceUri) sourceUri = it }
        }
    }

    LaunchedEffect(sourceUri, request.fileId, request.mimeType) {
        failed = false
        loading = true
        val currentUri = sourceUri
        if (currentUri != null) {
            val isGif = request.mimeType.startsWith("image/gif")
            val decoded = if (isGif) {
                withContext(Dispatchers.IO) { decodeDrawable(context, currentUri) }
            } else {
                loadWithCoil(context, imageLoader, data = currentUri)
                    ?: withContext(Dispatchers.IO) { decodeDrawable(context, currentUri) }
            }
            if (decoded != null) {
                drawable = decoded
                loading = false
            } else {
                failed = true
                loading = false
            }
            return@LaunchedEffect
        }
        val fileId = request.fileId
        if (fileId == 0) {
            failed = true
            loading = false
            return@LaunchedEffect
        }
        val client = MediaRuntime.client
        val cache = MediaRuntime.cache
        if (client == null || cache == null) {
            failed = true
            loading = false
            return@LaunchedEffect
        }
        if (request.kind == SaveKind.IMAGE && request.mimeType.startsWith("image/gif")) {
            // Animated GIFs need their complete (small) file in the temp preview cache.
            val path = cache.ensureDocumentPreview(
                client = client,
                fileId = fileId,
                stableKey = gifCacheKey,
                complete = true,
                priority = 4,
            )?.absolutePath
            val decoded = path?.let { decodeDrawable(context, it) }
            if (decoded != null) {
                drawable = decoded
                loading = false
            } else {
                failed = true
                loading = false
            }
            return@LaunchedEffect
        }

        // Progressive previews: cached thumbnail first, then each higher
        // quality preview size in order. The full original is excluded.
        val candidates = buildList {
            request.thumbFileId?.let { if (it > 0) add(it) }
            request.previewFileIds.forEach { id ->
                if (id > 0 && id != request.thumbFileId && id != fileId && id !in this) add(id)
            }
        }
        if (candidates.isEmpty()) {
            failed = true
            loading = false
            return@LaunchedEffect
        }
        val baseKey = request.stableCacheKey("image")
        var anyLoaded = false
        for ((index, id) in candidates.withIndex()) {
            val model = TdImage(
                fileId = id,
                cacheKey = "$baseKey-preview-$index",
                bucket = CacheBucket.IMAGE,
            )
            val loaded = loadWithCoil(context, imageLoader, data = model)
            if (loaded != null) {
                drawable = loaded
                anyLoaded = true
                loading = false
            }
        }
        if (!anyLoaded) {
            failed = true
            loading = false
        }
    }

    LaunchedEffect(drawable) {
        (drawable as? AnimatedImageDrawable)?.apply {
            repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
            if (!isRunning) start()
        }
    }
    DisposableEffect(Unit) {
        onDispose { (drawable as? AnimatedImageDrawable)?.stop() }
    }

    BackHandler(onBack = onDismiss)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        val current = drawable
        if (current != null) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    ImageView(ctx).apply {
                        setBackgroundColor(android.graphics.Color.BLACK)
                        scaleType = ImageView.ScaleType.FIT_CENTER
                        setImageDrawable(current)
                    }
                },
                update = { view ->
                    if (view.drawable !== current) view.setImageDrawable(current)
                },
                onRelease = { view -> view.setImageDrawable(null) },
            )
        } else if (failed) {
            Text(
                text = "This image cannot be previewed on this device.",
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
            )
        } else if (loading) {
            MovraSpinner(
                modifier = Modifier.align(Alignment.Center),
                color = Color.White.copy(alpha = 0.85f),
                size = 28.dp,
                strokeWidth = 2.dp,
            )
        }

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
            label = "imageCloseScale",
        )
        val view = LocalView.current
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
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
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
    }
}

private suspend fun loadWithCoil(
    context: Context,
    imageLoader: coil.ImageLoader,
    data: Any,
): Drawable? {
    return try {
        val request = ImageRequest.Builder(context)
            .data(data)
            .size(MAX_SIDE)
            .build()
        val result = imageLoader.execute(request)
        (result as? SuccessResult)?.drawable
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }
}

private fun decodeDrawable(context: Context, source: String): Drawable? {
    return try {
        val decoderSource = if (source.startsWith("/")) {
            ImageDecoder.createSource(File(source))
        } else {
            ImageDecoder.createSource(context.contentResolver, Uri.parse(source))
        }
        ImageDecoder.decodeDrawable(decoderSource) { decoder, info, _ ->
            val maxSide = maxOf(info.size.width, info.size.height)
            var sample = 1
            while (maxSide / sample > MAX_SIDE) sample *= 2
            if (sample > 1) decoder.setTargetSampleSize(sample)
        }
    } catch (e: Exception) {
        null
    }
}

private const val MAX_SIDE = 4096
