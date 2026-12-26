package com.movra.android.domain

import android.net.Uri
import com.movra.android.data.PendingJobRecord
import com.movra.android.data.PendingJobs
import com.movra.android.td.TdClient
import com.movra.android.td.TdException
import com.movra.android.td.TdNative
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.drinkless.tdlib.TdApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.OutputStream

@OptIn(ExperimentalCoroutinesApi::class)
class DownloadManagerTest {

    private class FakeClient(scope: CoroutineScope) :
        TdClient(TdNative { _, onResult -> onResult(TdApi.Ok()) }, scope) {

        val downloadFileQueries = mutableListOf<TdApi.DownloadFile>()
        var expiredFileIds: Set<Int> = emptySet()
        var getMessageFileId: Int? = null
        var missingMessageIds: Set<Long> = emptySet()

        override suspend fun <T : TdApi.Object> send(query: TdApi.Object): T {
            if (query is TdApi.GetMessage && query.messageId in missingMessageIds) {
                throw TdException(404, "Message not found")
            }
            if (query is TdApi.GetMessage && getMessageFileId != null) {
                @Suppress("UNCHECKED_CAST")
                return TdApi.Message().apply {
                    id = query.messageId
                    chatId = query.chatId
                    content = TdApi.MessageVideo().apply {
                        video = TdApi.Video().apply {
                            video = TdApi.File().apply { id = getMessageFileId!! }
                        }
                    }
                } as T
            }
            if (query is TdApi.DownloadFile) {
                if (query.fileId in expiredFileIds) throw TdException(400, "FILE_REFERENCE_EXPIRED")
                downloadFileQueries += query
                @Suppress("UNCHECKED_CAST")
                return TdApi.File().apply {
                    id = query.fileId
                    local = TdApi.LocalFile().apply {
                        path = ""
                        isDownloadingCompleted = false
                    }
                } as T
            }
            @Suppress("UNCHECKED_CAST")
            return TdApi.Ok() as T
        }
    }

    private class FakeGateway : MediaGateway {
        var failOnOpen: Boolean = false
        var insertedValues: Map<String, Any?>? = null
        var updatedValues: Map<String, Any?>? = null
        var deletedUri: String? = null
        val written = java.io.ByteArrayOutputStream()

        override fun insert(kind: SaveKind, values: Map<String, Any?>): String? {
            insertedValues = values
            return "content://media/fake/1"
        }

        override fun openOutput(uri: String): OutputStream? {
            if (failOnOpen) throw java.io.IOException("disk full")
            return written
        }

        override fun update(uri: String, values: Map<String, Any?>): Int {
            updatedValues = values
            return 1
        }

        override fun delete(uri: String): Int {
            deletedUri = uri
            return 1
        }
    }

    private class FakePendingJobs(var saved: List<PendingJobRecord> = emptyList()) : PendingJobs {
        override suspend fun saveAll(jobs: List<PendingJobRecord>) {
            saved = jobs
        }

        override suspend fun load(): List<PendingJobRecord> = saved
    }

    private fun partialUpdate(fileId: Int, path: String, downloaded: Long, size: Long) =
        TdApi.UpdateFile().apply {
            file = TdApi.File().apply {
                id = fileId
                this.size = size
                local = TdApi.LocalFile().apply {
                    this.path = path
                    isDownloadingActive = true
                    isDownloadingCompleted = false
                    downloadedPrefixSize = downloaded
                    downloadedSize = downloaded
                }
            }
        }

    private fun completedUpdate(fileId: Int, path: String, size: Long) =
        TdApi.UpdateFile().apply {
            file = TdApi.File().apply {
                id = fileId
                this.size = size
                local = TdApi.LocalFile().apply {
                    this.path = path
                    isDownloadingCompleted = true
                    downloadedSize = size
                }
            }
        }

    @Test
    fun enqueueSkipsMessageAlreadySavedInEarlierSession() = runTest {
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        val client = FakeClient(scope)
        val manager = DownloadManager(
            client,
            MediaStoreSaver(FakeGateway(), UnconfinedTestDispatcher(testScheduler)),
            scope,
            savedUriFor = { _, _, _ -> "content://media/saved/1" },
        )

        manager.enqueue(1L, 101L, 1, "a.mp4", "video/mp4", SaveKind.VIDEO)

        assertEquals(0, client.downloadFileQueries.size)
        assertEquals(DownloadStatus.DONE, manager.states.value[1]?.status)
    }

    @Test
    fun onlyTwoDownloadsStartAtOnce() = runTest {
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        val client = FakeClient(scope)
        val manager = DownloadManager(client, MediaStoreSaver(FakeGateway(), UnconfinedTestDispatcher(testScheduler)), scope)

        manager.enqueue(1L, 101L, 1, "a.mp4", "video/mp4", SaveKind.VIDEO)
        manager.enqueue(1L, 102L, 2, "b.mp4", "video/mp4", SaveKind.VIDEO)
        manager.enqueue(1L, 103L, 3, "c.mp4", "video/mp4", SaveKind.VIDEO)

        assertEquals(2, client.downloadFileQueries.size)
        assertEquals(DownloadStatus.QUEUED, manager.states.value[3]?.status)
        assertEquals(DownloadStatus.DOWNLOADING, manager.states.value[1]?.status)
    }

