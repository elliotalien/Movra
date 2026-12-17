package com.movra.android.ui.components

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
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
import com.movra.android.ui.ImageViewerDialog
import com.movra.android.ui.VideoPlayerDialog
import com.movra.android.ui.openSavedMedia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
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
    is MediaUi.Gif -> {
        val mime = media.mimeType
        DownloadTarget(
            media.fileId,
            FileNames.sanitize(media.fileName, mime, now),
            mime,
            SaveKind.IMAGE,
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
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var playingUri by remember(message.id) { mutableStateOf<String?>(null) }
    var viewingUri by remember(message.id) { mutableStateOf<String?>(null) }
    var streamingFileId by remember(message.id) { mutableStateOf<Int?>(null) }
    MediaMessageContent(
        message = message,
        thumbnailLoader = thumbnailLoader,
        downloadStates = downloadStates,
        canDownload = downloadManager != null,
        streamingFileId = streamingFileId,
        onOpen = { messageId, fileId, mimeType ->
            val saved = downloadManager?.savedUri(chatId, messageId, fileId)
            val local = downloadStates[fileId]?.localPath
            when {
                mimeType.startsWith("video/") -> {
                    val playable = saved ?: local
                    if (playable == null) false
                    else {
                        playingUri = playable
                        true
                    }
                }
                mimeType.startsWith("image/") -> {
                    val viewable = saved ?: local
                    if (viewable == null) false
                    else {
                        viewingUri = viewable
                        true
                    }
                }
                saved == null -> false
                else -> openSavedMedia(context, saved, mimeType)
            }
        },
        onPlayStream = { messageId, fileId, displayName, mimeType, kind ->
            val manager = downloadManager ?: return@MediaMessageContent
            if (streamingFileId != null) return@MediaMessageContent
            streamingFileId = fileId
            scope.launch {
                try {
                    val path = manager.playablePath(
                        chatId = chatId,
                        messageId = messageId,
                        fileId = fileId,
                        displayName = displayName,
                        mimeType = mimeType,
                        kind = kind
                    )
                    if (path != null) playingUri = path
                } finally {
                    streamingFileId = null
                }
            }
        },
        onDownload = { messageId, fileId, displayName, mimeType, kind ->
            downloadManager?.enqueue(chatId, messageId, fileId, displayName, mimeType, kind)
        },
        onRetry = { fileId -> downloadManager?.retry(fileId) },
        onCancel = { fileId -> downloadManager?.cancel(fileId) },
        modifier = modifier,
    )
    playingUri?.let { uri ->
        VideoPlayerDialog(uriString = uri, onDismiss = { playingUri = null })
    }
    viewingUri?.let { uri ->
        ImageViewerDialog(uriString = uri, onDismiss = { viewingUri = null })
    }
}

@Composable
internal fun MediaMessageContent(
    message: ChatMessageUi,
    thumbnailLoader: ThumbnailLoader? = null,
    downloadStates: Map<Int, DownloadState> = emptyMap(),
    canDownload: Boolean = false,
    streamingFileId: Int? = null,
    onDownload: (messageId: Long, fileId: Int, displayName: String, mimeType: String, kind: SaveKind) -> Unit = { _, _, _, _, _ -> },
    onPlayStream: (messageId: Long, fileId: Int, displayName: String, mimeType: String, kind: SaveKind) -> Unit = { _, _, _, _, _ -> },
    onRetry: (fileId: Int) -> Unit = {},
    onCancel: (fileId: Int) -> Unit = {},
    onOpen: (messageId: Long, fileId: Int, mimeType: String) -> Boolean = { _, _, _ -> false },
    modifier: Modifier = Modifier,
) {
    val target = remember(message.id, message.media) {
        downloadTarget(message.media, Instant.now())
    }
    val targetState = target?.let { downloadStates[it.fileId] }
    var pendingOpenFileId by remember(message.id) { mutableStateOf<Int?>(null) }
    LaunchedEffect(pendingOpenFileId, downloadStates) {
        val fileId = pendingOpenFileId ?: return@LaunchedEffect
        val pendingTarget = target?.takeIf { it.fileId == fileId }
        if (pendingTarget == null) {
            pendingOpenFileId = null
            return@LaunchedEffect
        }
        val state = downloadStates[fileId]
        if (state == null) return@LaunchedEffect
        when (state.status) {
            DownloadStatus.FAILED, DownloadStatus.CANCELLED -> pendingOpenFileId = null
            DownloadStatus.DONE -> {
                onOpen(message.id, fileId, pendingTarget.mimeType)
                pendingOpenFileId = null
            }
            else -> Unit
        }
    }
    val openImageClick: (() -> Unit)? = if (canDownload && target != null) {
        {
            val opened = onOpen(message.id, target.fileId, target.mimeType)
            if (!opened) {
                when (downloadStates[target.fileId]?.status) {
                    DownloadStatus.FAILED -> onRetry(target.fileId)
                    DownloadStatus.DONE -> Unit
                    null, DownloadStatus.CANCELLED -> {
                        onDownload(message.id, target.fileId, target.name, target.mimeType, target.kind)
                        pendingOpenFileId = target.fileId
                    }
                    else -> pendingOpenFileId = target.fileId
                }
            }
        }
    } else null
    val timeLabel = remember(message.dateSec) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(message.dateSec * 1000))
    }
    val contentAlignment = if (message.isOutgoing) Alignment.TopEnd else Alignment.TopStart
    val colors = MaterialTheme.colorScheme
    val bubbleColor = if (message.isOutgoing) colors.tertiaryContainer else colors.surfaceVariant
    val contentColor = if (message.isOutgoing) colors.onTertiaryContainer else colors.onSurface
    val secondaryColor = contentColor.copy(alpha = 0.62f)
    val bubbleShape = RoundedCornerShape(
        topStart = 18.dp,
        topEnd = 18.dp,
        bottomStart = if (message.isOutgoing) 18.dp else 4.dp,
        bottomEnd = if (message.isOutgoing) 4.dp else 18.dp,
    )

    Box(modifier = modifier.fillMaxWidth()) {
        Surface(
            modifier = Modifier
                .widthIn(max = 340.dp)
                .align(contentAlignment),
            shape = bubbleShape,
            color = bubbleColor,
            contentColor = contentColor,
        ) {
            Column(
                modifier = Modifier
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .widthIn(max = 316.dp),
                horizontalAlignment = if (message.isOutgoing) Alignment.End else Alignment.Start,
            ) {
            when (val media = message.media) {
                null -> Unit
                is MediaUi.Photo -> ThumbnailTile(
                    fileId = media.thumbFileId,
                    loader = thumbnailLoader,
                    icon = MovraIcon.Image,
                    label = "Photo",
                    onClick = openImageClick,
                    fitToMedia = true,
                    mediaRatio = aspectRatioOf(media.width, media.height),
                )
                is MediaUi.Gif -> ThumbnailTile(
                    fileId = media.thumbFileId,
                    loader = thumbnailLoader,
                    icon = MovraIcon.Image,
                    label = "GIF",
                    onClick = openImageClick,
                    fitToMedia = true,
                    mediaRatio = aspectRatioOf(media.width, media.height),
                )
                is MediaUi.Video -> {
                    val badge = MediaMapper.formatDuration(media.durationSec)
                    val modifier = if (media.isRound) Modifier.size(200.dp) else Modifier
                    val videoTarget = target
                    ThumbnailTile(
                        fileId = media.thumbFileId,
                        loader = thumbnailLoader,
                        icon = MovraIcon.Video,
                        label = if (media.isRound) "Video note" else "Video",
                        badge = badge,
                        round = media.isRound,
                        fitToMedia = !media.isRound,
                        mediaRatio = aspectRatioOf(media.width, media.height),
                        showPlay = true,
                        loading = streamingFileId == media.fileId,
                        onClick = if (canDownload && videoTarget != null) {
                            {
                                val opened = onOpen(message.id, videoTarget.fileId, videoTarget.mimeType)
                                val status = downloadStates[videoTarget.fileId]?.status
                                if (!opened) {
                                    when (status) {
                                        DownloadStatus.FAILED -> onRetry(videoTarget.fileId)
                                        DownloadStatus.DONE -> Unit
                                        else -> onPlayStream(
                                            message.id,
                                            videoTarget.fileId,
                                            videoTarget.name,
                                            videoTarget.mimeType,
                                            videoTarget.kind,
                                        )
                                    }
                                }
                            }
                        } else null,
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
                    streamingFileId = streamingFileId,
                    onDownload = onDownload,
                    onPlayStream = onPlayStream,
                    onRetry = onRetry,
                    onCancel = onCancel,
                    onOpen = onOpen,
                )
                is MediaUi.Sticker -> StickerContent(
                    sticker = media,
                    loader = thumbnailLoader,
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
                    color = contentColor,
                    textAlign = TextAlign.Start,
                )
            }

            when {
                canDownload && target != null -> {
                    Spacer(modifier = Modifier.size(10.dp))
                    DownloadFooter(
                        timeLabel = timeLabel,
                        timeColor = secondaryColor,
                        error = targetState?.takeIf { it.status == DownloadStatus.FAILED }?.error,
                        state = targetState,
                        onClick = {
                            when (targetState?.status) {
                                DownloadStatus.FAILED -> onRetry(target.fileId)
                                DownloadStatus.DONE -> onOpen(message.id, target.fileId, target.mimeType)
                                null -> {
                                    if (!onOpen(message.id, target.fileId, target.mimeType)) {
                                        if (target.kind == SaveKind.VIDEO) {
                                            onPlayStream(
                                                message.id,
                                                target.fileId,
                                                target.name,
                                                target.mimeType,
                                                target.kind,
                                            )
                                        } else {
                                            onDownload(
                                                message.id,
                                                target.fileId,
                                                target.name,
                                                target.mimeType,
                                                target.kind,
                                            )
                                            if (target.mimeType.startsWith("image/")) {
                                                pendingOpenFileId = target.fileId
                                            }
                                        }
                                    }
                                }
                                else -> {
                                    if (target.kind == SaveKind.VIDEO) {
                                        onPlayStream(
                                            message.id,
                                            target.fileId,
                                            target.name,
                                            target.mimeType,
                                            target.kind,
                                        )
                                    } else {
                                        onDownload(
                                            message.id,
                                            target.fileId,
                                            target.name,
                                            target.mimeType,
                                            target.kind,
                                        )
                                    }
                                }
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
                    TimeRow(timeLabel, secondaryColor)
                }
                else -> {
                    Spacer(modifier = Modifier.size(6.dp))
                    TimeRow(timeLabel, secondaryColor)
                }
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
    streamingFileId: Int?,
    onDownload: (messageId: Long, fileId: Int, displayName: String, mimeType: String, kind: SaveKind) -> Unit,
    onPlayStream: (messageId: Long, fileId: Int, displayName: String, mimeType: String, kind: SaveKind) -> Unit,
    onRetry: (fileId: Int) -> Unit,
    onCancel: (fileId: Int) -> Unit,
    onOpen: (messageId: Long, fileId: Int, mimeType: String) -> Boolean,
) {
    val maxHeight = mediaMaxHeight()
    val cell: @Composable (AlbumItem, Modifier) -> Unit = { item, cellModifier ->
        AlbumCell(
            item = item,
            loader = loader,
            canDownload = canDownload,
            itemState = downloadStates[item.fileId],
            streamingFileId = streamingFileId,
            onDownload = onDownload,
            onPlayStream = onPlayStream,
            onRetry = onRetry,
            onCancel = onCancel,
            onOpen = onOpen,
            modifier = cellModifier,
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items.chunked(2).forEach { rowItems ->
            if (rowItems.size == 1) {
                val item = rowItems[0]
                cell(item, Modifier.fitMedia(aspectRatioOf(item.width, item.height) ?: 1f, maxHeight))
            } else {
                // Each cell gets a width share equal to its aspect ratio, so the
                // row has one common height and every item keeps its proportions.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    rowItems.forEach { item ->
                        val ratio = (aspectRatioOf(item.width, item.height) ?: 1f)
                            .coerceIn(ALBUM_MIN_RATIO, ALBUM_MAX_RATIO)
                        cell(item, Modifier.weight(ratio).aspectRatio(ratio))
                    }
                }
            }
        }
    }
}

@Composable
private fun AlbumCell(
    item: AlbumItem,
    loader: ThumbnailLoader?,
    canDownload: Boolean,
    itemState: DownloadState?,
    streamingFileId: Int?,
    onDownload: (messageId: Long, fileId: Int, displayName: String, mimeType: String, kind: SaveKind) -> Unit,
    onPlayStream: (messageId: Long, fileId: Int, displayName: String, mimeType: String, kind: SaveKind) -> Unit,
    onRetry: (fileId: Int) -> Unit,
    onCancel: (fileId: Int) -> Unit,
    onOpen: (messageId: Long, fileId: Int, mimeType: String) -> Boolean,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.clip(MaterialTheme.shapes.medium)) {
        ThumbnailTile(
            fileId = item.thumbFileId,
            loader = loader,
            icon = if (item.kind == SaveKind.VIDEO) MovraIcon.Video else MovraIcon.Image,
            label = if (item.kind == SaveKind.VIDEO) "Video" else "Photo",
            showPlay = item.kind == SaveKind.VIDEO,
            loading = streamingFileId == item.fileId,
            onClick = if (canDownload) {
                {
                    when (itemState?.status) {
                        DownloadStatus.DONE ->
                            onOpen(item.messageId, item.fileId, item.mimeType)
                        DownloadStatus.FAILED -> onRetry(item.fileId)
                        null -> if (item.kind == SaveKind.VIDEO) {
                            onPlayStream(
                                item.messageId,
                                item.fileId,
                                FileNames.sanitize(null, item.mimeType, Instant.now()),
                                item.mimeType,
                                item.kind,
                            )
                        } else {
                            onDownload(
                                item.messageId,
                                item.fileId,
                                FileNames.sanitize(null, item.mimeType, Instant.now()),
                                item.mimeType,
                                item.kind,
                            )
                        }
                        else -> Unit
                    }
                }
            } else null,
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

private const val ALBUM_MIN_RATIO = 0.5f
private const val ALBUM_MAX_RATIO = 2f

@Composable
private fun DownloadFooter(
    timeLabel: String,
    timeColor: Color,
    error: String?,
    state: DownloadState?,
    onClick: () -> Unit,
    onCancel: () -> Unit,
) {
    Row(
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
                    .weight(1f, fill = false)
                    .padding(end = 10.dp),
            )
        }
        Text(
            text = timeLabel,
            style = MaterialTheme.typography.labelSmall,
            color = timeColor,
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
private fun TimeRow(timeLabel: String, timeColor: Color) {
    Row(
        horizontalArrangement = Arrangement.End,
    ) {
        Text(
            text = timeLabel,
            style = MaterialTheme.typography.labelSmall,
            color = timeColor,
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
    fitToMedia: Boolean = false,
    mediaRatio: Float? = null,
    showPlay: Boolean = false,
    loading: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val shape = if (round) CircleShape else MaterialTheme.shapes.medium
    val thumbnailFlow = remember(loader, fileId) { if (fileId != null) loader?.observe(fileId) else null }
    val state: ThumbnailState? by (
        thumbnailFlow?.collectAsState()
            ?: remember { mutableStateOf<ThumbnailState?>(null) }
    )
    val ready = state as? ThumbnailState.Ready
    val bitmap by produceState<ImageBitmap?>(initialValue = null, ready?.path) {
        value = ready?.let { withContext(Dispatchers.IO) { decodeSampled(it.path) } }
    }
    val colors = MaterialTheme.colorScheme
    // Size the tile to the media itself: known metadata first, then the
    // decoded thumbnail, so nothing has to be cropped to fit a fixed frame.
    val sizeModifier = if (fitToMedia) {
        val ratio = mediaRatio
            ?: bitmap?.let { aspectRatioOf(it.width, it.height) }
            ?: DEFAULT_MEDIA_RATIO
        Modifier.fitMedia(ratio, mediaMaxHeight())
    } else {
        Modifier
    }
    val clickModifier = if (onClick != null) {
        Modifier.clickable(
            role = Role.Button,
            onClickLabel = if (label.startsWith("Video")) "Play" else "Open",
            onClick = onClick,
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .then(sizeModifier)
            .clip(shape)
            .background(colors.surfaceVariant)
            .then(clickModifier)
            .clearAndSetSemantics {
                contentDescription = if (badge != null) "$label, $badge" else label
            },
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap!!,
                contentDescription = null,
                contentScale = ContentScale.Fit,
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
        if (showPlay) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(colors.scrim.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
            ) {
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = Color.White,
                        strokeWidth = 2.dp,
                    )
                } else {
                    MovraIcon(
                        icon = MovraIcon.Play,
                        contentDescription = null,
                        size = 20.dp,
                        tint = Color.White,
                    )
                }
            }
        }
    }
}

private const val DEFAULT_MEDIA_RATIO = 4f / 3f

// Decoded thumbnails, so bubbles scrolling back into view don't decode again.
private val thumbnailCache = object : LruCache<String, ImageBitmap>(THUMBNAIL_CACHE_BYTES) {
    override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
}

private const val THUMBNAIL_CACHE_BYTES = 24 * 1024 * 1024

private fun decodeSampled(path: String, maxDim: Int = 560): ImageBitmap? {
    val key = "$path#${File(path).length()}"
    thumbnailCache.get(key)?.let { return it }
    return decodeSampledUncached(path, maxDim)?.also { thumbnailCache.put(key, it) }
}

private fun decodeSampledUncached(path: String, maxDim: Int): ImageBitmap? {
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
