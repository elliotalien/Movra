package com.movra.android.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.movra.android.domain.AlbumItem
import com.movra.android.domain.ChatMessageUi
import com.movra.android.domain.DownloadManager
import com.movra.android.domain.DownloadState
import com.movra.android.domain.DownloadStatus
import com.movra.android.domain.FileNames
import com.movra.android.domain.MediaMapper
import com.movra.android.domain.MediaUi
import com.movra.android.domain.SaveKind
import com.movra.android.domain.ThumbnailLoader
import com.movra.android.domain.ThumbnailState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.time.Instant
import java.util.Date
import java.util.Locale

private data class DownloadTarget(
    val fileId: Int,
    val name: String,
    val mimeType: String,
    val kind: SaveKind,
)

private fun downloadTarget(media: MediaUi?, now: Instant): DownloadTarget? = when (media) {
    is MediaUi.Photo -> DownloadTarget(
        media.fullFileId,
        FileNames.sanitize(null, "image/jpeg", now),
        "image/jpeg",
        SaveKind.IMAGE,
    )
    is MediaUi.Video -> {
        val mime = media.mimeType ?: "video/mp4"
        DownloadTarget(
            media.fileId,
            FileNames.sanitize(media.fileName, mime, now),
            mime,
            SaveKind.VIDEO,
        )
    }
    is MediaUi.Voice -> {
        val mime = media.mimeType ?: "audio/ogg"
        DownloadTarget(
            media.fileId,
            FileNames.sanitize(null, mime, now),
            mime,
            SaveKind.AUDIO,
        )
    }
    is MediaUi.Audio -> {
        val mime = media.mimeType ?: "audio/mpeg"
        DownloadTarget(
            media.fileId,
            FileNames.sanitize(media.title, mime, now),
            mime,
            SaveKind.AUDIO,
        )
    }
    is MediaUi.Document -> {
        val mime = media.mimeType ?: "application/octet-stream"
        DownloadTarget(
            media.fileId,
            FileNames.sanitize(media.fileName, mime, now),
            mime,
            SaveKind.DOCUMENT,
        )
    }
    else -> null
}

@Composable
fun MediaMessage(
    message: ChatMessageUi,
    thumbnailLoader: ThumbnailLoader? = null,
    downloadManager: DownloadManager? = null,
    chatId: Long = 0L,
    modifier: Modifier = Modifier,
) {
    val downloadStates by (
        downloadManager?.states?.collectAsState()
            ?: remember { mutableStateOf(emptyMap<Int, DownloadState>()) }
    )
    MediaMessageContent(
        message = message,
        thumbnailLoader = thumbnailLoader,
        downloadStates = downloadStates,
        canDownload = downloadManager != null,
        onDownload = { messageId, fileId, displayName, mimeType, kind ->
            downloadManager?.enqueue(chatId, messageId, fileId, displayName, mimeType, kind)
        },
        onRetry = { fileId -> downloadManager?.retry(fileId) },
        onCancel = { fileId -> downloadManager?.cancel(fileId) },
        modifier = modifier,
    )
}

