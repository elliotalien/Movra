package com.movra.android.domain

import com.movra.android.td.TdClient
import com.movra.android.td.TdNative
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.drinkless.tdlib.TdApi
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.OutputStream

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModelTest {

    /** Serves a chat of message ids 1..[total] in pages capped at [pageCap]. */
    private class HistoryClient(scope: CoroutineScope, val total: Long, val pageCap: Int) :
        TdClient(TdNative { _, r -> r(TdApi.Ok()) }, scope) {
        val historyQueries = mutableListOf<TdApi.GetChatHistory>()
        val posted = mutableListOf<TdApi.Object>()

        override fun post(query: TdApi.Object) {
            posted += query
        }

        override suspend fun <T : TdApi.Object> send(query: TdApi.Object): T {
            val q = query as TdApi.GetChatHistory
            historyQueries += q
            // TDLib includes from_message_id itself only when offset < 0; it is
            // exclusive here, matching offset = 0. Newest first.
            val newest = if (q.fromMessageId == 0L) total else q.fromMessageId - 1
            val ids = (newest downTo 1L).take(minOf(q.limit, pageCap))
            @Suppress("UNCHECKED_CAST")
            return TdApi.Messages(ids.size, ids.map { msg(it) }.toTypedArray<TdApi.Message?>()) as T
        }

        private fun msg(id: Long) = TdApi.Message().apply {
            this.id = id
            chatId = CHAT
            date = id.toInt()
            content = TdApi.MessageText()
        }
    }

    private object NoGateway : MediaGateway {
        override fun insert(kind: SaveKind, values: Map<String, Any?>): String? = null
        override fun openOutput(uri: String): OutputStream? = null
        override fun update(uri: String, values: Map<String, Any?>): Int = 0
        override fun delete(uri: String): Int = 0
    }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(client: TdClient, scope: CoroutineScope) = ChatViewModel(
        client, CHAT, DownloadManager(client, MediaStoreSaver(NoGateway, Dispatchers.Main), scope)
    )

    @Test
    fun initialLoadKeepsAskingWhenTdlibReturnsShortPages() = runTest {
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        // Uncached chat: TDLib hands out a handful of messages per request.
        val client = HistoryClient(scope, total = 500, pageCap = 12)
        val vm = viewModel(client, scope)

        vm.loadInitial()

        assertTrue(vm.messages.value.size >= 50)
        assertTrue(client.historyQueries.size > 1)
        assertEquals((500L downTo 1L).take(vm.messages.value.size).sorted(), vm.messages.value.map { it.id })
        assertFalse(vm.reachedStart.value)
        assertTrue(client.posted.any { it is TdApi.OpenChat })
    }

    @Test
    fun loadOlderPagesBackToTheStartAndThenStops() = runTest {
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        val client = HistoryClient(scope, total = 120, pageCap = 50)
        val vm = viewModel(client, scope)

        vm.loadInitial()
        assertEquals(50, vm.messages.value.size)
        vm.loadOlder()
        assertEquals(100, vm.messages.value.size)
        vm.loadOlder()
        assertEquals(120, vm.messages.value.size)
        assertTrue(vm.reachedStart.value)

        val queriesAtStart = client.historyQueries.size
        vm.loadOlder()
        assertEquals(queriesAtStart, client.historyQueries.size)
        assertEquals(1L, vm.messages.value.first().id)
    }

    @Test
    fun deletedAndEditedMessagesUpdateTheList() = runTest {
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        val client = HistoryClient(scope, total = 3, pageCap = 50)
        val vm = viewModel(client, scope)
        vm.loadInitial()
        assertEquals(listOf(1L, 2L, 3L), vm.messages.value.map { it.id })

        client.emitUpdate(TdApi.UpdateDeleteMessages(CHAT, longArrayOf(2L), true, false))
        assertEquals(listOf(1L, 3L), vm.messages.value.map { it.id })

        client.emitUpdate(
            TdApi.UpdateMessageContent(
                CHAT, 3L,
                TdApi.MessageText().apply { text = TdApi.FormattedText("edited", emptyArray()) }
            )
        )
        assertEquals("edited", vm.messages.value.last().text)
    }

    private companion object {
        const val CHAT = 42L
    }
}
