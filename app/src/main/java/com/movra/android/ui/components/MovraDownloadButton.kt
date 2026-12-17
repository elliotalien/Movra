package com.movra.android.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.movra.android.domain.DownloadState
import com.movra.android.domain.DownloadStatus
import kotlin.math.roundToInt

/**
 * The MOVRA download affordance, designed to sit on top of a media plate.
 * Idle: translucent ink disc with a white download arrow. Queued/downloading:
 * white progress ring, tap cancels. Done: paper disc with an ink check.
 * Failed: danger retry glyph. Always a 48dp target with a spoken label.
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
    val background = when (status) {
        DownloadStatus.FAILED -> colors.errorContainer
        DownloadStatus.DONE -> Color.White
        DownloadStatus.QUEUED, DownloadStatus.DOWNLOADING -> Color.Black.copy(alpha = 0.55f)
        else -> Color.Black.copy(alpha = 0.55f)
    }
    val foreground = when (status) {
        DownloadStatus.FAILED -> colors.error
        DownloadStatus.DONE -> Color(0xFF161A18)
        else -> Color.White
    }
    val percent = if (status == DownloadStatus.DOWNLOADING) {
        val total = state?.totalBytes ?: 0L
        if (total > 0L) {
            ((state?.downloadedBytes ?: 0L) * 100f / total).roundToInt().coerceIn(0, 100)
        } else null
    } else null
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
            .then(
                if (status != DownloadStatus.DONE) {
                    Modifier.border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                } else {
                    Modifier
                }
            )
            .clip(CircleShape)
            .background(background)
            .clickable(role = Role.Button, onClickLabel = clickLabel) {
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
            DownloadStatus.QUEUED -> MovraSpinner(color = Color.White, size = 20.dp, strokeWidth = 2.dp)
            DownloadStatus.DOWNLOADING -> {
                val track = Color.White.copy(alpha = 0.28f)
                val accent = Color.White
                val progress = percent ?: 0
                Canvas(modifier = Modifier.size(32.dp)) {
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
                        color = accent,
                        startAngle = -90f,
                        sweepAngle = 360f * (progress / 100f),
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = stroke,
                    )
                }
                Text(
                    text = if (percent != null) "$percent%" else "…",
                    color = foreground,
                    style = MaterialTheme.typography.labelSmall,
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
