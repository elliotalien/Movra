package com.movra.android.domain

import com.movra.android.td.TdClient
import org.drinkless.tdlib.TdApi

/** Watches incoming messages and auto-enqueues media from user-selected chats. */
class AutoDownloadWatcher(
    private val client: TdClient,
    private val downloadManager: DownloadManager,
    private val enabledChatIds: () -> Set<Long>,
) {
    suspend fun watch() {
        client.updates.collect { update ->
            if (update !is TdApi.UpdateNewMessage) return@collect
            val message = update.message
            if (message.chatId !in enabledChatIds()) return@collect
            val target = extractDownloadTarget(message.chatId, message) ?: return@collect
            if (downloadManager.savedUri(target.chatId, target.messageId, target.fileId) != null) {
                return@collect
            }
            downloadManager.enqueue(
                chatId = target.chatId,
                messageId = target.messageId,
                fileId = target.fileId,
                displayName = target.displayName,
                mimeType = target.mimeType,
                kind = target.kind,
            )
        }
    }
}