@Composable
internal fun MediaMessageContent(
    message: ChatMessageUi,
    thumbnailLoader: ThumbnailLoader? = null,
    downloadStates: Map<Int, DownloadState> = emptyMap(),
    canDownload: Boolean = false,
    onDownload: (messageId: Long, fileId: Int, displayName: String, mimeType: String, kind: SaveKind) -> Unit = { _, _, _, _, _ -> },
    onRetry: (fileId: Int) -> Unit = {},
    onCancel: (fileId: Int) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val target = remember(message.id, message.media) {
        downloadTarget(message.media, Instant.now())
    }
    val targetState = target?.let { downloadStates[it.fileId] }
    val timeLabel = remember(message.dateSec) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(message.dateSec * 1000))
    }
    val contentAlignment = if (message.isOutgoing) Alignment.TopEnd else Alignment.TopStart

    Box(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .widthIn(max = 360.dp)
                .align(contentAlignment),
        ) {
            when (val media = message.media) {
                null -> Unit
                is MediaUi.Photo -> ThumbnailTile(
                    fileId = media.thumbFileId,
                    loader = thumbnailLoader,
                    icon = MovraIcon.Image,
                    label = "Photo",
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(4f / 3f),
                )
                is MediaUi.Video -> {
                    val badge = MediaMapper.formatDuration(media.durationSec)
                    val modifier = if (media.isRound) {
                        Modifier.size(200.dp)
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                    }
                    ThumbnailTile(
                        fileId = media.thumbFileId,
                        loader = thumbnailLoader,
                        icon = MovraIcon.Video,
                        label = if (media.isRound) "Video note" else "Video",
                        badge = badge,
                        round = media.isRound,
                        modifier = modifier,
                    )
                }
                is MediaUi.Voice -> MediaRow(
                    icon = MovraIcon.Mic,
                    title = "Voice message",
                    meta = MediaMapper.formatDuration(media.durationSec),
                )
                is MediaUi.Audio -> MediaRow(
                    icon = MovraIcon.Music,
                    title = media.title ?: "Audio",
                    meta = listOfNotNull(
                        media.performer,
                        MediaMapper.formatDuration(media.durationSec),
                    ).joinToString(" · "),
                )
                is MediaUi.Document -> MediaRow(
                    icon = MovraIcon.File,
                    title = media.fileName,
                    meta = MediaMapper.formatBytes(media.sizeBytes),
                )
                is MediaUi.Album -> AlbumGrid(
                    items = media.items,
                    loader = thumbnailLoader,
                    canDownload = canDownload,
                    downloadStates = downloadStates,
                    onDownload = onDownload,
                    onRetry = onRetry,
                    onCancel = onCancel,
                )
                is MediaUi.StickerPlaceholder -> ThumbnailTile(
                    fileId = null,
                    loader = null,
                    icon = MovraIcon.Image,
                    label = "Sticker",
                    modifier = Modifier.size(132.dp),
                )
                is MediaUi.Unsupported -> Text(
                    text = "Unsupported message",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            message.text?.let { caption ->
                if (message.media != null) Spacer(modifier = Modifier.size(10.dp))
                Text(
                    text = caption,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Start,
                )
            }

            when {
                canDownload && target != null -> {
                    Spacer(modifier = Modifier.size(10.dp))
                    DownloadFooter(
                        timeLabel = timeLabel,
                        error = targetState?.takeIf { it.status == DownloadStatus.FAILED }?.error,
                        state = targetState,
                        onClick = {
                            if (targetState?.status == DownloadStatus.FAILED) {
                                onRetry(target.fileId)
                            } else {
                                onDownload(
                                    message.id,
                                    target.fileId,
                                    target.name,
                                    target.mimeType,
                                    target.kind,
                                )
                            }
                        },
                        onCancel = { onCancel(target.fileId) },
                    )
                }
                message.media is MediaUi.Album -> {
                    val albumError = (message.media as MediaUi.Album).items
                        .firstNotNullOfOrNull { item ->
                            downloadStates[item.fileId]
                                ?.takeIf { it.status == DownloadStatus.FAILED }
                                ?.error
                        }
                    if (albumError != null) {
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = albumError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(modifier = Modifier.size(8.dp))
                    TimeRow(timeLabel)
                }
                else -> {
                    Spacer(modifier = Modifier.size(6.dp))
                    TimeRow(timeLabel)
                }
            }
        }
    }
}

@Composable
private fun MediaRow(
    icon: MovraIcon,
    title: String,
    meta: String,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 64.dp)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surface),
                contentAlignment = Alignment.Center,
            ) {
                MovraIcon(
                    icon = icon,
                    contentDescription = null,
                    size = 20.dp,
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun AlbumGrid(
    items: List<AlbumItem>,
    loader: ThumbnailLoader?,
    canDownload: Boolean,
    downloadStates: Map<Int, DownloadState>,
    onDownload: (messageId: Long, fileId: Int, displayName: String, mimeType: String, kind: SaveKind) -> Unit,
    onRetry: (fileId: Int) -> Unit,
    onCancel: (fileId: Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items.chunked(2).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                rowItems.forEach { item ->
                    val itemState = downloadStates[item.fileId]
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(MaterialTheme.shapes.medium),
                    ) {
                        ThumbnailTile(
                            fileId = item.thumbFileId,
                            loader = loader,
                            icon = if (item.kind == SaveKind.VIDEO) MovraIcon.Video else MovraIcon.Image,
                            label = "Media",
                            modifier = Modifier.fillMaxSize(),
                        )
                        if (canDownload) {
                            MovraDownloadButton(
                                state = itemState,
                                onClick = {
                                    if (itemState?.status == DownloadStatus.FAILED) {
                                        onRetry(item.fileId)
                                    } else {
                                        onDownload(
                                            item.messageId,
                                            item.fileId,
                                            FileNames.sanitize(null, item.mimeType, Instant.now()),
                                            item.mimeType,
                                            item.kind,
                                        )
                                    }
                                },
                                onCancel = { onCancel(item.fileId) },
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(8.dp),
                            )
                        }
                    }
                }
                if (rowItems.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun DownloadFooter(
    timeLabel: String,
    error: String?,
    state: DownloadState?,
    onClick: () -> Unit,
    onCancel: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (error != null) {
            Text(
                text = error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.End,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 10.dp),
            )
        } else {
            Spacer(modifier = Modifier.weight(1f))
        }
        Text(
            text = timeLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.width(10.dp))
        MovraDownloadButton(
            state = state,
            onClick = onClick,
            onCancel = onCancel,
        )
    }
}

@Composable
private fun TimeRow(timeLabel: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
    ) {
        Text(
            text = timeLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ThumbnailTile(
    fileId: Int?,
    loader: ThumbnailLoader?,
    icon: MovraIcon,
    label: String,
    modifier: Modifier = Modifier,
    badge: String? = null,
    round: Boolean = false,
) {
    val shape = if (round) CircleShape else MaterialTheme.shapes.medium
    val thumbnailFlow = if (fileId != null) loader?.observe(fileId) else null
    val state: ThumbnailState? by (
        thumbnailFlow?.collectAsState()
            ?: remember { mutableStateOf<ThumbnailState?>(null) }
    )
    val ready = state as? ThumbnailState.Ready
    val bitmap by produceState<ImageBitmap?>(initialValue = null, ready?.path) {
        value = ready?.let { withContext(Dispatchers.IO) { decodeSampled(it.path) } }
    }
    val colors = MaterialTheme.colorScheme

    Box(
        modifier = modifier
            .clip(shape)
            .background(colors.surfaceVariant)
            .clearAndSetSemantics {
                contentDescription = if (badge != null) "$label, $badge" else label
            },
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap!!,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                MovraIcon(
                    icon = icon,
                    contentDescription = null,
                    size = 28.dp,
                    tint = colors.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                )
            }
        }
        badge?.let {
            Surface(
                shape = MaterialTheme.shapes.extraSmall,
                color = colors.scrim.copy(alpha = 0.72f),
                contentColor = Color.White,
                modifier = Modifier
                    .align(if (round) Alignment.BottomCenter else Alignment.BottomEnd)
                    .padding(if (round) 14.dp else 8.dp),
            ) {
                Text(
                    text = it,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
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
