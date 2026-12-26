package com.movra.android.domain

import com.movra.android.td.TdClient
import com.movra.android.td.TdException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.drinkless.tdlib.TdApi
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

sealed interface ZipExportState {
    data object Idle : ZipExportState
    data class Scanning(val filter: MediaFilter) : ZipExportState
    data class Running(
        val filter: MediaFilter,
        val done: Int,
        val total: Int,
        val currentFileName: String,
        val fileDownloadedBytes: Long = 0L,
        val fileTotalBytes: Long = 0L,
    ) : ZipExportState {
        val overallProgress: Float
            get() {
                if (total <= 0) return 0f
                val fileFraction = if (fileTotalBytes > 0L) {
                    (fileDownloadedBytes.toFloat() / fileTotalBytes).coerceIn(0f, 1f)
                } else {
                    0f
                }
                return ((done + fileFraction) / total).coerceIn(0f, 1f)
            }
    }
    data class Completed(
        val filter: MediaFilter,
        val fileName: String,
        val savedCount: Int,
        val savedUri: String,
        val sizeBytes: Long = 0L,
    ) : ZipExportState
    data class Cancelled(val filter: MediaFilter) : ZipExportState
    data class Failed(val filter: MediaFilter, val message: String) : ZipExportState
}

/**
 * One-click exporter that searches a chat (channel, group, or DM) by
 * [MediaFilter], downloads each matching media item via TDLib, streams it
 * into a single `.zip` archive in `Download/MOVRA`, and supports instant
 * cancellation without persisting any background queue across app restarts.
 */
