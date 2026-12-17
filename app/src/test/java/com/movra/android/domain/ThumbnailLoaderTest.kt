package com.movra.android.domain

import com.movra.android.td.TdClient
import com.movra.android.td.TdNative
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.drinkless.tdlib.TdApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ThumbnailLoaderTest {

    private class CountingFakeClient(scope: CoroutineScope) :
        TdClient(TdNative { _, onResult -> onResult(TdApi.Ok()) }, scope) {

        val downloadFileQueries = mutableListOf<TdApi.DownloadFile>()

        override suspend fun <T : TdApi.Object> send(query: TdApi.Object): T {
            if (query is TdApi.DownloadFile) {
                downloadFileQueries += query
                @Suppress("UNCHECKED_CAST")
                return TdApi.File().apply { id = query.fileId } as T
            }
            @Suppress("UNCHECKED_CAST")
            return TdApi.Ok() as T
        }
    }

    @Test
    fun duplicateObserveDownloadsOnce() = runTest {
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        val client = CountingFakeClient(scope)
        val loader = ThumbnailLoader(client, scope)

        loader.observe(42)
        loader.observe(42)
        loader.observe(42)

        assertEquals(1, client.downloadFileQueries.size)
        assertEquals(42, client.downloadFileQueries[0].fileId)
        assertEquals(64 * 1024L, client.downloadFileQueries[0].limit)
    }

    @Test
    fun completeObserveDownloadsWholeFileAndIgnoresPrefix() = runTest {
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        val client = CountingFakeClient(scope)
        val loader = ThumbnailLoader(client, scope)

        val state = loader.observe(9, complete = true)
        assertEquals(0L, client.downloadFileQueries.single().limit)

        fun update(completed: Boolean) = TdApi.UpdateFile().apply {
            file = TdApi.File().apply {
                id = 9
                local = TdApi.LocalFile().apply {
                    isDownloadingCompleted = completed
                    downloadedPrefixSize = 1024
                    path = "/cache/sticker9.tgs"
                }
            }
        }
        client.emitUpdate(update(completed = false))
        assertTrue(state.value is ThumbnailState.Loading)

        client.emitUpdate(update(completed = true))
        assertEquals("/cache/sticker9.tgs", (state.value as ThumbnailState.Ready).path)
    }

    @Test
    fun completedUpdateFileResolvesToReadyPath() = runTest {
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        val client = CountingFakeClient(scope)
        val loader = ThumbnailLoader(client, scope)

        val state = loader.observe(7)
        assertTrue(state.value is ThumbnailState.Loading)

        val update = TdApi.UpdateFile().apply {
            file = TdApi.File().apply {
                id = 7
                local = TdApi.LocalFile().apply {
                    isDownloadingCompleted = true
                    path = "/cache/thumb7.jpg"
                }
            }
        }
        client.emitUpdate(update)

        val ready = state.value as ThumbnailState.Ready
        assertEquals("/cache/thumb7.jpg", ready.path)
    }
}
