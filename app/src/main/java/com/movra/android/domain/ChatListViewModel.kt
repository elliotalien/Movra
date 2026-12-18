package com.movra.android.domain

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.movra.android.td.TdClient
import com.movra.android.td.TdException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi

data class ChatListItem(
    val chatId: Long,
    val title: String,
    val preview: String,
    val dateSec: Long,
    val order: Long,
    val isMuted: Boolean,
    val isArchived: Boolean = false,
    val photoFileId: Int? = null,
    val photoCacheKey: String? = null
)

/**
 * Chat lists kept current from TDLib updates. The main list is paged in with
 * `LoadChats` (TDLib replies 404 once every chat is loaded); the archive list
 * is loaded in full on refresh because it is normally small. Chats TDLib
 * announced before this view model subscribed are backfilled with `GetChats`.
 */
class ChatListViewModel(private val client: TdClient) : ViewModel() {

    private val itemsById = mutableMapOf<Long, ChatListItem>()
    private val _chats = MutableStateFlow<List<ChatListItem>>(emptyList())
    val chats: StateFlow<List<ChatListItem>> = _chats.asStateFlow()

    private val _archivedChats = MutableStateFlow<List<ChatListItem>>(emptyList())
    val archivedChats: StateFlow<List<ChatListItem>> = _archivedChats.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _loadingMore = MutableStateFlow(false)
    val loadingMore: StateFlow<Boolean> = _loadingMore.asStateFlow()

    private var requested = 0
    private var allLoaded = false
    private var loadJob: Job? = null
    private var archiveJob: Job? = null
    private var publishJob: Job? = null

    init {
        viewModelScope.launch {
            client.updates.collect { update ->
                when (update) {
                    is TdApi.UpdateNewChat -> put(update.chat.toListItem())
                    is TdApi.UpdateChatLastMessage -> applyLastMessage(update)
                    is TdApi.UpdateChatPosition -> applyPosition(update)
                    is TdApi.UpdateChatTitle -> itemsById[update.chatId]?.let { existing ->
                        put(existing.copy(title = update.title))
                    }
                    is TdApi.UpdateChatPhoto -> itemsById[update.chatId]?.let { existing ->
                        val photo = update.photo
                        val fileId = photo?.small?.id?.takeIf { it > 0 }
                        put(
                            existing.copy(
                                photoFileId = fileId,
                                photoCacheKey = photoCacheKey(existing.chatId, photo)
                            )
                        )
                    }
                    else -> Unit
                }
            }
        }
    }

    /** (Re)loads from the top of the list; safe to call repeatedly. */
    fun load() {
        requested = 0
        allLoaded = false
        loadJob?.cancel()
        loadJob = null
        loadArchived()
        loadMore()
    }

    /** Loads the next page of main chats unless one is in flight or all are loaded. */
    fun loadMore() {
        if (allLoaded || loadJob?.isActive == true) return
        loadJob = viewModelScope.launch {
            _loadingMore.value = true
            try {
                try {
                    client.send<TdApi.Ok>(TdApi.LoadChats(TdApi.ChatListMain(), PAGE_SIZE))
                } catch (e: TdException) {
                    if (e.errorCode == NOT_FOUND) allLoaded = true else throw e
                }
                requested += PAGE_SIZE
                backfill(TdApi.ChatListMain(), requested)
                _error.value = null
            } catch (e: TdException) {
                _error.value = "Couldn't load chats. Check your connection and retry."
            } finally {
                _loadingMore.value = false
            }
        }
    }

    /** Loads every archived chat; a failure here must not hide the main list. */
    private fun loadArchived() {
        archiveJob?.cancel()
        archiveJob = viewModelScope.launch {
            try {
                var limit = 0
                while (true) {
                    try {
                        client.send<TdApi.Ok>(TdApi.LoadChats(TdApi.ChatListArchive(), PAGE_SIZE))
                    } catch (e: TdException) {
                        if (e.errorCode == NOT_FOUND) break else throw e
                    }
                    limit += PAGE_SIZE
                }
                if (limit > 0) backfill(TdApi.ChatListArchive(), limit)
            } catch (e: TdException) {
                // Archive is secondary: keep whatever main list loaded.
            }
        }
    }

    /** Fetches chats in the loaded range that never reached us as UpdateNewChat. */
    private suspend fun backfill(list: TdApi.ChatList, limit: Int) {
        val ids = client.send<TdApi.Chats>(TdApi.GetChats(list, limit)).chatIds
            ?: return
        val missing = ids.filter { it !in itemsById }
        if (missing.isEmpty()) return
        val fetched = missing.map { chatId ->
            viewModelScope.async {
                try {
                    client.send<TdApi.Chat>(TdApi.GetChat(chatId))
                } catch (e: TdException) {
                    null // A single vanished chat must not empty the whole list.
                }
            }
        }.awaitAll()
        fetched.filterNotNull().forEach { chat ->
            if (chat.id !in itemsById) itemsById[chat.id] = chat.toListItem()
        }
        publishNow()
    }