class MediaZipExporter(
    private val client: TdClient,
    private val saver: MediaStoreSaver,
    private val tempDir: File,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    @Volatile
    private var activeFileId: Int = 0

    @Volatile
    private var currentIndex: Int = 0

    @Volatile
    private var currentName: String = ""

    fun cancelActiveDownload() {
        val fileId = activeFileId
        if (fileId > 0) {
            activeFileId = 0
            client.post(TdApi.CancelDownloadFile(fileId, false))
        }
    }

    suspend fun export(
        chatId: Long,
        chatTitle: String,
        filter: MediaFilter,
        onProgress: (ZipExportState) -> Unit,
    ): ZipExportState {
        onProgress(ZipExportState.Scanning(filter))
        val messages = try {
            collectMatchingMessages(chatId, filter)
        } catch (e: CancellationException) {
            cancelActiveDownload()
            throw e
        } catch (e: TdException) {
            return ZipExportState.Failed(filter, e.message.ifBlank { "Couldn't scan chat media." })
        }

        if (messages.isEmpty()) {
            return ZipExportState.Failed(
                filter,
                "No ${filterLabel(filter)} found in this chat.",
            )
        }

        val zipName = buildZipFileName(chatTitle, filter)
        val tempZip = withContext(ioDispatcher) {
            tempDir.mkdirs()
            File.createTempFile("movra_export_", ".zip", tempDir)
        }
        val usedNames = mutableSetOf<String>()
        var savedCount = 0
        currentIndex = 0
        currentName = ""

        try {
            coroutineScope {
                val progressJob = launch {
                    client.updates.collect { update ->
                        val file = (update as? TdApi.UpdateFile)?.file ?: return@collect
                        if (file.id != activeFileId || activeFileId <= 0) return@collect
                        val local = file.local ?: return@collect
                        val total = when {
                            file.size > 0L -> file.size
                            file.expectedSize > 0L -> file.expectedSize
                            else -> 0L
                        }
                        onProgress(
                            ZipExportState.Running(
                                filter = filter,
                                done = currentIndex,
                                total = messages.size,
                                currentFileName = currentName,
                                fileDownloadedBytes = local.downloadedSize.coerceAtLeast(0L),
                                fileTotalBytes = total,
                            ),
                        )
                    }
                }
                try {
                    withContext(ioDispatcher) {
                        ZipOutputStream(BufferedOutputStream(FileOutputStream(tempZip))).use { zip ->
                            zip.setLevel(Deflater.NO_COMPRESSION)
                            messages.forEachIndexed { index, item ->
                                currentCoroutineContext().ensureActive()
                                val entryName = uniqueEntryName(item.displayName, usedNames)
                                currentIndex = index
                                currentName = entryName
                                onProgress(
                                    ZipExportState.Running(
                                        filter = filter,
                                        done = index,
                                        total = messages.size,
                                        currentFileName = entryName,
                                    ),
                                )
                                val localPath = downloadToCache(item.fileId)
                                if (localPath != null) {
                                    val sourceFile = File(localPath)
                                    if (sourceFile.exists() && sourceFile.isFile) {
                                        zip.putNextEntry(ZipEntry(entryName))
                                        sourceFile.inputStream().use { input ->
                                            input.copyTo(zip)
                                        }
                                        zip.closeEntry()
                                        savedCount++
                                    }
                                }
                            }
                        }
                    }
                } finally {
                    progressJob.cancel()
                }
            }

            currentCoroutineContext().ensureActive()
            if (savedCount == 0) {
                return ZipExportState.Failed(filter, "Couldn't download any ${filterLabel(filter)}.")
            }

            val sizeBytes = withContext(ioDispatcher) { tempZip.length() }
            val savedUri = saver.save(
                source = tempZip,
                displayName = zipName,
                mimeType = "application/zip",
                kind = SaveKind.DOCUMENT,
            )
            return ZipExportState.Completed(
                filter = filter,
                fileName = zipName,
                savedCount = savedCount,
                savedUri = savedUri,
                sizeBytes = sizeBytes,
            )
        } catch (e: CancellationException) {
            cancelActiveDownload()
            throw e
        } catch (e: Exception) {
            return ZipExportState.Failed(filter, e.message ?: "Export failed.")
        } finally {
            activeFileId = 0
            withContext(ioDispatcher) {
                tempZip.delete()
            }
        }
    }

    private data class ExportItem(
        val messageId: Long,
        val fileId: Int,
        val displayName: String,
    )

    private suspend fun collectMatchingMessages(
        chatId: Long,
        filter: MediaFilter,
    ): List<ExportItem> {
        val seenIds = mutableSetOf<Long>()
        val items = mutableListOf<ExportItem>()
        for (tdFilter in tdFiltersFor(filter)) {
            var fromMessageId = 0L
            while (true) {
                currentCoroutineContext().ensureActive()
                val page = client.send<TdApi.FoundChatMessages>(
                    TdApi.SearchChatMessages(
                        chatId,
                        null,
                        "",
                        null,
                        fromMessageId,
                        0,
                        PAGE_LIMIT,
                        tdFilter,
                    ),
                )
                val found = page.messages.orEmpty().filterNotNull()
                if (found.isEmpty()) break
                for (msg in found) {
                    if (!seenIds.add(msg.id)) continue
                    val media = msg.content?.let { MediaMapper.map(it) } ?: continue
                    val item = toExportItem(msg.id, media) ?: continue
                    items += item
                }
                val next = page.nextFromMessageId
                if (next == 0L || next == fromMessageId) break
                fromMessageId = next
            }
        }
        return items.sortedBy { it.messageId }
    }

    private suspend fun downloadToCache(fileId: Int): String? {
        activeFileId = fileId
        return try {
            val file = client.send<TdApi.File>(
                TdApi.DownloadFile(fileId, DOWNLOAD_PRIORITY, 0L, 0L, true),
            )
            val local = file.local
            if (local?.isDownloadingCompleted == true && !local.path.isNullOrEmpty()) {
                local.path
            } else {
                null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: TdException) {
            null
        } finally {
            if (activeFileId == fileId) activeFileId = 0
        }
    }

    internal companion object {
        private const val PAGE_LIMIT = 100
        private const val DOWNLOAD_PRIORITY = 16
        private val unsafeChars = Regex("""[^a-zA-Z0-9._ -]+""")

        fun tdFiltersFor(filter: MediaFilter): List<TdApi.SearchMessagesFilter> = when (filter) {
            MediaFilter.PHOTOS -> listOf(TdApi.SearchMessagesFilterPhoto())
            MediaFilter.VIDEOS -> listOf(TdApi.SearchMessagesFilterVideo())
            MediaFilter.AUDIO -> listOf(
                TdApi.SearchMessagesFilterAudio(),
                TdApi.SearchMessagesFilterVoiceNote(),
            )
            MediaFilter.FILES -> listOf(TdApi.SearchMessagesFilterDocument())
            MediaFilter.ALL -> listOf(
                TdApi.SearchMessagesFilterPhoto(),
                TdApi.SearchMessagesFilterVideo(),
                TdApi.SearchMessagesFilterAudio(),
                TdApi.SearchMessagesFilterVoiceNote(),
                TdApi.SearchMessagesFilterDocument(),
            )
        }

        fun filterLabel(filter: MediaFilter): String = when (filter) {
            MediaFilter.ALL -> "media files"
            MediaFilter.PHOTOS -> "photos"
            MediaFilter.VIDEOS -> "videos"
            MediaFilter.AUDIO -> "audio files"
            MediaFilter.FILES -> "documents"
        }

        fun buildZipFileName(chatTitle: String, filter: MediaFilter): String {
            val safeTitle = chatTitle
                .trim()
                .replace(unsafeChars, "_")
                .replace(Regex("""\s+"""), "_")
                .trim('_', '.', ' ')
                .take(36)
                .ifBlank { "chat" }
            val suffix = when (filter) {
                MediaFilter.ALL -> "media"
                MediaFilter.PHOTOS -> "photos"
                MediaFilter.VIDEOS -> "videos"
                MediaFilter.AUDIO -> "audio"
                MediaFilter.FILES -> "files"
            }
            return "MOVRA_${safeTitle}_${suffix}.zip"
        }

        fun uniqueEntryName(rawName: String, usedNames: MutableSet<String>): String {
            val sanitized = rawName
                .substringAfterLast('/')
                .substringAfterLast('\\')
                .replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), "_")
                .replace("..", "_")
                .trim('.', ' ')
                .ifBlank { "file" }
            if (usedNames.add(sanitized)) return sanitized
            val dot = sanitized.lastIndexOf('.')
            val base = if (dot > 0) sanitized.substring(0, dot) else sanitized
            val ext = if (dot > 0) sanitized.substring(dot) else ""
            var i = 2
            while (true) {
                val candidate = "$base ($i)$ext"
                if (usedNames.add(candidate)) return candidate
                i++
            }
        }

        private fun toExportItem(messageId: Long, media: MediaUi): ExportItem? = when (media) {
            is MediaUi.Photo -> ExportItem(messageId, media.fullFileId, "photo_$messageId.jpg")
            is MediaUi.Gif -> ExportItem(
                messageId,
                media.fileId,
                media.fileName?.takeIf { it.isNotBlank() } ?: "gif_$messageId.gif",
            )
            is MediaUi.Video -> ExportItem(
                messageId,
                media.fileId,
                media.fileName?.takeIf { it.isNotBlank() } ?: "video_$messageId.mp4",
            )
            is MediaUi.Voice -> ExportItem(messageId, media.fileId, "voice_$messageId.ogg")
            is MediaUi.Audio -> ExportItem(
                messageId,
                media.fileId,
                media.title?.takeIf { it.isNotBlank() } ?: "audio_$messageId.mp3",
            )
            is MediaUi.Document -> ExportItem(
                messageId,
                media.fileId,
                media.fileName.ifBlank { "file_$messageId" },
            )
            is MediaUi.Album, is MediaUi.Sticker, MediaUi.Unsupported -> null
        }
    }
}