    @Test
    fun completingOneStartsNextQueued() = runTest {
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        val client = FakeClient(scope)
        val manager = DownloadManager(client, MediaStoreSaver(FakeGateway(), UnconfinedTestDispatcher(testScheduler)), scope)
        val source = File.createTempFile("movra-src", ".mp4").apply { writeBytes(byteArrayOf(1, 2, 3)) }

        manager.enqueue(1L, 101L, 1, "a.mp4", "video/mp4", SaveKind.VIDEO)
        manager.enqueue(1L, 102L, 2, "b.mp4", "video/mp4", SaveKind.VIDEO)
        manager.enqueue(1L, 103L, 3, "c.mp4", "video/mp4", SaveKind.VIDEO)

        client.emitUpdate(completedUpdate(1, source.absolutePath, 3))

        assertEquals(DownloadStatus.DONE, manager.states.value[1]?.status)
        assertEquals(3, client.downloadFileQueries.size)
        assertEquals(DownloadStatus.DOWNLOADING, manager.states.value[3]?.status)
    }

    @Test
    fun expiredFileReferenceMapsToExpiredError() = runTest {
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        val client = FakeClient(scope).apply { expiredFileIds = setOf(99) }
        val manager = DownloadManager(client, MediaStoreSaver(FakeGateway(), UnconfinedTestDispatcher(testScheduler)), scope)

        manager.enqueue(1L, 199L, 99, "x.mp4", "video/mp4", SaveKind.VIDEO)

        assertEquals(DownloadStatus.FAILED, manager.states.value[99]?.status)
        assertTrue(manager.states.value[99]?.error?.contains("expired") == true)
    }

    @Test
    fun successPublishesCompletionRecord() = runTest {
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        val client = FakeClient(scope)
        val gateway = FakeGateway()
        val manager = DownloadManager(client, MediaStoreSaver(gateway, UnconfinedTestDispatcher(testScheduler)), scope)
        val source = File.createTempFile("movra-src", ".jpg").apply { writeBytes(byteArrayOf(9)) }

        manager.enqueue(7L, 700L, 5, "photo.jpg", "image/jpeg", SaveKind.IMAGE)
        client.emitUpdate(completedUpdate(5, source.absolutePath, 1))

        assertEquals(DownloadStatus.DONE, manager.states.value[5]?.status)
        assertEquals("photo.jpg", gateway.insertedValues?.get(android.provider.MediaStore.MediaColumns.DISPLAY_NAME))
        assertTrue(manager.completions.replayCache.any { it.fileId == 5 && it.name == "photo.jpg" })
    }

    @Test
    fun cancelQueuedDownloadNeverStarts() = runTest {
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        val client = FakeClient(scope)
        val manager = DownloadManager(client, MediaStoreSaver(FakeGateway(), UnconfinedTestDispatcher(testScheduler)), scope)
        val source = File.createTempFile("movra-src", ".mp4").apply { writeBytes(byteArrayOf(1)) }

        manager.enqueue(1L, 101L, 1, "a.mp4", "video/mp4", SaveKind.VIDEO)
        manager.enqueue(1L, 102L, 2, "b.mp4", "video/mp4", SaveKind.VIDEO)
        manager.enqueue(1L, 103L, 3, "c.mp4", "video/mp4", SaveKind.VIDEO)
        manager.cancel(3)
        testScheduler.advanceUntilIdle()

        assertEquals(DownloadStatus.CANCELLED, manager.states.value[3]?.status)
        client.emitUpdate(completedUpdate(1, source.absolutePath, 1))
        testScheduler.advanceUntilIdle()

        assertEquals(listOf(1, 2), client.downloadFileQueries.map { it.fileId })
        assertEquals(DownloadStatus.CANCELLED, manager.states.value[3]?.status)
    }

    @Test
    fun retryRefreshesExpiredFileIdAndNotifies() = runTest {
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        val client = FakeClient(scope).apply {
            expiredFileIds = setOf(99)
            getMessageFileId = 200
        }
        val manager = DownloadManager(client, MediaStoreSaver(FakeGateway(), UnconfinedTestDispatcher(testScheduler)), scope)
        val refreshed = mutableListOf<Pair<Long, Long>>()
        manager.onMessageRefreshed = { chatId, messageId -> refreshed += chatId to messageId }

        manager.enqueue(9L, 900L, 99, "x.mp4", "video/mp4", SaveKind.VIDEO)
        testScheduler.advanceUntilIdle()
        assertEquals(DownloadStatus.FAILED, manager.states.value[99]?.status)

        manager.retry(99)
        testScheduler.advanceUntilIdle()

        assertEquals(listOf(9L to 900L), refreshed)
        assertEquals(200, client.downloadFileQueries.last().fileId)
        assertEquals(DownloadStatus.DOWNLOADING, manager.states.value[200]?.status)
    }

