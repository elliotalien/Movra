package com.movra.android.td

import kotlinx.coroutines.CoroutineScope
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
