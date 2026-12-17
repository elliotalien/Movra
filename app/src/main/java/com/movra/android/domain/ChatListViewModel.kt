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
    val isMuted: Boolean
)

/**
 * Main chat list kept current from TDLib updates. Chats are paged in with
 * `LoadChats` (TDLib replies 404 once every chat is loaded); chats TDLib
 * announced before this view model subscribed are backfilled with `GetChats`.
 */
class ChatListViewModel(private val client: TdClient) : ViewModel() {

    private val itemsById = mutableMapOf<Long, ChatListItem>()
    private val _chats = MutableStateFlow<List<ChatListItem>>(emptyList())
    val chats: StateFlow<List<ChatListItem>> = _chats.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _loadingMore = MutableStateFlow(false)
    val loadingMore: StateFlow<Boolean> = _loadingMore.asStateFlow()

    private var requested = 0
    private var allLoaded = false
    private var loadJob: Job? = null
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
        loadMore()
    }

    /** Loads the next page of chats unless one is in flight or all are loaded. */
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
                backfill(requested)
                _error.value = null
            } catch (e: TdException) {
                _error.value = "Couldn't load chats. Check your connection and retry."
            } finally {
                _loadingMore.value = false
            }
        }
    }

    /** Fetches chats in the loaded range that never reached us as UpdateNewChat. */
    private suspend fun backfill(limit: Int) {
        val ids = client.send<TdApi.Chats>(TdApi.GetChats(TdApi.ChatListMain(), limit)).chatIds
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
        val order = update.positions.mainListOrder() ?: existing.order
        put(
            existing.copy(
                preview = MessagePreview.of(update.lastMessage),
                dateSec = update.lastMessage?.date?.toLong() ?: existing.dateSec,
                order = order
            )
        )
    }

    private fun applyPosition(update: TdApi.UpdateChatPosition) {
        if (update.position.list !is TdApi.ChatListMain) return
        val existing = itemsById[update.chatId] ?: return
        put(existing.copy(order = update.position.order))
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
        _chats.value = sortChats(itemsById.values)
    }

    private fun TdApi.Chat.toListItem(): ChatListItem = ChatListItem(
        chatId = id,
        title = title ?: "",
        preview = MessagePreview.of(lastMessage),
        dateSec = lastMessage?.date?.toLong() ?: 0L,
        order = positions.mainListOrder() ?: 0L,
        isMuted = (notificationSettings?.muteFor ?: 0) > 0
    )

    private fun Array<TdApi.ChatPosition>?.mainListOrder(): Long? =
        this?.firstOrNull { it.list is TdApi.ChatListMain }?.order

    internal companion object {
        const val PAGE_SIZE = 50
        const val PUBLISH_DELAY_MS = 120L
        const val NOT_FOUND = 404

        /** TDLib's order first; chats without a main-list position by recency. */
        fun sortChats(items: Collection<ChatListItem>): List<ChatListItem> =
            items.sortedWith(
                compareByDescending<ChatListItem> { it.order }
                    .thenByDescending { it.dateSec }
                    .thenByDescending { it.chatId }
            )
    }
}
