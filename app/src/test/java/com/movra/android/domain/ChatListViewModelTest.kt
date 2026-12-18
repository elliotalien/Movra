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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChatListViewModelTest {

    /**
     * Main list holds chats 1..[total], archive list holds chats
     * [ARCHIVE_ID_BASE]+1..[ARCHIVE_ID_BASE]+[archivedTotal], ordered by id;
     * LoadChats pages each list in.
     */
    private class ListClient(
        scope: CoroutineScope,
        val total: Int,
        val archivedTotal: Int = 0,
    ) : TdClient(TdNative { _, r -> r(TdApi.Ok()) }, scope) {
        var loaded = 0
        var archivedLoaded = 0
        val loadQueries = mutableListOf<TdApi.LoadChats>()

        override suspend fun <T : TdApi.Object> send(query: TdApi.Object): T {
            @Suppress("UNCHECKED_CAST")
            return when (query) {
                is TdApi.LoadChats -> {
                    loadQueries += query
                    when (query.chatList) {
                        is TdApi.ChatListArchive -> {
                            if (archivedLoaded >= archivedTotal) throw TdException(404, "Not Found")
                            archivedLoaded = minOf(archivedTotal, archivedLoaded + query.limit)
                        }
                        else -> {
                            if (loaded >= total) throw TdException(404, "Not Found")
                            loaded = minOf(total, loaded + query.limit)
                        }
                    }
                    TdApi.Ok()
                }
                is TdApi.GetChats -> when (query.chatList) {
                    is TdApi.ChatListArchive -> {
                        val ids = (archivedTotal downTo 1)
                            .take(minOf(archivedLoaded, query.limit))
                            .map { ARCHIVE_ID_BASE + it.toLong() }
                        TdApi.Chats(ids.size, ids.toLongArray())
                    }
                    else -> {
                        val ids = (total downTo 1).take(minOf(loaded, query.limit)).map { it.toLong() }
                        TdApi.Chats(ids.size, ids.toLongArray())
                    }
                }
                is TdApi.GetChat -> chat(query.chatId)
                else -> TdApi.Ok()
            } as T
        }

        fun chat(id: Long): TdApi.Chat {
            val list: TdApi.ChatList = if (id >= ARCHIVE_ID_BASE) TdApi.ChatListArchive() else TdApi.ChatListMain()
            return TdApi.Chat().apply {
                this.id = id
                title = "Chat $id"
                positions = arrayOf(TdApi.ChatPosition(list, id * 10, false, null))
            }
        }

        companion object {
            const val ARCHIVE_ID_BASE = 1000L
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
    fun loadsArchivedChatsSeparatelyFromMainList() = runTest(main) {
        val client = ListClient(CoroutineScope(main), total = 3, archivedTotal = 2)
        val vm = ChatListViewModel(client)

        vm.load()
        advanceUntilIdle()

        assertEquals(listOf(3L, 2L, 1L), vm.chats.value.map { it.chatId })
        assertEquals(listOf(1002L, 1001L), vm.archivedChats.value.map { it.chatId })
        assertTrue(vm.archivedChats.value.all { it.isArchived })
        assertTrue(vm.chats.value.none { it.isArchived })
    }

    @Test
    fun chatMovingToArchiveAndBackUpdatesBothLists() = runTest(main) {
        val client = ListClient(CoroutineScope(main), total = 2)
        val vm = ChatListViewModel(client)
        vm.load()
        advanceUntilIdle()

        client.emitUpdate(
            TdApi.UpdateChatPosition(
                1L,
                TdApi.ChatPosition(TdApi.ChatListMain(), 0L, false, null),
            )
        )
        client.emitUpdate(
            TdApi.UpdateChatPosition(
                1L,
                TdApi.ChatPosition(TdApi.ChatListArchive(), 77L, false, null),
            )
        )
        advanceUntilIdle()
        assertEquals(listOf(2L), vm.chats.value.map { it.chatId })
        assertEquals(listOf(1L), vm.archivedChats.value.map { it.chatId })

        client.emitUpdate(
            TdApi.UpdateChatPosition(
                1L,
                TdApi.ChatPosition(TdApi.ChatListArchive(), 0L, false, null),
            )
        )
        client.emitUpdate(
            TdApi.UpdateChatPosition(
                1L,
                TdApi.ChatPosition(TdApi.ChatListMain(), 33L, false, null),
            )
        )
        advanceUntilIdle()
        assertEquals(listOf(1L, 2L), vm.chats.value.map { it.chatId })
        assertTrue(vm.archivedChats.value.isEmpty())
    }

    @Test
    fun chatPhotosAreLoadedAndUpdated() = runTest(main) {
        val client = ListClient(CoroutineScope(main), total = 0)
        val vm = ChatListViewModel(client)
        advanceUntilIdle()

        fun photoInfo(fileId: Int, uniqueId: String) = TdApi.ChatPhotoInfo().apply {
            small = TdApi.File().apply {
                id = fileId
                remote = TdApi.RemoteFile().apply { this.uniqueId = uniqueId }
            }
        }

        val chat = client.chat(5L)
        chat.photo = photoInfo(77, "unique-77")
        client.emitUpdate(TdApi.UpdateNewChat(chat))
        advanceUntilIdle()

        val item = vm.chats.value.single()
        assertEquals(77, item.photoFileId)
        assertEquals("chat-photo-unique-77", item.photoCacheKey)

        client.emitUpdate(TdApi.UpdateChatPhoto(5L, photoInfo(88, "unique-88")))
        advanceUntilIdle()
        val updated = vm.chats.value.single()
        assertEquals(88, updated.photoFileId)
        assertEquals("chat-photo-unique-88", updated.photoCacheKey)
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
