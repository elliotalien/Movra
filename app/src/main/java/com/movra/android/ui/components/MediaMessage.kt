package com.movra.android.ui.components

import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.view.TextureView
import android.widget.ImageView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.imageLoader
import com.movra.android.domain.AlbumItem
import com.movra.android.domain.CacheBucket
import com.movra.android.domain.ChatMessageUi
import com.movra.android.domain.DownloadManager
import com.movra.android.domain.DownloadState
import com.movra.android.domain.DownloadStatus
import com.movra.android.domain.FileNames
import com.movra.android.domain.MediaMapper
import com.movra.android.domain.MediaRequest
import com.movra.android.domain.MediaUi
import com.movra.android.domain.SaveKind
import com.movra.android.domain.ThumbnailLoader
import com.movra.android.domain.TdImage
import com.movra.android.ui.ImageViewerActivity
import com.movra.android.ui.VideoPlayerActivity
import com.movra.android.ui.openSavedMedia
import kotlinx.coroutines.Dispatchers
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

private data class PendingOpen(
    val messageId: Long,
    val fileId: Int,
    val mimeType: String,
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
    val previewPaths by (
        downloadManager?.previewPaths?.collectAsState()
            ?: remember { mutableStateOf(emptyMap<Int, String>()) }
    )
    val context = LocalContext.current
    val savedUri: (Int) -> String? = { fileId ->
        downloadManager?.savedUri(chatId, message.id, fileId)
    }
    MediaMessageContent(
        message = message,
        thumbnailLoader = thumbnailLoader,
        downloadStates = downloadStates,
        canDownload = downloadManager != null,
        chatId = chatId,
        savedUri = savedUri,
        onOpenMedia = { request ->
            val withSaved = if (request.savedUri == null) {
                request.copy(savedUri = savedUri(request.fileId))
            } else request
            if (withSaved.kind == SaveKind.VIDEO) {
                context.startActivity(VideoPlayerActivity.intent(context, withSaved))
            } else {
                context.startActivity(ImageViewerActivity.intent(context, withSaved))
            }
            true
        },
        onOpenSaved = { messageId, fileId, mimeType ->
            val saved = downloadManager?.savedUri(chatId, messageId, fileId)
            if (saved == null) false else openSavedMedia(context, saved, mimeType)
        },
        onDownload = { messageId, fileId, displayName, mimeType, kind ->
            downloadManager?.enqueue(chatId, messageId, fileId, displayName, mimeType, kind)
        },
        onPreview = { fileId -> downloadManager?.ensurePreview(fileId) },
        onRetry = { fileId -> downloadManager?.retry(fileId) },
        onCancel = { fileId -> downloadManager?.cancel(fileId) },
        fileUri = { fileId ->
            savedUri(fileId)
                ?: downloadStates[fileId]?.localPath
                ?: previewPaths[fileId]
        },
        modifier = modifier,
    )
}

