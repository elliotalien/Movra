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
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.util.zip.ZipInputStream

@OptIn(ExperimentalCoroutinesApi::class)
class MediaZipExporterTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class MemoryGateway : MediaGateway {
        val saved = mutableMapOf<String, ByteArrayOutputStream>()
        override fun insert(kind: SaveKind, values: Map<String, Any?>): String =
            "content://test/${values.values.first()}"
        override fun openOutput(uri: String): OutputStream =
            saved.getOrPut(uri) { ByteArrayOutputStream() }
        override fun update(uri: String, values: Map<String, Any?>): Int = 1
        override fun delete(uri: String): Int {
            saved.remove(uri)
            return 1
        }
    }

    @Test
    fun buildsSafeZipNamesAndDeduplicatesEntries() {
        assertEquals(
            "MOVRA_My_Channel_photos.zip",
            MediaZipExporter.buildZipFileName("My/Channel!", MediaFilter.PHOTOS),
        )
        val used = mutableSetOf<String>()
        assertEquals("photo.jpg", MediaZipExporter.uniqueEntryName("photo.jpg", used))
        assertEquals("photo (2).jpg", MediaZipExporter.uniqueEntryName("photo.jpg", used))
        assertEquals("photo (3).jpg", MediaZipExporter.uniqueEntryName("photo.jpg", used))
    }

    @Test
    fun exportsFilteredMessagesIntoValidZipArchive() = runTest {
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))
        val file1 = tempFolder.newFile("a.jpg").apply { writeText("img-one") }
        val file2 = tempFolder.newFile("b.jpg").apply { writeText("img-two") }

        val client = object : TdClient(TdNative { _, r -> r(TdApi.Ok()) }, scope) {
            @Suppress("UNCHECKED_CAST")
            override suspend fun <T : TdApi.Object> send(query: TdApi.Object): T = when (query) {
                is TdApi.SearchChatMessages -> {
                    val m1 = TdApi.Message().apply {
                        id = 10L
                        content = TdApi.MessagePhoto().apply {
                            photo = TdApi.Photo().apply {
                                sizes = arrayOf(
                                    TdApi.PhotoSize().apply {
                                        width = 800
                                        height = 600
                                        photo = TdApi.File().apply { id = 1 }
                                    },
                                )
                            }
                        }
                    }
                    val m2 = TdApi.Message().apply {
                        id = 20L
                        content = TdApi.MessagePhoto().apply {
                            photo = TdApi.Photo().apply {
                                sizes = arrayOf(
                                    TdApi.PhotoSize().apply {
                                        width = 800
                                        height = 600
                                        photo = TdApi.File().apply { id = 2 }
                                    },
                                )
                            }
                        }
                    }
                    TdApi.FoundChatMessages(2, arrayOf(m2, m1), 0L) as T
                }
                is TdApi.DownloadFile -> {
                    val path = if (query.fileId == 1) file1.absolutePath else file2.absolutePath
                    TdApi.File().apply {
                        id = query.fileId
                        local = TdApi.LocalFile().apply {
                            this.path = path
                            isDownloadingCompleted = true
                        }
                    } as T
                }
                else -> TdApi.Ok() as T
            }
        }

        val gateway = MemoryGateway()
        val saver = MediaStoreSaver(gateway, UnconfinedTestDispatcher(testScheduler))
        val exporter = MediaZipExporter(
            client = client,
            saver = saver,
            tempDir = File(tempFolder.root, "zip_tmp"),
            ioDispatcher = UnconfinedTestDispatcher(testScheduler),
        )

        val result = exporter.export(
            chatId = -1001L,
            chatTitle = "Nature Pics",
            filter = MediaFilter.PHOTOS,
            onProgress = {},
        )

        assertTrue(result is ZipExportState.Completed)
        val completed = result as ZipExportState.Completed
        assertEquals(2, completed.savedCount)
        assertEquals("MOVRA_Nature_Pics_photos.zip", completed.fileName)

        val zipBytes = gateway.saved[completed.savedUri]!!.toByteArray()
        val entries = mutableMapOf<String, String>()
        ZipInputStream(zipBytes.inputStream()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entries[entry.name] = zis.bufferedReader().readText()
                entry = zis.nextEntry
            }
        }
        assertEquals(
            mapOf("photo_10.jpg" to "img-one", "photo_20.jpg" to "img-two"),
            entries,
        )
    }
}
