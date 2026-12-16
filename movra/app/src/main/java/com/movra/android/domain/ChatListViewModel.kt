package com.movra.android.domain

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.movra.android.td.TdClient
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

class ChatListViewModel(private val client: TdClient) : ViewModel() {

    private val itemsById = mutableMapOf<Long, ChatListItem>()
    private val _chats = MutableStateFlow<List<ChatListItem>>(emptyList())
    val chats: StateFlow<List<ChatListItem>> = _chats.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    init {
        viewModelScope.launch {
            client.updates.collect { update ->
                when (update) {
                    is TdApi.UpdateNewChat -> upsert(update.chat.toListItem())
                    is TdApi.UpdateChatLastMessage -> applyLastMessage(update)
                    is TdApi.UpdateChatPosition -> applyPosition(update)
                    is TdApi.UpdateChatTitle -> itemsById[update.chatId]?.let { existing ->
                        upsert(existing.copy(title = update.title))
                    }
                    else -> Unit
                }
            }
        }
    }

    /** Loads the first page of main chats; updates keep the list current. */
    fun load() {
        viewModelScope.launch {
            try {
                val result = client.send<TdApi.Chats>(
                    TdApi.GetChats(TdApi.ChatListMain(), PAGE_SIZE)
                )
                result.chatIds?.forEach { chatId ->
                    try {
                        val chat = client.send<TdApi.Chat>(TdApi.GetChat(chatId))
                        upsert(chat.toListItem())
                    } catch (e: Exception) {
                        // A single vanished chat must not empty the whole list.
                    }
                }
                _error.value = null
            } catch (e: Exception) {
                _error.value = "Couldn't load chats. Check your connection and retry."
            }
        }
    }

    private fun applyLastMessage(update: TdApi.UpdateChatLastMessage) {
        val existing = itemsById[update.chatId] ?: return
        val order = update.positions.mainListOrder() ?: existing.order
        upsert(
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
        upsert(existing.copy(order = update.position.order))
    }

    private fun upsert(item: ChatListItem) {
        itemsById[item.chatId] = item
        _chats.value = itemsById.values.sortedByDescending { it.order }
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

    private companion object {
        const val PAGE_SIZE = 100
    }
}
