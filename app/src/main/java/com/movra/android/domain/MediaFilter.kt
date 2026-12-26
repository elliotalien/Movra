package com.movra.android.domain

import org.drinkless.tdlib.TdApi
import java.time.Instant

enum class MediaFilter(val label: String) {
    ALL("All"),
    PHOTOS("Photos"),
    VIDEOS("Videos"),
    AUDIO("Audio"),
    FILES("Files"),
}

fun ChatMessageUi.matchesFilter(filter: MediaFilter): Boolean = when (filter) {
    MediaFilter.ALL -> true
    MediaFilter.PHOTOS ->
        media is MediaUi.Photo ||
            media is MediaUi.Gif ||
            (media is MediaUi.Album && media.items.any { it.kind == SaveKind.IMAGE })
    MediaFilter.VIDEOS ->
        media is MediaUi.Video ||
            (media is MediaUi.Album && media.items.any { it.kind == SaveKind.VIDEO })
    MediaFilter.AUDIO -> media is MediaUi.Voice || media is MediaUi.Audio
    MediaFilter.FILES -> media is MediaUi.Document
}

data class DownloadTargetSpec(
    val chatId: Long,
    val messageId: Long,
    val fileId: Int,
    val displayName: String,
    val mimeType: String,
    val kind: SaveKind,
)

fun extractDownloadTarget(
    chatId: Long,
    message: TdApi.Message,
    now: Instant = Instant.now(),
): DownloadTargetSpec? {
    val media = message.content?.let { MediaMapper.map(it) } ?: return null
    return when (media) {
        is MediaUi.Photo -> DownloadTargetSpec(
            chatId = chatId,
            messageId = message.id,
            fileId = media.fullFileId,
            displayName = FileNames.sanitize(null, "image/jpeg", now),
            mimeType = "image/jpeg",
            kind = SaveKind.IMAGE,
        )
        is MediaUi.Video -> {
            val mime = media.mimeType ?: "video/mp4"
            DownloadTargetSpec(
                chatId = chatId,
                messageId = message.id,
                fileId = media.fileId,
                displayName = FileNames.sanitize(media.fileName, mime, now),
                mimeType = mime,
                kind = SaveKind.VIDEO,
            )
        }
        is MediaUi.Voice -> {
            val mime = media.mimeType ?: "audio/ogg"
            DownloadTargetSpec(
                chatId = chatId,
                messageId = message.id,
                fileId = media.fileId,
                displayName = FileNames.sanitize(null, mime, now),
                mimeType = mime,
                kind = SaveKind.AUDIO,
            )
        }
        is MediaUi.Audio -> {
            val mime = media.mimeType ?: "audio/mpeg"
            DownloadTargetSpec(
                chatId = chatId,
                messageId = message.id,
                fileId = media.fileId,
                displayName = FileNames.sanitize(media.title, mime, now),
                mimeType = mime,
                kind = SaveKind.AUDIO,
            )
        }
        is MediaUi.Document -> {
            val mime = media.mimeType ?: "application/octet-stream"
            DownloadTargetSpec(
                chatId = chatId,
                messageId = message.id,
                fileId = media.fileId,
                displayName = FileNames.sanitize(media.fileName, mime, now),
                mimeType = mime,
                kind = SaveKind.DOCUMENT,
            )
        }
        is MediaUi.Gif -> {
            val mime = media.mimeType
            DownloadTargetSpec(
                chatId = chatId,
                messageId = message.id,
                fileId = media.fileId,
                displayName = FileNames.sanitize(media.fileName, mime, now),
                mimeType = mime,
                kind = SaveKind.IMAGE,
            )
        }
        else -> null
    }
}
