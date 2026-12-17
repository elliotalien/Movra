package com.movra.android.domain

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.movra.android.td.TdClient
import com.movra.android.td.TdException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi

data class ChatMessageUi(
    val id: Long,
    val dateSec: Long,
    val isOutgoing: Boolean,
    val text: String?,
    val media: MediaUi?
)

private fun TdApi.Message.toUi(): ChatMessageUi = ChatMessageUi(
    id = id,
    dateSec = date.toLong(),
    isOutgoing = isOutgoing,
    text = (content as? TdApi.MessageText)?.text?.text ?: captionText(content),
    media = content?.let { MediaMapper.map(it) }
)

private fun captionText(content: TdApi.MessageContent?): String? {
    val caption = when (content) {
        is TdApi.MessagePhoto -> content.caption?.text
        is TdApi.MessageVideo -> content.caption?.text
        is TdApi.MessageAnimation -> content.caption?.text
        is TdApi.MessageDocument -> content.caption?.text
        is TdApi.MessageAudio -> content.caption?.text
        is TdApi.MessageVoiceNote -> content.caption?.text
        else -> null
    }
    return caption?.takeIf { it.isNotBlank() }
}

/**
 * Converts raw messages (any order) into display order, collapsing runs of
 * messages that share a non-zero `mediaAlbumId` into a single album entry.
 */
internal fun groupAlbumMessages(messages: List<TdApi.Message>): List<ChatMessageUi> {
    val sorted = messages.distinctBy { it.id }.sortedBy { it.id }
    val out = mutableListOf<ChatMessageUi>()
    var i = 0
    while (i < sorted.size) {
        val albumId = sorted[i].mediaAlbumId
        if (albumId == 0L) {
            out += sorted[i].toUi()
            i++
            continue
        }
        val group = sorted.drop(i).takeWhile { it.mediaAlbumId == albumId }
        if (group.size == 1) {
            out += group[0].toUi()
        } else {
            val items = group.mapNotNull { message ->
                when (val media = message.content?.let { MediaMapper.map(it) }) {
                    is MediaUi.Photo -> AlbumItem(
                        message.id, media.fullFileId, media.thumbFileId, "image/jpeg", SaveKind.IMAGE,
                        media.width, media.height
                    )
                    is MediaUi.Video -> AlbumItem(
                        message.id, media.fileId, media.thumbFileId,
                        media.mimeType ?: "video/mp4", SaveKind.VIDEO,
                        media.width, media.height
                    )
                    else -> null
                }
            }
            val base = group.first().toUi()
            out += if (items.isEmpty()) base else base.copy(media = MediaUi.Album(items))
        }
        i += group.size
    }
    return out
}

class ChatViewModel(
    private val client: TdClient,
    val chatId: Long,
    val downloadManager: DownloadManager
) : ViewModel() {

    private val _messages = MutableStateFlow<List<ChatMessageUi>>(emptyList())
    val messages: StateFlow<List<ChatMessageUi>> = _messages.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    val thumbnailLoader = ThumbnailLoader(client, viewModelScope)

    private val rawMessages = mutableMapOf<Long, TdApi.Message>()

    private fun publish() {
        _messages.value = groupAlbumMessages(rawMessages.values.toList())
    }

    fun reload() {
        initialLoaded = false
        rawMessages.clear()
        publish()
        loadInitial()
    }

    private var initialLoaded = false
    private var loadingOlder = false

    init {
        downloadManager.onMessageRefreshed = { _, messageId -> refreshMessage(messageId) }
        viewModelScope.launch {
            client.updates.collect { update ->
                if (update is TdApi.UpdateNewMessage && update.message.chatId == chatId) {
                    append(update.message)
                }
            }
        }
    }

    /** Re-fetches a message after its file reference expired; republishes its bubble. */
    fun refreshMessage(messageId: Long) {
        viewModelScope.launch {
            try {
                val message = client.send<TdApi.Message>(TdApi.GetMessage(chatId, messageId))
                rawMessages[message.id] = message
                publish()
            } catch (e: TdException) {
                // Bubble keeps its stale media; retry remains available on tap.
            }
        }
    }

    fun loadInitial() {
        if (initialLoaded) return
        initialLoaded = true
        viewModelScope.launch {
            try {
                val result = client.send<TdApi.Messages>(
                    TdApi.GetChatHistory(chatId, 0L, 0, PAGE_SIZE, false)
                )
                result.messages.toList().forEach { rawMessages[it.id] = it }
                _error.value = null
                publish()
            } catch (e: TdException) {
                _error.value = "Couldn't load messages. Check your connection and retry."
            }
        }
    }

    fun loadOlder() {
        if (loadingOlder) return
        val oldestId = rawMessages.keys.minOrNull() ?: return
        loadingOlder = true
        viewModelScope.launch {
            try {
                val result = client.send<TdApi.Messages>(
                    TdApi.GetChatHistory(chatId, oldestId, 0, PAGE_SIZE, false)
                )
                result.messages.toList().forEach { rawMessages[it.id] = it }
                _error.value = null
                publish()
            } catch (e: TdException) {
                _error.value = "Couldn't load older messages. Reach the top again to retry."
            } finally {
                loadingOlder = false
            }
        }
    }

    private fun append(message: TdApi.Message) {
        if (rawMessages.containsKey(message.id)) return
        rawMessages[message.id] = message
        publish()
    }

    private companion object {
        const val PAGE_SIZE = 50
    }
}
