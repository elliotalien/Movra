package com.movra.android.ui.components

import androidx.compose.foundation.background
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.movra.android.domain.DownloadState
import com.movra.android.domain.DownloadStatus

/**
 * The MOVRA download affordance: circular accent fill, accent-ink glyph.
 * Idle shows a down arrow; downloading shows percent (tap cancels); done
 * shows a check; failed shows "!" (tap retries via [onClick]).
 */
@Composable
fun MovraDownloadButton(
    state: DownloadState?,
    onClick: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val status = state?.status
    val background = if (status == DownloadStatus.FAILED) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.primary
    }
    val foreground = if (status == DownloadStatus.FAILED) {
        MaterialTheme.colorScheme.onError
    } else {
        MaterialTheme.colorScheme.onPrimary
    }
    val label = when (status) {
        DownloadStatus.DONE -> "✓"
        DownloadStatus.FAILED -> "!"
        DownloadStatus.DOWNLOADING -> {
            val total = state.totalBytes
            if (total > 0) "${(state.downloadedBytes * 100 / total).toInt().coerceIn(0, 100)}%" else "…"
        }
        DownloadStatus.QUEUED -> "…"
        DownloadStatus.CANCELLED -> "↓"
        null -> "↓"
    }

    Box(
        modifier = modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(background)
            .clickable {
                if (status == DownloadStatus.DOWNLOADING || status == DownloadStatus.QUEUED) onCancel() else onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = foreground,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold
        )
    }
}
