package com.movra.android.domain

import com.movra.android.data.AutoDownloadPrefs
import com.movra.android.td.TdClient
import kotlinx.coroutines.flow.StateFlow
import org.drinkless.tdlib.TdApi

/**
 * Automatically enqueues new incoming media messages for chats explicitly
 * opted in by the user. Never backfills old history when toggled on.
 */
class AutoDownloader(
    private val client: TdClient,
    private val downloadManager: DownloadManager,
    private val prefs: StateFlow<AutoDownloadPrefs>,
) {
    suspend fun observe() {
        client.updates.collect { update ->
            if (update is TdApi.UpdateNewMessage) {
                handleMessage(update.message)
            }
        }
    }

    internal fun handleMessage(message: TdApi.Message) {
        val current = prefs.value
        if (!current.isChatEnabled(message.chatId)) return
        val media = message.content?.let { MediaMapper.map(it) } ?: return
        val request = buildRequest(message.chatId, message.id, media, current) ?: return
        downloadManager.enqueue(
            chatId = request.chatId,
            messageId = request.messageId,
            fileId = request.fileId,
            displayName = request.displayName,
            mimeType = request.mimeType,
            kind = request.kind,
        )
    }

    private fun buildRequest(
        chatId: Long,
        messageId: Long,
        media: MediaUi,
        prefs: AutoDownloadPrefs,
    ): MediaRequest? = when (media) {
        is MediaUi.Photo -> if (prefs.photos) {
            MediaRequest(
                chatId = chatId,
                messageId = messageId,
                fileId = media.fullFileId,
                displayName = "photo_$messageId.jpg",
                mimeType = "image/jpeg",
                kind = SaveKind.IMAGE,
            )
        } else {
            null
        }
        is MediaUi.Gif -> if (prefs.photos) {
            MediaRequest(
                chatId = chatId,
                messageId = messageId,
                fileId = media.fileId,
                displayName = media.fileName?.takeIf { it.isNotBlank() } ?: "gif_$messageId.gif",
                mimeType = media.mimeType.ifBlank { "image/gif" },
                kind = SaveKind.IMAGE,
            )
        } else {
            null
        }
        is MediaUi.Video -> if (prefs.videos) {
            MediaRequest(
                chatId = chatId,
                messageId = messageId,
                fileId = media.fileId,
                displayName = media.fileName?.takeIf { it.isNotBlank() } ?: "video_$messageId.mp4",
                mimeType = media.mimeType?.takeIf { it.isNotBlank() } ?: "video/mp4",
                kind = SaveKind.VIDEO,
            )
        } else {
            null
        }
        is MediaUi.Voice -> if (prefs.audio) {
            MediaRequest(
                chatId = chatId,
                messageId = messageId,
                fileId = media.fileId,
                displayName = "voice_$messageId.ogg",
                mimeType = media.mimeType?.takeIf { it.isNotBlank() } ?: "audio/ogg",
                kind = SaveKind.AUDIO,
            )
        } else {
            null
        }
        is MediaUi.Audio -> if (prefs.audio) {
            MediaRequest(
                chatId = chatId,
                messageId = messageId,
                fileId = media.fileId,
                displayName = media.title?.takeIf { it.isNotBlank() } ?: "audio_$messageId.mp3",
                mimeType = media.mimeType?.takeIf { it.isNotBlank() } ?: "audio/mpeg",
                kind = SaveKind.AUDIO,
            )
        } else {
            null
        }
        is MediaUi.Document -> if (prefs.files) {
            MediaRequest(
                chatId = chatId,
                messageId = messageId,
                fileId = media.fileId,
                displayName = media.fileName.ifBlank { "file_$messageId" },
                mimeType = media.mimeType?.takeIf { it.isNotBlank() } ?: "application/octet-stream",
                kind = SaveKind.DOCUMENT,
            )
        } else {
            null
        }
        is MediaUi.Album, is MediaUi.Sticker, MediaUi.Unsupported -> null
    }
}
