package com.movra.android.td

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.drinkless.tdlib.TdApi
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class TdClientTest {

    private class FakeTdNative(
        private val responder: (TdApi.Object) -> TdApi.Object
    ) : TdNative {
        val queries = mutableListOf<TdApi.Object>()
        override fun send(query: TdApi.Object, onResult: (TdApi.Object) -> Unit) {
            queries += query
            onResult(responder(query))
        }
    }

    @Test
    fun sendReturnsResultOnOk() = runTest {
        val fake = FakeTdNative { TdApi.Ok() }
        val client = TdClient(fake, CoroutineScope(UnconfinedTestDispatcher(testScheduler)))
        client.send<TdApi.Ok>(TdApi.GetTextEntities())
        assertEquals(1, fake.queries.size)
    }

    @Test
    fun updatesKeepOrderWhenTheBufferOverflows() = runTest {
        val dispatcher = kotlinx.coroutines.test.StandardTestDispatcher(testScheduler)
        val client = TdClient(FakeTdNative { TdApi.Ok() }, CoroutineScope(dispatcher))
        val seen = mutableListOf<Long>()
        val count = 5000
        val job = kotlinx.coroutines.CoroutineScope(dispatcher).launch {
            client.updates.collect {
                val id = (it as TdApi.UpdateChatTitle).chatId
                seen += id
                // TDLib's thread keeps delivering while the app drains the
                // buffer: this update must not overtake the queued ones.
                if (id == 1024L) client.emitUpdate(TdApi.UpdateChatTitle(count + 1L, "t"))
            }
        }
        testScheduler.runCurrent()

        // Far more than the 1024-slot buffer while the collector cannot run.
        for (i in 1..count) client.emitUpdate(TdApi.UpdateChatTitle(i.toLong(), "t"))
        testScheduler.advanceUntilIdle()

        assertEquals((1L..count + 1L).toList(), seen)
        job.cancel()
    }

    @Test
    fun sendThrowsTdExceptionOnErrorWithFloodWait() = runTest {
        val client = TdClient(FakeTdNative { TdApi.Error(420, "FLOOD_WAIT_7") }, CoroutineScope(UnconfinedTestDispatcher(testScheduler)))
        try {
            client.send<TdApi.Ok>(TdApi.GetTextEntities())
            org.junit.Assert.fail("expected TdException")
        } catch (e: TdException) {
            assertEquals(420, e.errorCode)
            assertEquals(7, e.floodWaitSeconds)
        }
    }
}
