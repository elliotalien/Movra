package com.movra.android.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.movra.android.domain.ChatMessageUi
import com.movra.android.domain.MediaMapper
import com.movra.android.domain.MediaUi
import com.movra.android.domain.ThumbnailLoader
import com.movra.android.domain.ThumbnailState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class DownloadTarget(
    val fileId: Int,
    val name: String,
    val mimeType: String,
    val kind: com.movra.android.domain.SaveKind
)

private fun downloadTarget(media: MediaUi?, now: java.time.Instant): DownloadTarget? = when (media) {
    is MediaUi.Photo -> DownloadTarget(
        media.fullFileId,
        com.movra.android.domain.FileNames.sanitize(null, "image/jpeg", now),
        "image/jpeg",
        com.movra.android.domain.SaveKind.IMAGE
    )
    is MediaUi.Video -> {
        val mime = media.mimeType ?: "video/mp4"
        DownloadTarget(
            media.fileId,
            com.movra.android.domain.FileNames.sanitize(media.fileName, mime, now),
            mime,
            com.movra.android.domain.SaveKind.VIDEO
        )
    }
    is MediaUi.Voice -> {
        val mime = media.mimeType ?: "audio/ogg"
        DownloadTarget(
            media.fileId,
            com.movra.android.domain.FileNames.sanitize(null, mime, now),
            mime,
            com.movra.android.domain.SaveKind.AUDIO
        )
    }
    is MediaUi.Audio -> {
        val mime = media.mimeType ?: "audio/mpeg"
        DownloadTarget(
            media.fileId,
            com.movra.android.domain.FileNames.sanitize(media.title, mime, now),
            mime,
            com.movra.android.domain.SaveKind.AUDIO
        )
    }
    is MediaUi.Document -> {
        val mime = media.mimeType ?: "application/octet-stream"
        DownloadTarget(
            media.fileId,
            com.movra.android.domain.FileNames.sanitize(media.fileName, mime, now),
            mime,
            com.movra.android.domain.SaveKind.DOCUMENT
        )
    }
    else -> null
}

