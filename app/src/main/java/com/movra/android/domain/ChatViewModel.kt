package com.movra.android.domain

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.movra.android.td.TdClient
import com.movra.android.td.TdException
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi

data class ChatMediaCounts(
    val photos: Int = 0,
    val videos: Int = 0,
    val audio: Int = 0,
    val files: Int = 0,
) {
    val total: Int get() = photos + videos + audio + files

    fun countFor(filter: MediaFilter): Int = when (filter) {
        MediaFilter.ALL -> total
        MediaFilter.PHOTOS -> photos
        MediaFilter.VIDEOS -> videos
        MediaFilter.AUDIO -> audio
        MediaFilter.FILES -> files
    }
}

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
                        media.width, media.height,
                        fileName = media.fileName,
                        sizeBytes = media.sizeBytes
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

    /** True once TDLib has no messages older than the oldest one shown. */
    private val _reachedStart = MutableStateFlow(false)
    val reachedStart: StateFlow<Boolean> = _reachedStart.asStateFlow()

    private val _mediaCounts = MutableStateFlow<ChatMediaCounts?>(null)
    val mediaCounts: StateFlow<ChatMediaCounts?> = _mediaCounts.asStateFlow()

    val thumbnailLoader = ThumbnailLoader(client, viewModelScope)

    private val rawMessages = mutableMapOf<Long, TdApi.Message>()
    private val refreshHandler: (Long, Long) -> Unit = { _, messageId -> refreshMessage(messageId) }

    private fun publish() {
        _messages.value = groupAlbumMessages(rawMessages.values.toList())
    }

    fun reload() {
        initialLoaded = false
        rawMessages.clear()
        _reachedStart.value = false
        _mediaCounts.value = null
        publish()
        loadInitial()
    }

    private var initialLoaded = false
    private var loadingOlder = false

    init {
        // Opening the chat tells TDLib to keep its messages and updates current.
        client.post(TdApi.OpenChat(chatId))
        downloadManager.onMessageRefreshed = refreshHandler
        viewModelScope.launch {
            client.updates.collect { update -> onUpdate(update) }
        }
    }

    private fun onUpdate(update: TdApi.Update) {
        when (update) {
            is TdApi.UpdateNewMessage -> if (update.message.chatId == chatId) append(update.message)
            is TdApi.UpdateMessageSendSucceeded -> if (update.message.chatId == chatId) {
                rawMessages.remove(update.oldMessageId)
                rawMessages[update.message.id] = update.message
                publish()
            }
            is TdApi.UpdateMessageContent -> if (update.chatId == chatId) {
                rawMessages[update.messageId]?.let { message ->
                    message.content = update.newContent
                    publish()
                }
            }
            is TdApi.UpdateDeleteMessages -> if (update.chatId == chatId && update.isPermanent) {
                var removed = false
                update.messageIds.forEach { removed = rawMessages.remove(it) != null || removed }
                if (removed) publish()
            }
            else -> Unit
        }
    }

    override fun onCleared() {
        client.post(TdApi.CloseChat(chatId))
        if (downloadManager.onMessageRefreshed === refreshHandler) {
            downloadManager.onMessageRefreshed = null
        }
        super.onCleared()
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
        loadingOlder = true
        loadMediaCounts()
        viewModelScope.launch {
            try {
                fetchHistory(fromMessageId = 0L)
                _error.value = null
            } catch (e: TdException) {
                _error.value = "Couldn't load messages. Check your connection and retry."
            } finally {
                loadingOlder = false
            }
        }
    }

    /**
     * Queries TDLib for exact server-side media counts across channels, groups,
     * supergroups, and direct messages without downloading message history.
     */
    private fun loadMediaCounts() {
        viewModelScope.launch {
            val photosDef = async { fetchCount(TdApi.SearchMessagesFilterPhoto()) }
            val videosDef = async { fetchCount(TdApi.SearchMessagesFilterVideo()) }
            val audioDef = async { fetchCount(TdApi.SearchMessagesFilterAudio()) }
            val voiceDef = async { fetchCount(TdApi.SearchMessagesFilterVoiceNote()) }
            val filesDef = async { fetchCount(TdApi.SearchMessagesFilterDocument()) }

            val results = listOf(
                photosDef.await(),
                videosDef.await(),
                audioDef.await(),
                voiceDef.await(),
                filesDef.await(),
            )
            if (results.all { it == null }) return@launch
            _mediaCounts.value = ChatMediaCounts(
                photos = results[0] ?: 0,
                videos = results[1] ?: 0,
                audio = (results[2] ?: 0) + (results[3] ?: 0),
                files = results[4] ?: 0,
            )
        }
    }

    private suspend fun fetchCount(filter: TdApi.SearchMessagesFilter): Int? = try {
        client.send<TdApi.Count>(
            TdApi.GetChatMessageCount(chatId, null, filter, false)
        ).count.coerceAtLeast(0)
    } catch (_: TdException) {
        null
    }

    fun loadOlder() {
        if (loadingOlder || _reachedStart.value) return
        val oldestId = rawMessages.keys.minOrNull() ?: return
        loadingOlder = true
        viewModelScope.launch {
            try {
                fetchHistory(fromMessageId = oldestId)
                _error.value = null
            } catch (e: TdException) {
                _error.value = "Couldn't load older messages. Reach the top again to retry."
            } finally {
                loadingOlder = false
            }
        }
    }

    /**
     * TDLib answers GetChatHistory with whatever it has at hand: often a
     * single message when the chat is not cached yet. Keep asking from the
     * oldest message received until a full page arrived or TDLib returns
     * nothing, which means the start of the chat was reached.
     */
    private suspend fun fetchHistory(fromMessageId: Long) {
        var from = fromMessageId
        var received = 0
        var attempts = 0
        while (received < PAGE_SIZE && attempts < MAX_ATTEMPTS) {
            attempts++
            val result = client.send<TdApi.Messages>(
                TdApi.GetChatHistory(chatId, from, 0, PAGE_SIZE, false)
            )
            // TDLib may put nulls in this array for messages it can't return.
            val page = result.messages.orEmpty().filterNotNull().filter { it.id != from }
            if (page.isEmpty()) {
                _reachedStart.value = true
                break
            }
            page.forEach { rawMessages[it.id] = it }
            received += page.size
            publish()
            from = page.minOf { it.id }
        }
    }

    private fun append(message: TdApi.Message) {
        if (rawMessages.containsKey(message.id)) return
        rawMessages[message.id] = message
        publish()
    }

    private companion object {
        const val PAGE_SIZE = 50
        const val MAX_ATTEMPTS = 5
    }
}
