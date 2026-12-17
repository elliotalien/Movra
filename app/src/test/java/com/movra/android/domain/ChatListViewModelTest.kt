package com.movra.android.domain

import com.movra.android.td.TdClient
import com.movra.android.td.TdException
import com.movra.android.td.TdNative
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.drinkless.tdlib.TdApi
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChatListViewModelTest {

    /** Main list holds chats 1..[total], ordered by id; LoadChats pages them in. */
    private class ListClient(scope: CoroutineScope, val total: Int) :
        TdClient(TdNative { _, r -> r(TdApi.Ok()) }, scope) {
        var loaded = 0
        val loadQueries = mutableListOf<TdApi.LoadChats>()

        override suspend fun <T : TdApi.Object> send(query: TdApi.Object): T {
            @Suppress("UNCHECKED_CAST")
            return when (query) {
                is TdApi.LoadChats -> {
                    loadQueries += query
                    if (loaded >= total) throw TdException(404, "Not Found")
                    loaded = minOf(total, loaded + query.limit)
                    TdApi.Ok()
                }
                is TdApi.GetChats -> {
                    val ids = (total downTo 1).take(minOf(loaded, query.limit)).map { it.toLong() }
                    TdApi.Chats(ids.size, ids.toLongArray())
                }
                is TdApi.GetChat -> chat(query.chatId)
                else -> TdApi.Ok()
            } as T
        }

        fun chat(id: Long) = TdApi.Chat().apply {
            this.id = id
            title = "Chat $id"
            positions = arrayOf(TdApi.ChatPosition(TdApi.ChatListMain(), id * 10, false, null))
        }
    }

    private val main = StandardTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(main)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun pagesThroughEveryChatAndStopsAt404() = runTest(main) {
        val client = ListClient(CoroutineScope(main), total = 120)
        val vm = ChatListViewModel(client)

        vm.load()
        advanceUntilIdle()
        assertEquals(ChatListViewModel.PAGE_SIZE, vm.chats.value.size)

        vm.loadMore()
        advanceUntilIdle()
        vm.loadMore()
        advanceUntilIdle()
        assertEquals(120, vm.chats.value.size)
        assertEquals((120L downTo 1L).toList(), vm.chats.value.map { it.chatId })

        vm.loadMore() // all loaded: TDLib answered 404
        advanceUntilIdle()
        val queries = client.loadQueries.size
        vm.loadMore()
        advanceUntilIdle()
        assertEquals(queries, client.loadQueries.size)
    }

    @Test
    fun burstOfUpdatesIsPublishedOnce() = runTest(main) {
        val client = ListClient(CoroutineScope(main), total = 0)
        val vm = ChatListViewModel(client)
        advanceUntilIdle()
        var emissions = 0
        val job = backgroundScope.launch { vm.chats.collect { emissions++ } }
        advanceUntilIdle()
        val before = emissions

        repeat(300) { client.emitUpdate(TdApi.UpdateNewChat(client.chat(it + 1L))) }
        advanceUntilIdle()

        assertEquals(300, vm.chats.value.size)
        assertEquals(before + 1, emissions)
        job.cancel()
    }

    @Test
    fun chatsWithoutPositionSortByRecency() {
        val sorted = ChatListViewModel.sortChats(
            listOf(
                ChatListItem(1, "a", "", dateSec = 50, order = 0, isMuted = false),
                ChatListItem(2, "b", "", dateSec = 10, order = 900, isMuted = false),
                ChatListItem(3, "c", "", dateSec = 99, order = 0, isMuted = false),
            )
        )
        assertEquals(listOf(2L, 3L, 1L), sorted.map { it.chatId })
    }
}