@Composable
fun MediaMessage(
    message: ChatMessageUi,
    thumbnailLoader: ThumbnailLoader? = null,
    downloadManager: com.movra.android.domain.DownloadManager? = null,
    chatId: Long = 0L,
    modifier: Modifier = Modifier
) {
    val downloadStates by (
        downloadManager?.states?.collectAsState()
            ?: remember { mutableStateOf(emptyMap<Int, com.movra.android.domain.DownloadState>()) }
    )
    val target = remember(message.id, message.media) {
        downloadTarget(message.media, java.time.Instant.now())
    }
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = if (message.isOutgoing) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (message.isOutgoing) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
        ) {
            Column(modifier = Modifier.padding(10.dp)) {
                message.text?.let { text ->
                    Text(text = text, style = MaterialTheme.typography.bodyMedium)
                }

                when (val media = message.media) {
                    is MediaUi.Photo -> ThumbnailTile(
                        fileId = media.thumbFileId,
                        loader = thumbnailLoader,
                        label = "Photo"
                    )
                    is MediaUi.Video -> {
                        val label = if (media.isRound) "Video note" else "Video"
                        val badge = MediaMapper.formatDuration(media.durationSec)
                        if (media.thumbFileId != null) {
                            ThumbnailTile(
                                fileId = media.thumbFileId,
                                loader = thumbnailLoader,
                                label = label,
                                badge = badge,
                                round = media.isRound
                            )
                        } else {
                            PlaceholderTile(label = label, badge = badge, round = media.isRound)
                        }
                    }
                    is MediaUi.Voice -> Text(
                        text = "Voice message • ${MediaMapper.formatDuration(media.durationSec)}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    is MediaUi.Audio -> Text(
                        text = listOfNotNull(
                            media.title,
                            media.performer,
                            MediaMapper.formatDuration(media.durationSec)
                        ).joinToString(" • "),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    is MediaUi.Document -> Column {
                        Text(text = media.fileName, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = MediaMapper.formatBytes(media.sizeBytes),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    is MediaUi.Album -> {
                        Column {
                            media.items.chunked(2).forEach { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    rowItems.forEach { item ->
                                        Box(modifier = Modifier.weight(1f)) {
                                            if (item.thumbFileId != null) {
                                                ThumbnailTile(
                                                    fileId = item.thumbFileId,
                                                    loader = thumbnailLoader,
                                                    label = "Media",
                                                    modifier = Modifier.fillMaxWidth().height(130.dp)
                                                )
                                            } else {
                                                PlaceholderTile(label = "Media", small = true)
                                            }
                                        }
                                    }
                                    if (rowItems.size == 1) {
                                        Box(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                            if (downloadManager != null) {
                                Row(
                                    modifier = Modifier.padding(top = 2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    media.items.forEach { item ->
                                        val itemState = downloadStates[item.fileId]
                                        MovraDownloadButton(
                                            state = itemState,
                                            onClick = {
                                                if (itemState?.status == com.movra.android.domain.DownloadStatus.FAILED) {
                                                    downloadManager.retry(item.fileId)
                                                } else {
                                                    downloadManager.enqueue(
                                                        chatId,
                                                        item.messageId,
                                                        item.fileId,
                                                        com.movra.android.domain.FileNames.sanitize(
                                                            null,
                                                            item.mimeType,
                                                            java.time.Instant.now()
                                                        ),
                                                        item.mimeType,
                                                        item.kind
                                                    )
                                                }
                                            },
                                            onCancel = { downloadManager.cancel(item.fileId) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                    is MediaUi.StickerPlaceholder -> PlaceholderTile(label = "Sticker", small = true)
                    is MediaUi.Unsupported -> Text(
                        text = "Unsupported message",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    null -> Unit
                }

                if (downloadManager != null && target != null) {
                    val downloadState = downloadStates[target.fileId]
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (downloadState?.status == com.movra.android.domain.DownloadStatus.FAILED) {
                            Text(
                                text = downloadState.error ?: "Failed",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                        }
                        MovraDownloadButton(
                            state = downloadState,
                            onClick = {
                                if (downloadState?.status == com.movra.android.domain.DownloadStatus.FAILED) {
                                    downloadManager.retry(target.fileId)
                                } else {
                                    downloadManager.enqueue(
                                        chatId,
                                        message.id,
                                        target.fileId,
                                        target.name,
                                        target.mimeType,
                                        target.kind
                                    )
                                }
                            },
                            onCancel = { downloadManager.cancel(target.fileId) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ThumbnailTile(
    fileId: Int,
    loader: ThumbnailLoader?,
    label: String,
    badge: String? = null,
    round: Boolean = false,
    modifier: Modifier = Modifier
) {
    val tileModifier = modifier.then(
        if (round) Modifier.size(180.dp) else Modifier.size(width = 220.dp, height = 150.dp)
    )
    val shape = if (round) CircleShape else RoundedCornerShape(12.dp)

    val state: ThumbnailState? by (
        loader?.observe(fileId)?.collectAsState()
            ?: remember { mutableStateOf<ThumbnailState?>(null) }
    )
    val ready = state as? ThumbnailState.Ready

    Box(
        modifier = tileModifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        if (ready != null) {
            val bitmap by produceState<ImageBitmap?>(initialValue = null, ready.path) {
                value = withContext(Dispatchers.IO) { decodeSampled(ready.path) }
            }
            if (bitmap != null) {
                Image(
                    bitmap = bitmap!!,
                    contentDescription = label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(text = label, style = MaterialTheme.typography.labelLarge)
            }
        } else {
            Text(text = label, style = MaterialTheme.typography.labelLarge)
        }
        badge?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
            )
        }
    }
}

private fun decodeSampled(path: String, maxDim: Int = 560): ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxDim) {
        sample *= 2
    }
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    val bitmap = BitmapFactory.decodeFile(path, options) ?: return null
    return bitmap.asImageBitmap()
}

@Composable
private fun PlaceholderTile(label: String, badge: String? = null, round: Boolean = false, small: Boolean = false) {
    val shape = if (round) CircleShape else RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .then(if (round) Modifier.size(180.dp) else Modifier.size(width = 220.dp, height = if (small) 120.dp else 150.dp))
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        Text(text = label, style = MaterialTheme.typography.labelLarge)
        badge?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
            )
        }
    }
}