    private fun applyLastMessage(update: TdApi.UpdateChatLastMessage) {
        val existing = itemsById[update.chatId] ?: return
        val archivedOrder = update.positions.archiveOrderOrNull()
        val mainOrder = update.positions.mainOrderOrNull()
        val isArchived = when {
            archivedOrder != null && mainOrder == null -> true
            mainOrder != null && archivedOrder == null -> false
            else -> existing.isArchived
        }
        val order = (if (isArchived) archivedOrder else mainOrder) ?: existing.order
        put(
            existing.copy(
                preview = MessagePreview.of(update.lastMessage),
                dateSec = update.lastMessage?.date?.toLong() ?: existing.dateSec,
                order = order,
                isArchived = isArchived
            )
        )
    }

    private fun applyPosition(update: TdApi.UpdateChatPosition) {
        val existing = itemsById[update.chatId] ?: return
        val order = update.position.order
        when (update.position.list) {
            is TdApi.ChatListMain -> {
                if (order == 0L) {
                    if (!existing.isArchived) put(existing.copy(order = 0L))
                } else {
                    put(existing.copy(order = order, isArchived = false))
                }
            }
            is TdApi.ChatListArchive -> {
                if (order == 0L) {
                    // Unarchived: keep it visible in the main list until its
                    // main-list position arrives.
                    if (existing.isArchived) put(existing.copy(order = 0L, isArchived = false))
                } else {
                    put(existing.copy(order = order, isArchived = true))
                }
            }
            else -> Unit
        }
    }

    private fun put(item: ChatListItem) {
        itemsById[item.chatId] = item
        schedulePublish()
    }

    /**
     * TDLib sends bursts of hundreds of updates (startup, scrolling, active
     * groups). Coalesce them so the list is sorted and recomposed at most a
     * few times per second instead of once per update.
     */
    private fun schedulePublish() {
        if (publishJob?.isActive == true) return
        publishJob = viewModelScope.launch {
            delay(PUBLISH_DELAY_MS)
            publishNow()
        }
    }

    private fun publishNow() {
        publishJob?.cancel()
        publishJob = null
        val all = itemsById.values
        _chats.value = sortChats(all.filter { !it.isArchived })
        _archivedChats.value = sortChats(all.filter { it.isArchived })
    }

    private fun TdApi.Chat.toListItem(): ChatListItem {
        val archivedOrder = positions.archiveOrderOrNull()
        val isArchived = archivedOrder != null
        return ChatListItem(
            chatId = id,
            title = title ?: "",
            preview = MessagePreview.of(lastMessage),
            dateSec = lastMessage?.date?.toLong() ?: 0L,
            order = if (isArchived) archivedOrder!! else positions.mainOrderOrNull() ?: 0L,
            isMuted = (notificationSettings?.muteFor ?: 0) > 0,
            isArchived = isArchived,
            photoFileId = photo?.small?.id?.takeIf { it > 0 },
            photoCacheKey = photoCacheKey(id, photo)
        )
    }

    private fun photoCacheKey(chatId: Long, photo: TdApi.ChatPhotoInfo?): String? {
        val small = photo?.small ?: return null
        if (small.id <= 0) return null
        val unique = small.remote?.uniqueId
        return if (!unique.isNullOrBlank()) "chat-photo-$unique" else "chat-photo-$chatId-${small.id}"
    }

    private fun Array<TdApi.ChatPosition>?.mainOrderOrNull(): Long? =
        this?.firstOrNull { it.list is TdApi.ChatListMain }?.order?.takeIf { it != 0L }

    private fun Array<TdApi.ChatPosition>?.archiveOrderOrNull(): Long? =
        this?.firstOrNull { it.list is TdApi.ChatListArchive }?.order?.takeIf { it != 0L }

    internal companion object {
        const val PAGE_SIZE = 50
        const val PUBLISH_DELAY_MS = 120L
        const val NOT_FOUND = 404

        /** TDLib's order first; chats without a list position by recency. */
        fun sortChats(items: Collection<ChatListItem>): List<ChatListItem> =
            items.sortedWith(
                compareByDescending<ChatListItem> { it.order }
                    .thenByDescending { it.dateSec }
                    .thenByDescending { it.chatId }
            )
    }
}
