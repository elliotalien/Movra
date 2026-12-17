package com.movra.android.ui

import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.widget.ImageView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.movra.android.ui.components.MovraIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Shows a saved image or GIF inside the app. Uses the platform decoder so
 * animated GIFs play. Tap the close button or press back to dismiss.
 */
@Composable
internal fun ImageViewerDialog(
    uriString: String,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var drawable by remember(uriString) { mutableStateOf<Drawable?>(null) }
    var failed by remember(uriString) { mutableStateOf(false) }

    LaunchedEffect(uriString) {
        failed = false
        val result = withContext(Dispatchers.IO) {
            try {
                val source = if (uriString.startsWith("/")) {
                    val file = File(uriString)
                    if (file.exists()) ImageDecoder.createSource(file) else null
                } else {
                    ImageDecoder.createSource(context.contentResolver, Uri.parse(uriString))
                }
                source?.let { src ->
                    ImageDecoder.decodeDrawable(src) { decoder, info, _ ->
                        // Full resolution unless the bitmap would exceed what a
                        // canvas can draw; then the smallest power-of-two step.
                        val maxSide = maxOf(info.size.width, info.size.height)
                        var sample = 1
                        while (maxSide / sample > MAX_SIDE) sample *= 2
                        if (sample > 1) decoder.setTargetSampleSize(sample)
                    }
                }
            } catch (e: Exception) {
                null
            }
        }
        if (result != null) {
            (result as? AnimatedImageDrawable)?.start()
            drawable = result
        } else {
            failed = true
        }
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
            contentAlignment = Alignment.Center,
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
                    onRelease = { view ->
                        view.setImageDrawable(null)
                        (current as? AnimatedImageDrawable)?.stop()
                    },
                )
            } else if (failed) {
                Text(
                    text = "This image cannot be opened on this device.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(24.dp),
                )
            } else {
                CircularProgressIndicator(color = Color.White)
            }

            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(8.dp)
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f)),
            ) {
                MovraIcon(
                    icon = MovraIcon.Close,
                    contentDescription = "Close",
                    tint = Color.White,
                )
            }
        }
    }
}

private const val MAX_SIDE = 4096