    @Test
    fun partiallyDownloadedFileIsNeverOfferedForPlayback() = runTest {
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        val client = FakeClient(scope)
        val manager = DownloadManager(client, MediaStoreSaver(FakeGateway(), UnconfinedTestDispatcher(testScheduler)), scope)
        val source = File.createTempFile("movra-src", ".mp4").apply { writeBytes(byteArrayOf(1, 2, 3)) }

        manager.enqueue(1L, 101L, 1, "a.mp4", "video/mp4", SaveKind.VIDEO)
        client.emitUpdate(partialUpdate(1, "/tdlib-files/temp/partial", downloaded = 1, size = 3))

        assertEquals(DownloadStatus.DOWNLOADING, manager.states.value[1]?.status)
        assertEquals(1L, manager.states.value[1]?.downloadedBytes)
        assertNull(manager.states.value[1]?.localPath)

        client.emitUpdate(completedUpdate(1, source.absolutePath, 3))

        assertEquals(DownloadStatus.DONE, manager.states.value[1]?.status)
        assertEquals(source.absolutePath, manager.states.value[1]?.localPath)
    }

    @Test
    fun restoredJobUsesTheMessagesCurrentFileId() = runTest {
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        val client = FakeClient(scope).apply { getMessageFileId = 200 }
        val pending = FakePendingJobs(
            listOf(PendingJobRecord(9L, 900L, 99, "x.mp4", "video/mp4", SaveKind.VIDEO))
        )
        val manager = DownloadManager(
            client, MediaStoreSaver(FakeGateway(), UnconfinedTestDispatcher(testScheduler)), scope, pending
        )

        manager.restorePending()
        testScheduler.advanceUntilIdle()

        assertEquals(listOf(200), client.downloadFileQueries.map { it.fileId })
        assertNull(manager.states.value[99])
        assertEquals(DownloadStatus.DOWNLOADING, manager.states.value[200]?.status)
        assertEquals(listOf(200), pending.saved.map { it.fileId })
    }

    @Test
    fun restoredJobWhoseMessageIsGoneIsSkipped() = runTest {
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        val client = FakeClient(scope).apply {
            getMessageFileId = 200
            missingMessageIds = setOf(900L)
        }
        val pending = FakePendingJobs(
            listOf(
                PendingJobRecord(9L, 900L, 99, "gone.mp4", "video/mp4", SaveKind.VIDEO),
                PendingJobRecord(9L, 901L, 98, "kept.mp4", "video/mp4", SaveKind.VIDEO)
            )
        )
        val manager = DownloadManager(
            client, MediaStoreSaver(FakeGateway(), UnconfinedTestDispatcher(testScheduler)), scope, pending
        )

        manager.restorePending()
        testScheduler.advanceUntilIdle()

        assertEquals(listOf(200), client.downloadFileQueries.map { it.fileId })
        assertEquals(listOf(901L), pending.saved.map { it.messageId })
    }

    @Test
    fun cancelDuringSaveKeepsCancelledState() = runTest {
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        val client = FakeClient(scope)
        val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        val blockingSaver = object : MediaStoreSaver(FakeGateway(), UnconfinedTestDispatcher(testScheduler)) {
            override suspend fun save(
                source: File,
                displayName: String,
                mimeType: String,
                kind: SaveKind
            ): String {
                gate.await()
                return "content://media/fake/1"
            }
        }
        val manager = DownloadManager(client, blockingSaver, scope)
        val source = File.createTempFile("movra-src", ".mp4").apply { writeBytes(byteArrayOf(1)) }

        manager.enqueue(1L, 101L, 1, "a.mp4", "video/mp4", SaveKind.VIDEO)
        client.emitUpdate(completedUpdate(1, source.absolutePath, 1))
        // finishDownload is now suspended inside save(); cancel it.
        manager.cancel(1)
        gate.complete(Unit)
        testScheduler.advanceUntilIdle()

        assertEquals(DownloadStatus.CANCELLED, manager.states.value[1]?.status)
        assertTrue(manager.completions.replayCache.none { it.fileId == 1 })
    }

    @Test
    fun cancelAllCancelsActiveAndQueuedAndClearsPending() = runTest {
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        val client = FakeClient(scope)
        val pending = FakePendingJobs()
        val manager = DownloadManager(
            client,
            MediaStoreSaver(FakeGateway(), UnconfinedTestDispatcher(testScheduler)),
            scope,
            pendingStore = pending,
        )

        manager.enqueue(1L, 101L, 1, "a.mp4", "video/mp4", SaveKind.VIDEO)
        manager.enqueue(1L, 102L, 2, "b.mp4", "video/mp4", SaveKind.VIDEO)
        manager.enqueue(1L, 103L, 3, "c.mp4", "video/mp4", SaveKind.VIDEO)
        testScheduler.advanceUntilIdle()
        assertTrue(pending.saved.isNotEmpty())

        manager.cancelAll()
        testScheduler.advanceUntilIdle()

        assertEquals(DownloadStatus.CANCELLED, manager.states.value[1]?.status)
        assertEquals(DownloadStatus.CANCELLED, manager.states.value[2]?.status)
        assertEquals(DownloadStatus.CANCELLED, manager.states.value[3]?.status)
        assertTrue(pending.saved.isEmpty())
    }
}
