package com.movra.android.domain

import com.movra.android.data.AutoDownloadPrefs
import com.movra.android.td.TdClient
import com.movra.android.td.TdNative
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.drinkless.tdlib.TdApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.OutputStream

@OptIn(ExperimentalCoroutinesApi::class)
class AutoDownloaderTest {

    private object NoGateway : MediaGateway {
        override fun insert(kind: SaveKind, values: Map<String, Any?>): String? = null
        override fun openOutput(uri: String): OutputStream? = null
        override fun update(uri: String, values: Map<String, Any?>): Int = 0
        override fun delete(uri: String): Int = 0
    }

    private fun docMessage(chatId: Long, messageId: Long, fileId: Int): TdApi.Message =
        TdApi.Message().apply {
            this.chatId = chatId
            id = messageId
            content = TdApi.MessageDocument().apply {
                document = TdApi.Document().apply {
                    fileName = "report.pdf"
                    mimeType = "application/pdf"
                    document = TdApi.File().apply {
                        id = fileId
                        size = 1024L
                    }
                }
            }
        }

    @Test
    fun ignoresChannelsAndGroupsNotOptedIn() = runTest {
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        val client = TdClient(TdNative { _, r -> r(TdApi.Ok()) }, scope)
        val dm = DownloadManager(client, MediaStoreSaver(NoGateway, UnconfinedTestDispatcher(testScheduler)), scope)
        val prefs = MutableStateFlow(AutoDownloadPrefs(enabledChatIds = setOf(-1001L)))
        val auto = AutoDownloader(client, dm, prefs)

        auto.handleMessage(docMessage(chatId = -100999L, messageId = 1L, fileId = 10))
        assertNull(dm.states.value[10])
    }

    @Test
    fun autoDownloadsDmsByDefaultAndSupportsOptOut() = runTest {
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        val client = TdClient(TdNative { _, r -> r(TdApi.File()) }, scope)
        val dm = DownloadManager(client, MediaStoreSaver(NoGateway, UnconfinedTestDispatcher(testScheduler)), scope)
        val prefs = MutableStateFlow(AutoDownloadPrefs())
        val auto = AutoDownloader(client, dm, prefs)

        auto.handleMessage(docMessage(chatId = 42L, messageId = 1L, fileId = 11))
        assertEquals(DownloadStatus.DOWNLOADING, dm.states.value[11]?.status)

        prefs.value = AutoDownloadPrefs(disabledChatIds = setOf(42L))
        auto.handleMessage(docMessage(chatId = 42L, messageId = 2L, fileId = 12))
        assertNull(dm.states.value[12])

        prefs.value = AutoDownloadPrefs(autoDownloadDms = false)
        auto.handleMessage(docMessage(chatId = 99L, messageId = 3L, fileId = 13))
        assertNull(dm.states.value[13])
    }

    @Test
    fun enqueuesAllowedMediaForSelectedChannelAndRespectsTypeFilter() = runTest {
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        val client = TdClient(TdNative { _, r -> r(TdApi.File()) }, scope)
        val dm = DownloadManager(client, MediaStoreSaver(NoGateway, UnconfinedTestDispatcher(testScheduler)), scope)
        val prefs = MutableStateFlow(AutoDownloadPrefs(enabledChatIds = setOf(-100100L), files = true))
        val auto = AutoDownloader(client, dm, prefs)

        auto.handleMessage(docMessage(chatId = -100100L, messageId = 2L, fileId = 20))
        assertEquals(DownloadStatus.DOWNLOADING, dm.states.value[20]?.status)

        prefs.value = AutoDownloadPrefs(enabledChatIds = setOf(-100100L), files = false)
        auto.handleMessage(docMessage(chatId = -100100L, messageId = 3L, fileId = 30))
        assertNull(dm.states.value[30])
    }
}
