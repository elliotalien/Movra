package com.movra.android.domain

import com.movra.android.td.TdClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

/**
 * Activity-scoped manager for one-click ZIP exports so navigating out of a
 * chat keeps the export running while the app stays open. Nothing is persisted
 * across app restarts, so force-stopping or closing the app never resumes an
 * old export unexpectedly.
 */
data class ZipExportMeta(
    val chatId: Long,
    val chatTitle: String,
    val startedAtEpochMs: Long,
)

class ZipExportManager(
    private val client: TdClient,
    private val scope: CoroutineScope,
) {
    private val _states = MutableStateFlow<Map<Long, ZipExportState>>(emptyMap())
    val states: StateFlow<Map<Long, ZipExportState>> = _states.asStateFlow()

    private val _meta = MutableStateFlow<Map<Long, ZipExportMeta>>(emptyMap())
    val meta: StateFlow<Map<Long, ZipExportMeta>> = _meta.asStateFlow()

    private val _completions = MutableSharedFlow<DownloadRecord>(extraBufferCapacity = 16)
    val completions: SharedFlow<DownloadRecord> = _completions.asSharedFlow()

    private val jobs = mutableMapOf<Long, Job>()
    private val exporters = mutableMapOf<Long, MediaZipExporter>()

    fun stateFor(chatId: Long): ZipExportState = _states.value[chatId] ?: ZipExportState.Idle

    fun start(
        chatId: Long,
        chatTitle: String,
        filter: MediaFilter,
        tempDir: File,
        saver: MediaStoreSaver,
    ) {
        if (jobs[chatId]?.isActive == true) return
        val startedAt = System.currentTimeMillis()
        val exporter = MediaZipExporter(client, saver, tempDir)
        exporters[chatId] = exporter
        _meta.value = _meta.value + (chatId to ZipExportMeta(chatId, chatTitle, startedAt))
        jobs[chatId] = scope.launch {
            try {
                val result = exporter.export(
                    chatId = chatId,
                    chatTitle = chatTitle,
                    filter = filter,
                    onProgress = { state -> setState(chatId, state) },
                )
                setState(chatId, result)
                if (result is ZipExportState.Completed) {
                    val now = System.currentTimeMillis()
                    _completions.tryEmit(
                        DownloadRecord(
                            fileId = result.savedUri.hashCode(),
                            name = result.fileName,
                            sizeBytes = result.sizeBytes,
                            savedUri = result.savedUri,
                            finishedAtEpochMs = now,
                            chatId = chatId,
                            messageId = now,
                        ),
                    )
                }
            } catch (_: CancellationException) {
                setState(chatId, ZipExportState.Cancelled(filter))
            } finally {
                if (exporters[chatId] === exporter) exporters.remove(chatId)
                jobs.remove(chatId)
                _meta.value = _meta.value - chatId
            }
        }
    }

    fun cancel(chatId: Long) {
        exporters[chatId]?.cancelActiveDownload()
        jobs[chatId]?.cancel()
        jobs.remove(chatId)
        exporters.remove(chatId)
        val current = _states.value[chatId]
        if (current is ZipExportState.Scanning || current is ZipExportState.Running) {
            val filter = when (current) {
                is ZipExportState.Scanning -> current.filter
                is ZipExportState.Running -> current.filter
                else -> MediaFilter.ALL
            }
            setState(chatId, ZipExportState.Cancelled(filter))
        }
    }

    fun cancelAll() {
        val activeIds = (jobs.keys + exporters.keys).toSet()
        activeIds.forEach { cancel(it) }
    }

    fun dismiss(chatId: Long) {
        if (jobs[chatId]?.isActive != true) {
            _states.value = _states.value - chatId
        }
    }

    private fun setState(chatId: Long, state: ZipExportState) {
        _states.value = _states.value + (chatId to state)
    }
}
