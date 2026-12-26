package com.movra.android.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.movra.android.domain.DownloadState
import com.movra.android.domain.DownloadStatus
import kotlin.math.roundToInt

/**
 * The MOVRA download affordance rendered as a refractive Liquid Glass orb on top
 * of media plates. Idle: translucent dark glass with a directional white rim and
 * download arrow. Queued/downloading: luminous blood-crimson progress arc, tap
 * cancels. Done: oxblood-glass disc with a crimson check. Failed: crimson-error
 * glass retry glyph. Always a 48dp touch target with a spoken label.
 */
@Composable
fun MovraDownloadButton(
    state: DownloadState?,
    onClick: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val status = state?.status
    val colors = MaterialTheme.colorScheme
    val active = status == DownloadStatus.QUEUED || status == DownloadStatus.DOWNLOADING
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val view = LocalView.current

    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "downloadButtonScale",
    )

    val overlayAccent = colors.tertiary

    val targetBackground = when (status) {
        DownloadStatus.FAILED -> colors.errorContainer.copy(alpha = 0.78f)
        DownloadStatus.DONE -> colors.tertiaryContainer.copy(alpha = 0.80f)
        DownloadStatus.QUEUED, DownloadStatus.DOWNLOADING -> Color(0xFF160B0F).copy(alpha = 0.74f)
        else -> Color(0xFF1A0D12).copy(alpha = 0.66f)
    }
    val targetForeground = when (status) {
        DownloadStatus.FAILED -> colors.error
        DownloadStatus.DONE -> colors.tertiary
        else -> Color(0xFFFFF5F6)
    }
    val targetBorderStart = when (status) {
        DownloadStatus.DONE -> colors.tertiary.copy(alpha = 0.60f)
        DownloadStatus.FAILED -> colors.error.copy(alpha = 0.50f)
        else -> Color(0xFFFFF2F4).copy(alpha = 0.34f)
    }
    val targetBorderEnd = when (status) {
        DownloadStatus.DONE -> colors.tertiary.copy(alpha = 0.20f)
        DownloadStatus.FAILED -> colors.error.copy(alpha = 0.16f)
        else -> Color.White.copy(alpha = 0.08f)
    }

    val background by animateColorAsState(
        targetValue = targetBackground,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "downloadButtonBg",
    )
    val foreground by animateColorAsState(
        targetValue = targetForeground,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "downloadButtonFg",
    )
    val borderStart by animateColorAsState(
        targetValue = targetBorderStart,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "downloadButtonBorderStart",
    )
    val borderEnd by animateColorAsState(
        targetValue = targetBorderEnd,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "downloadButtonBorderEnd",
    )

    val rimBrush = Brush.linearGradient(
        colors = listOf(
            borderStart,
            Color.White.copy(alpha = 0.12f),
            borderEnd,
        ),
    )

    val percent = if (status == DownloadStatus.DOWNLOADING) {
        val total = state?.totalBytes ?: 0L
        if (total > 0L) {
            ((state?.downloadedBytes ?: 0L) * 100f / total).roundToInt().coerceIn(0, 100)
        } else null
    } else null
    val targetProgress = if (status == DownloadStatus.DOWNLOADING && percent != null) {
        percent / 100f
    } else {
        0f
    }
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "downloadProgressSweep",
    )

    val description = when (status) {
        DownloadStatus.DONE -> "Downloaded. Tap to save again."
        DownloadStatus.FAILED -> "Download failed. Tap to retry."
        DownloadStatus.QUEUED -> "Queued. Tap to cancel."
        DownloadStatus.DOWNLOADING ->
            if (percent != null) "Downloading $percent percent. Tap to cancel." else "Downloading. Tap to cancel."
        else -> "Download"
    }
    val clickLabel = if (active) "Cancel download" else if (status == DownloadStatus.FAILED) "Retry download" else "Download"

    Box(
        modifier = modifier
            .size(48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(background, CircleShape)
            .drawBehind {
                val sheenHeight = size.height * 0.44f
                drawOval(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.22f),
                            Color.White.copy(alpha = 0.04f),
                            Color.Transparent,
                        ),
                        startY = 0f,
                        endY = sheenHeight,
                    ),
                    topLeft = Offset(size.width * 0.12f, size.height * 0.03f),
                    size = Size(size.width * 0.76f, sheenHeight),
                )
            }
            .border(width = 0.85.dp, brush = rimBrush, shape = CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClickLabel = clickLabel,
            ) {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                if (active) onCancel() else onClick()
            }
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        when (status) {
            DownloadStatus.DONE -> MovraIcon(
                icon = MovraIcon.Check,
                contentDescription = null,
                tint = foreground,
                size = 22.dp,
            )
            DownloadStatus.FAILED -> MovraIcon(
                icon = MovraIcon.Retry,
                contentDescription = null,
                tint = foreground,
                size = 21.dp,
            )
            DownloadStatus.QUEUED -> MovraSpinner(color = overlayAccent, size = 20.dp, strokeWidth = 2.dp)
            DownloadStatus.DOWNLOADING -> {
                val track = Color.White.copy(alpha = 0.22f)
                Canvas(modifier = Modifier.size(34.dp)) {
                    val stroke = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                    val inset = stroke.width / 2f
                    val arcSize = Size(size.width - stroke.width, size.height - stroke.width)
                    drawArc(
                        color = track,
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = stroke,
                    )
                    drawArc(
                        color = overlayAccent,
                        startAngle = -90f,
                        sweepAngle = 360f * animatedProgress,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = stroke,
                    )
                }
                Text(
                    text = if (percent != null) "$percent%" else "…",
                    color = foreground,
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.SemiBold,
                )
            }
            else -> MovraIcon(
                icon = MovraIcon.Download,
                contentDescription = null,
                tint = foreground,
                size = 23.dp,
            )
        }
    }
}