@Composable
internal fun MediaMessageContent(
    message: ChatMessageUi,
    thumbnailLoader: ThumbnailLoader? = null,
    downloadStates: Map<Int, DownloadState> = emptyMap(),
    canDownload: Boolean = false,
    chatId: Long = 0L,
    savedUri: (fileId: Int) -> String? = { null },
    onOpenMedia: (MediaRequest) -> Boolean = { false },
    onOpenSaved: (messageId: Long, fileId: Int, mimeType: String) -> Boolean = { _, _, _ -> false },
    onDownload: (messageId: Long, fileId: Int, displayName: String, mimeType: String, kind: SaveKind) -> Unit = { _, _, _, _, _ -> },
    onRetry: (fileId: Int) -> Unit = {},
    onCancel: (fileId: Int) -> Unit = {},
    onPreview: (fileId: Int) -> Unit = {},
    fileUri: (fileId: Int) -> String? = { null },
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
    val colors = MaterialTheme.colorScheme
    val footerDownloadClick: (() -> Unit)? = if (canDownload && target != null) {
        {
            when (targetState?.status) {
                DownloadStatus.FAILED -> onRetry(target.fileId)
                DownloadStatus.DONE -> onOpenSaved(message.id, target.fileId, target.mimeType)
                else -> onDownload(
                    message.id,
                    target.fileId,
                    target.name,
                    target.mimeType,
                    target.kind,
                )
            }
        }
    } else null
    fun viewerRequest(
        fileId: Int,
        thumbFileId: Int?,
        previewFileIds: List<Int>,
        mimeType: String,
        fileName: String?,
        displayName: String,
        sizeBytes: Long,
        kind: SaveKind,
        width: Int,
        height: Int,
        loop: Boolean = false,
    ) = MediaRequest(
        fileId = fileId,
        thumbFileId = thumbFileId,
        previewFileIds = previewFileIds,
        mimeType = mimeType,
        fileName = fileName,
        displayName = displayName,
        sizeBytes = sizeBytes,
        kind = kind,
        chatId = chatId,
        messageId = message.id,
        savedUri = savedUri(fileId),
        loop = loop,
        width = width,
        height = height,
        cacheKey = if (chatId != 0L && message.id != 0L) "msg-$chatId-${message.id}" else "file-$fileId",
    )
    val openClick: (() -> Unit)? = if (canDownload && target != null) {
        {
            when (val media = message.media) {
                is MediaUi.Photo -> onOpenMedia(
                    viewerRequest(
                        fileId = media.fullFileId,
                        thumbFileId = media.thumbFileId,
                        previewFileIds = media.previewFileIds,
                        mimeType = target.mimeType,
                        fileName = target.name,
                        displayName = target.name,
                        sizeBytes = 0L,
                        kind = SaveKind.IMAGE,
                        width = media.width,
                        height = media.height,
                    ),
                )
                is MediaUi.Gif -> onOpenMedia(
                    viewerRequest(
                        fileId = media.fileId,
                        thumbFileId = media.thumbFileId,
                        previewFileIds = emptyList(),
                        mimeType = media.mimeType,
                        fileName = media.fileName,
                        displayName = target.name,
                        sizeBytes = media.sizeBytes,
                        kind = SaveKind.IMAGE,
                        width = media.width,
                        height = media.height,
                    ),
                )
                is MediaUi.Video -> onOpenMedia(
                    viewerRequest(
                        fileId = media.fileId,
                        thumbFileId = media.thumbFileId,
                        previewFileIds = emptyList(),
                        mimeType = media.mimeType ?: target.mimeType,
                        fileName = media.fileName,
                        displayName = target.name,
                        sizeBytes = media.sizeBytes,
                        kind = SaveKind.VIDEO,
                        width = media.width,
                        height = media.height,
                        loop = media.isAnimation,
                    ),
                )
                else -> Unit
            }
        }
    } else null
    val contentColor = XTextPrimary
    val secondaryColor = XTextSecondary

    Box(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .widthIn(max = 360.dp)
                .align(contentAlignment),
            horizontalAlignment = if (message.isOutgoing) Alignment.End else Alignment.Start,
        ) {
            when (val media = message.media) {
                null -> Unit
                is MediaUi.Photo -> ThumbnailTile(
                    fileId = media.thumbFileId,
                    cacheKey = "msg-$chatId-${message.id}-photo-thumb",
                    icon = MovraIcon.Image,
                    label = "Photo",
                    onClick = openClick,
                    fitToMedia = true,
                    mediaRatio = aspectRatioOf(media.width, media.height),
                )
                is MediaUi.Gif -> {
                    val uri = fileUri(media.fileId)
                    LaunchedEffect(media.fileId, uri) {
                        if (uri == null) onPreview(media.fileId)
                    }
                    if (uri != null) {
                        AnimatedGifTile(
                            uriString = uri,
                            mediaRatio = aspectRatioOf(media.width, media.height),
                            onClick = openClick,
                        )
                    } else {
                        ThumbnailTile(
                            fileId = media.thumbFileId,
                            cacheKey = "msg-$chatId-${message.id}-gif-thumb",
                            icon = MovraIcon.Image,
                            label = "GIF",
                            badge = "GIF",
                            onClick = openClick,
                            fitToMedia = true,
                            mediaRatio = aspectRatioOf(media.width, media.height),
                        )
                    }
                }
                is MediaUi.Video -> {
                    val modifier = if (media.isRound) Modifier.size(200.dp) else Modifier
                    if (media.isAnimation) {
                        InlineAnimationTile(
                            uriString = fileUri(media.fileId),
                            fileId = media.fileId,
                            sizeBytes = media.sizeBytes,
                            mimeType = media.mimeType ?: "video/mp4",
                            cacheKey = "msg-$chatId-${message.id}-animation",
                            mediaRatio = aspectRatioOf(media.width, media.height),
                            onClick = openClick,
                        )
                    } else {
                        ThumbnailTile(
                            fileId = media.thumbFileId,
                            cacheKey = "msg-$chatId-${message.id}-video-thumb",
                            icon = MovraIcon.Video,
                            label = if (media.isRound) "Video note" else "Video",
                            badge = MediaMapper.formatDuration(media.durationSec),
                            round = media.isRound,
                            fitToMedia = !media.isRound,
                            mediaRatio = aspectRatioOf(media.width, media.height),
                            showPlay = true,
                            onClick = openClick,
                            modifier = modifier,
                        )
                    }
                }
                is MediaUi.Voice -> MediaRow(
                    icon = MovraIcon.Mic,
                    title = "Voice message",
                    meta = MediaMapper.formatDuration(media.durationSec),
                    downloadButton = if (canDownload && target != null) {
                        {
                            MovraDownloadButton(
                                state = targetState,
                                onClick = footerDownloadClick ?: {},
                                onCancel = { onCancel(target.fileId) },
                            )
                        }
                    } else null,
                )
                is MediaUi.Audio -> MediaRow(
                    icon = MovraIcon.Music,
                    title = media.title ?: "Audio",
                    meta = listOfNotNull(
                        media.performer?.takeIf { it.isNotBlank() },
                        MediaMapper.formatDuration(media.durationSec),
                    ).joinToString(" · "),
                    downloadButton = if (canDownload && target != null) {
                        {
                            MovraDownloadButton(
                                state = targetState,
                                onClick = footerDownloadClick ?: {},
                                onCancel = { onCancel(target.fileId) },
                            )
                        }
                    } else null,
                )
                is MediaUi.Document -> MediaRow(
                    icon = MovraIcon.File,
                    title = media.fileName,
                    meta = listOfNotNull(
                        MediaMapper.formatBytes(media.sizeBytes),
                        media.mimeType?.takeIf { it.isNotBlank() },
                    ).joinToString(" · "),
                    previewFileId = media.thumbFileId,
                    previewKey = "msg-$chatId-${message.id}-doc-preview",
                    downloadButton = if (canDownload && target != null) {
                        {
                            MovraDownloadButton(
                                state = targetState,
                                onClick = footerDownloadClick ?: {},
                                onCancel = { onCancel(target.fileId) },
                            )
                        }
                    } else null,
                )
                is MediaUi.Album -> AlbumGrid(
                    items = media.items,
                    chatId = chatId,
                    canDownload = canDownload,
                    onOpenItem = { item ->
                        onOpenMedia(
                            MediaRequest(
                                fileId = item.fileId,
                                thumbFileId = item.thumbFileId,
                                previewFileIds = emptyList(),
                                mimeType = item.mimeType,
                                fileName = item.fileName,
                                displayName = FileNames.sanitize(
                                    item.fileName,
                                    item.mimeType,
                                    Instant.now(),
                                ),
                                sizeBytes = item.sizeBytes,
                                kind = item.kind,
                                chatId = chatId,
                                messageId = item.messageId,
                                savedUri = savedUri(item.fileId),
                                width = item.width,
                                height = item.height,
                                cacheKey = if (chatId != 0L && item.messageId != 0L) {
                                    "msg-$chatId-${item.messageId}"
                                } else {
                                    "file-${item.fileId}"
                                },
                            ),
                        )
                    },
                )
                is MediaUi.Sticker -> StickerContent(
                    sticker = media,
                    loader = thumbnailLoader,
                    cacheKey = "msg-$chatId-${message.id}-sticker",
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
                    val hasViewer = message.media is MediaUi.Photo ||
                        message.media is MediaUi.Gif ||
                        message.media is MediaUi.Video
                    val isRowMedia = message.media is MediaUi.Voice ||
                        message.media is MediaUi.Audio ||
                        message.media is MediaUi.Document
                    Spacer(modifier = Modifier.size(if (isRowMedia) 6.dp else 10.dp))
                    DownloadFooter(
                        timeLabel = timeLabel,
                        timeColor = secondaryColor,
                        error = targetState?.takeIf { it.status == DownloadStatus.FAILED }?.error,
                        state = if (hasViewer || isRowMedia) null else targetState,
                        showButton = !hasViewer && !isRowMedia,
                        onClick = footerDownloadClick ?: {},
                        onCancel = { target?.let { onCancel(it.fileId) } },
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

@Composable
private fun MediaRow(
    icon: MovraIcon,
    title: String,
    meta: String,
    previewFileId: Int? = null,
    previewKey: String = "",
    downloadButton: (@Composable () -> Unit)? = null,
) {
    val cardShape = RoundedCornerShape(16.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(XSurface)
            .border(0.5.dp, MediaPlateRimColor, cardShape),
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 68.dp)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (downloadButton != null) {
                downloadButton()
            } else if (previewFileId != null) {
                ThumbnailTile(
                    fileId = previewFileId,
                    cacheKey = previewKey,
                    cacheBucket = CacheBucket.DOCUMENT,
                    icon = icon,
                    label = "",
                    modifier = Modifier.size(44.dp),
                )
            } else {
                val wellShape = RoundedCornerShape(12.dp)
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(wellShape)
                        .background(XFill),
                    contentAlignment = Alignment.Center,
                ) {
                    MovraIcon(
                        icon = icon,
                        contentDescription = null,
                        size = 20.dp,
                        tint = XTextPrimary,
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = XTextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (meta.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = XTextSecondary,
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
    chatId: Long,
    canDownload: Boolean,
    onOpenItem: (AlbumItem) -> Unit,
) {
    val maxHeight = mediaMaxHeight()
    val cell: @Composable (AlbumItem, Modifier) -> Unit = { item, cellModifier ->
        AlbumCell(
            item = item,
            chatId = chatId,
            canDownload = canDownload,
            onOpenItem = onOpenItem,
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
    chatId: Long,
    canDownload: Boolean,
    onOpenItem: (AlbumItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.clip(MediaPlateShape)) {
        ThumbnailTile(
            fileId = item.thumbFileId,
            cacheKey = if (chatId != 0L && item.messageId != 0L) {
                "msg-$chatId-${item.messageId}-${item.kind}-thumb"
            } else {
                "file-${item.fileId}-thumb"
            },
            icon = if (item.kind == SaveKind.VIDEO) MovraIcon.Video else MovraIcon.Image,
            label = if (item.kind == SaveKind.VIDEO) "Video" else "Photo",
            showPlay = item.kind == SaveKind.VIDEO,
            onClick = if (canDownload) { { onOpenItem(item) } } else null,
            modifier = Modifier.fillMaxSize(),
        )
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
    showButton: Boolean,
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
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            color = timeColor,
        )
        if (showButton) {
            Spacer(modifier = Modifier.width(10.dp))
            MovraDownloadButton(
                state = state,
                onClick = onClick,
                onCancel = onCancel,
            )
        }
    }
}

@Composable
private fun TimeRow(timeLabel: String, timeColor: Color) {
    Row(
        horizontalArrangement = Arrangement.End,
    ) {
        Text(
            text = timeLabel,
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            color = timeColor,
        )
    }
}

@Composable
private fun ThumbnailTile(
    fileId: Int?,
    cacheKey: String,
    icon: MovraIcon,
    label: String,
    cacheBucket: CacheBucket = CacheBucket.IMAGE,
    modifier: Modifier = Modifier,
    badge: String? = null,
    round: Boolean = false,
    fitToMedia: Boolean = false,
    mediaRatio: Float? = null,
    showPlay: Boolean = false,
    loading: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val shape = if (round) CircleShape else MediaPlateShape
    val context = LocalContext.current
    val model = remember(fileId, cacheKey, cacheBucket) {
        if (fileId != null && fileId > 0) {
            TdImage(
                fileId = fileId,
                cacheKey = cacheKey.ifBlank { "td-image-$fileId" },
                bucket = cacheBucket,
            )
        } else null
    }
    val painter = rememberAsyncImagePainter(
        model = model,
        imageLoader = context.imageLoader,
    )
    val success = painter.state is AsyncImagePainter.State.Success
    val colors = MaterialTheme.colorScheme
    val intrinsic = painter.intrinsicSize
    val painterRatio = if (intrinsic.isSpecified && intrinsic.width > 0f && intrinsic.height > 0f &&
        intrinsic.width.isFinite() && intrinsic.height.isFinite()
    ) {
        intrinsic.width / intrinsic.height
    } else null
    // Size the tile to the media itself: known metadata first, then the
    // decoded thumbnail, so nothing has to be cropped to fit a fixed frame.
    val sizeModifier = if (fitToMedia) {
        val ratio = mediaRatio ?: painterRatio ?: DEFAULT_MEDIA_RATIO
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
            .background(XSurface)
            .border(0.5.dp, MediaPlateRimColor, shape)
            .then(clickModifier)
            .clearAndSetSemantics {
                contentDescription = if (badge != null) "$label, $badge" else label
            },
        contentAlignment = Alignment.Center,
    ) {
        if (model != null) {
            Image(
                painter = painter,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (!success) {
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
        if (loading && !showPlay) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(colors.scrim.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
            ) {
                MovraSpinner(
                    color = Color.White,
                    size = 20.dp,
                    strokeWidth = 2.dp,
                )
            }
        }
        badge?.let {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color.Black.copy(alpha = 0.78f),
                contentColor = XTextPrimary,
                modifier = Modifier
                    .align(if (round) Alignment.BottomCenter else Alignment.BottomEnd)
                    .padding(if (round) 14.dp else 8.dp),
            ) {
                Text(
                    text = it,
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
        if (showPlay) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.65f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.22f), CircleShape),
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

/** Inline looping playback for a downloaded GIF animation (muted, no chrome). */
@OptIn(UnstableApi::class)
@Composable
private fun InlineAnimationTile(
    uriString: String?,
    fileId: Int,
    sizeBytes: Long,
    mimeType: String,
    cacheKey: String,
    mediaRatio: Float?,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val streaming = uriString.isNullOrBlank()
    com.movra.android.ui.rememberVideoCacheLease(cacheKey, streaming)
    val player = remember(uriString, fileId, cacheKey) {
        ExoPlayer.Builder(context).build().apply {
            volume = 0f
            repeatMode = Player.REPEAT_MODE_ONE
            if (!uriString.isNullOrBlank()) {
                val uri = if (uriString.startsWith("/")) Uri.fromFile(File(uriString)) else Uri.parse(uriString)
                setMediaItem(MediaItem.fromUri(uri))
            } else {
                val client = com.movra.android.domain.MediaRuntime.client
                val cache = com.movra.android.domain.MediaRuntime.cache
                if (client != null && cache != null && fileId != 0) {
                    val factory = cache.videoDataSourceFactory(
                        client = client,
                        fileId = fileId,
                        fallbackSizeBytes = sizeBytes,
                        cacheKey = cacheKey,
                    )
                    val source = ProgressiveMediaSource.Factory(factory)
                        .createMediaSource(
                            MediaItem.Builder()
                                .setUri("td://file/$fileId")
                                .setMimeType(mimeType.takeIf { it.isNotBlank() })
                                .build(),
                        )
                    setMediaSource(source)
                }
            }
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(player) {
        onDispose { player.release() }
    }
    val clickModifier = if (onClick != null) {
        Modifier.clickable(role = Role.Button, onClickLabel = "Open", onClick = onClick)
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .fitMedia(mediaRatio ?: DEFAULT_MEDIA_RATIO, mediaMaxHeight())
            .clip(MediaPlateShape)
            .background(Color.Black)
            .border(0.5.dp, MediaPlateRimColor, MediaPlateShape)
            .then(clickModifier),
        contentAlignment = Alignment.Center,
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                TextureView(ctx).apply {
                    isOpaque = true
                    player.setVideoTextureView(this)
                }
            },
            onRelease = { view ->
                runCatching { player.clearVideoTextureView(view) }
            },
        )
    }
}

/** Inline animated playback for a downloaded image/gif file. */
@Composable
private fun AnimatedGifTile(
    uriString: String,
    mediaRatio: Float?,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var drawable by remember(uriString) { mutableStateOf<Drawable?>(null) }
    LaunchedEffect(uriString) {
        val decoded = withContext(Dispatchers.IO) {
            try {
                val source = if (uriString.startsWith("/")) {
                    ImageDecoder.createSource(File(uriString))
                } else {
                    ImageDecoder.createSource(context.contentResolver, Uri.parse(uriString))
                }
                ImageDecoder.decodeDrawable(source)
            } catch (e: Exception) {
                null
            }
        }
        (decoded as? AnimatedImageDrawable)?.start()
        drawable = decoded
    }
    val colors = MaterialTheme.colorScheme
    val clickModifier = if (onClick != null) {
        Modifier.clickable(role = Role.Button, onClickLabel = "Open", onClick = onClick)
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .fitMedia(mediaRatio ?: DEFAULT_MEDIA_RATIO, mediaMaxHeight())
            .clip(MediaPlateShape)
            .background(XSurface)
            .border(0.5.dp, MediaPlateRimColor, MediaPlateShape)
            .then(clickModifier),
        contentAlignment = Alignment.Center,
    ) {
        val current = drawable
        if (current != null) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    ImageView(ctx).apply {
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
                    text = "GIF",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

private const val DEFAULT_MEDIA_RATIO = 4f / 3f
private val MediaPlateShape = RoundedCornerShape(16.dp)
private val MediaPlateRimColor = Color(0xFF2F3336)
private val XSurface = Color(0xFF16181C)
private val XFill = Color(0xFF202327)
private val XTextPrimary = Color(0xFFE7E9EA)
private val XTextSecondary = Color(0xFF71767B)


