package com.movra.android.ui

import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.movra.android.domain.DownloadState
import com.movra.android.domain.DownloadStatus
import com.movra.android.domain.FileNames
import com.movra.android.domain.MediaRequest
import com.movra.android.domain.MediaRuntime
import com.movra.android.domain.SaveKind
import com.movra.android.ui.components.MovraIcon
import com.movra.android.ui.components.MovraSpinner
import java.time.Instant
import kotlin.math.roundToInt

/**
 * Full-screen viewer download control styled as a refractive Obsidian Dark
 * Liquid Glass orb with a top specular crescent, directional rim, spring press
 * scale, and CLOCK_TICK haptic feedback. Idle: white download glyph. Queued:
 * emerald spinner. Downloading: emerald progress arc with tap-to-cancel. Done:
 * emerald check (only after a real user-initiated save or for already-saved
 * media). Failed: white retry glyph.
 */
@Composable
internal fun MediaDownloadButton(
    request: MediaRequest,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val manager = MediaRuntime.downloadManager
    val states by (
        manager?.states?.collectAsState()
            ?: remember { mutableStateOf(emptyMap<Int, DownloadState>()) }
    )
    val alreadySaved = request.savedUri != null || request.fileId == 0
    val state = if (alreadySaved) null else states[request.fileId]
    val status = if (alreadySaved) DownloadStatus.DONE else state?.status
    val active = status == DownloadStatus.QUEUED || status == DownloadStatus.DOWNLOADING

    var initialized by remember(request.fileId) { mutableStateOf(false) }
    var lastStatus by remember(request.fileId) { mutableStateOf<DownloadStatus?>(null) }
    LaunchedEffect(status) {
        if (!initialized) {
            initialized = true
            lastStatus = status
            return@LaunchedEffect
        }
        if (status != lastStatus) {
            when (status) {
                DownloadStatus.DONE -> Toast.makeText(
                    context,
                    "Saved to Gallery/Downloads",
                    Toast.LENGTH_SHORT,
                ).show()
                DownloadStatus.FAILED -> Toast.makeText(
                    context,
                    state?.error ?: "Download failed",
                    Toast.LENGTH_SHORT,
                ).show()
                else -> Unit
            }
            lastStatus = status
        }
    }

    val percent = if (status == DownloadStatus.DOWNLOADING) {
        val total = state?.totalBytes ?: 0L
        if (total > 0L) {
            ((state?.downloadedBytes ?: 0L) * 100f / total).roundToInt().coerceIn(0, 100)
        } else null
    } else null

    val description = when (status) {
        DownloadStatus.DONE -> "Saved to gallery"
        DownloadStatus.FAILED -> "Download failed. Tap to retry."
        DownloadStatus.QUEUED -> "Queued. Tap to cancel."
        DownloadStatus.DOWNLOADING ->
            if (percent != null) "Downloading $percent percent. Tap to cancel." else "Downloading. Tap to cancel."
        else -> "Download original"
    }
    val clickLabel = when {
        active -> "Cancel download"
        status == DownloadStatus.FAILED -> "Retry download"
        status == DownloadStatus.DONE -> "Saved to gallery"
        else -> "Download original"
    }

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val view = LocalView.current
    val enabled = status != DownloadStatus.DONE
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.93f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "mediaDownloadOrbScale",
    )
    val tintColor = Color(0xFF141418).copy(alpha = 0.72f)
    val borderAlpha = 0.26f
    val rimBrush = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = borderAlpha),
            Color.White.copy(alpha = borderAlpha * 0.36f),
            Color.White.copy(alpha = borderAlpha * 0.10f),
            Color.White.copy(alpha = borderAlpha * 0.24f),
        ),
    )
    val emerald = MaterialTheme.colorScheme.tertiary

    Box(
        modifier = modifier
            .size(48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(tintColor, CircleShape)
            .drawBehind {
                val sheenHeight = size.height * 0.44f
                drawOval(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.22f),
                            Color.White.copy(alpha = 0.05f),
                            Color.Transparent,
                        ),
                        startY = 0f,
                        endY = sheenHeight,
                    ),
                    topLeft = Offset(size.width * 0.12f, size.height * 0.03f),
                    size = size.copy(
                        width = size.width * 0.76f,
                        height = sheenHeight,
                    ),
                )
            }
            .border(width = 0.85.dp, brush = rimBrush, shape = CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClickLabel = clickLabel,
            ) {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                val downloadManager = MediaRuntime.downloadManager ?: return@clickable
                when (status) {
                    DownloadStatus.FAILED -> downloadManager.retry(request.fileId)
                    DownloadStatus.QUEUED, DownloadStatus.DOWNLOADING ->
                        downloadManager.cancel(request.fileId)
                    DownloadStatus.DONE -> Unit
                    else -> {
                        val name = request.displayName.ifBlank {
                            FileNames.sanitize(request.fileName, request.mimeType, Instant.now())
                        }
                        downloadManager.enqueue(
                            chatId = request.chatId,
                            messageId = request.messageId,
                            fileId = request.fileId,
                            displayName = name,
                            mimeType = request.mimeType,
                            kind = request.kind,
                        )
                    }
                }
            }
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        when (status) {
            DownloadStatus.DONE -> MovraIcon(
                icon = MovraIcon.Check,
                contentDescription = null,
                size = 20.dp,
                tint = emerald,
            )
            DownloadStatus.FAILED -> MovraIcon(
                icon = MovraIcon.Retry,
                contentDescription = null,
                size = 20.dp,
                tint = Color.White,
            )
            DownloadStatus.QUEUED -> MovraSpinner(
                color = emerald,
                size = 20.dp,
                strokeWidth = 2.dp,
            )
            DownloadStatus.DOWNLOADING -> {
                val progress = percent ?: 0
                Canvas(modifier = Modifier.size(22.dp)) {
                    val stroke = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                    val inset = stroke.width / 2f
                    val arcSize = Size(size.width - stroke.width, size.height - stroke.width)
                    drawArc(
                        color = Color.White.copy(alpha = 0.24f),
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = stroke,
                    )
                    drawArc(
                        color = emerald,
                        startAngle = -90f,
                        sweepAngle = 360f * (progress / 100f),
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = stroke,
                    )
                }
            }
            else -> MovraIcon(
                icon = MovraIcon.Download,
                contentDescription = null,
                size = 20.dp,
                tint = Color.White,
            )
        }
    }
}
