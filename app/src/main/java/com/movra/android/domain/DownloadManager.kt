package com.movra.android.domain

import com.movra.android.data.PendingJobRecord
import com.movra.android.data.PendingJobsStore
import com.movra.android.td.TdClient
import com.movra.android.td.TdException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job as CoroutineJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.drinkless.tdlib.TdApi
import java.io.File

enum class DownloadStatus { QUEUED, DOWNLOADING, DONE, FAILED, CANCELLED }

data class DownloadState(
    val fileId: Int,
    val status: DownloadStatus,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val error: String? = null,
    val localPath: String? = null
)

data class DownloadRecord(
    val fileId: Int,
    val name: String,
    val sizeBytes: Long,
    val savedUri: String,
    val finishedAtEpochMs: Long,
    val chatId: Long = 0L,
    val messageId: Long = 0L
)

/**
 * Queueing wrapper over TDLib `downloadFile`: at most [MAX_CONCURRENT]
 * active transfers, progress from `updateFile`, completion streamed into
 * [MediaStoreSaver]. Expired file references fail with error "expired" and
 * can be retried (which refreshes the message first).
 */
class DownloadManager(
    private val client: TdClient,
    private val saver: MediaStoreSaver,
    private val scope: CoroutineScope,
    private val pendingStore: PendingJobsStore? = null,
    private val savedUriFor: (chatId: Long, messageId: Long, fileId: Int) -> String? = { _, _, _ -> null }
) {
    /** Set by the visible chat screen so retry-refreshes update its bubbles. */
    var onMessageRefreshed: ((chatId: Long, messageId: Long) -> Unit)? = null

    /** The saved MediaStore URI for a file, if it was downloaded before. */
    fun savedUri(chatId: Long, messageId: Long, fileId: Int): String? =
        savedUriFor(chatId, messageId, fileId)

    /**
     * Starts the download (if needed) and waits for TDLib to create the local
     * file. The path is playable while the download is still running.
     */
    suspend fun playablePath(
        chatId: Long,
        messageId: Long,
        fileId: Int,
        displayName: String,
        mimeType: String,
        kind: SaveKind
    ): String? {
        enqueue(chatId, messageId, fileId, displayName, mimeType, kind)
        _states.value[fileId]?.localPath?.let { return it }
        return withTimeoutOrNull(STREAM_WAIT_MS) {
            states.first { map ->
                val state = map[fileId]
                state == null ||
                    state.localPath != null ||
                    state.status == DownloadStatus.FAILED ||
                    state.status == DownloadStatus.CANCELLED
            }[fileId]?.localPath
        }
    }
    private data class Job(
        val chatId: Long,
        val messageId: Long,
        val fileId: Int,
        val displayName: String,
        val mimeType: String,
        val kind: SaveKind
    )

    private val _states = MutableStateFlow<Map<Int, DownloadState>>(emptyMap())
    val states: StateFlow<Map<Int, DownloadState>> = _states.asStateFlow()

    private val _completions = MutableSharedFlow<DownloadRecord>(replay = 16, extraBufferCapacity = 64)
    val completions: SharedFlow<DownloadRecord> = _completions.asSharedFlow()

    private val jobs = mutableMapOf<Int, Job>()
    private val finishing = mutableSetOf<Int>()
    private val finishJobs = mutableMapOf<Int, CoroutineJob>()
    private val generations = mutableMapOf<Int, Int>()
    private val active = mutableSetOf<Int>()
    private val queue = ArrayDeque<Int>()

    private fun generation(fileId: Int): Int = generations[fileId] ?: 0

    private fun persistPending() {
        val store = pendingStore ?: return
        val pending = jobs.values
            .filter { job ->
                val status = _states.value[job.fileId]?.status
                status == DownloadStatus.QUEUED || status == DownloadStatus.DOWNLOADING
            }
            .map { job ->
                PendingJobRecord(job.chatId, job.messageId, job.fileId, job.displayName, job.mimeType, job.kind)
            }
        scope.launch { store.saveAll(pending) }
    }

    /** Re-enqueues jobs that were queued/in flight when the process died. */
    fun restorePending() {
        val store = pendingStore ?: return
        scope.launch {
            store.load().forEach { saved ->
                enqueue(saved.chatId, saved.messageId, saved.fileId, saved.displayName, saved.mimeType, saved.kind)
            }
        }
    }

    init {
        scope.launch {
            client.updates.collect { update ->
                if (update is TdApi.UpdateFile) onFileUpdate(update.file)
            }
        }
    }

    fun enqueue(chatId: Long, messageId: Long, fileId: Int, displayName: String, mimeType: String, kind: SaveKind) {
        val current = _states.value[fileId]
        if (current != null && current.status != DownloadStatus.FAILED && current.status != DownloadStatus.CANCELLED) {
            return
        }
        val job = Job(chatId, messageId, fileId, displayName, mimeType, kind)
        jobs[fileId] = job
        setState(DownloadState(fileId, DownloadStatus.QUEUED))
        queue.addLast(fileId)
        persistPending()
        pump()
    }

    fun cancel(fileId: Int) {
        val state = _states.value[fileId] ?: return
        if (state.status == DownloadStatus.DONE || state.status == DownloadStatus.CANCELLED) return
        generations[fileId] = generation(fileId) + 1
        finishJobs[fileId]?.cancel()
        scope.launch {
            try {
                client.send<TdApi.Ok>(TdApi.CancelDownloadFile(fileId, false))
            } catch (e: TdException) {
                // Cancellation is best-effort; local state already settled below.
            }
        }
        queue.remove(fileId)
        active.remove(fileId)
        setState(state.copy(status = DownloadStatus.CANCELLED, error = null))
        persistPending()
        pump()
    }

    fun resume(fileId: Int) {
        val job = jobs[fileId] ?: return
        val state = _states.value[fileId] ?: return
        if (state.status != DownloadStatus.FAILED && state.status != DownloadStatus.CANCELLED) return
        setState(DownloadState(fileId, DownloadStatus.QUEUED))
        queue.addLast(fileId)
        pump()
    }

    fun retry(fileId: Int) {
        val job = jobs[fileId] ?: return
        scope.launch {
            try {
                val message = client.send<TdApi.Message>(TdApi.GetMessage(job.chatId, job.messageId))
                val fresh = message.content?.let { MediaMapper.map(it) }
                val freshId = when (fresh) {
                    is MediaUi.Photo -> fresh.fullFileId
                    is MediaUi.Video -> fresh.fileId
                    is MediaUi.Voice -> fresh.fileId
                    is MediaUi.Audio -> fresh.fileId
                    is MediaUi.Document -> fresh.fileId
                    is MediaUi.Gif -> fresh.fileId
                    else -> null
                }
                if (freshId != null && freshId != fileId) {
                    jobs.remove(fileId)
                    _states.value = _states.value - fileId
                    onMessageRefreshed?.invoke(job.chatId, job.messageId)
                    enqueue(job.chatId, job.messageId, freshId, job.displayName, job.mimeType, job.kind)
                } else {
                    resume(fileId)
                }
            } catch (e: TdException) {
                fail(fileId, errorText(e))
            }
        }
    }

    private fun onFileUpdate(file: TdApi.File) {
        val job = jobs[file.id] ?: return
        val state = _states.value[file.id] ?: return
        if (state.status == DownloadStatus.CANCELLED || state.status == DownloadStatus.DONE) return
        val local = file.local
        val localPath = local?.path?.takeIf { it.isNotEmpty() } ?: state.localPath
        val total = when {
            file.size > 0 -> file.size
            file.expectedSize > 0 -> file.expectedSize
            else -> state.totalBytes
        }
        if (local?.isDownloadingCompleted == true && !local.path.isNullOrEmpty()) {
            setState(
                state.copy(
                    status = DownloadStatus.DOWNLOADING,
                    downloadedBytes = local.downloadedSize,
                    totalBytes = total,
                    localPath = localPath
                )
            )
            finishDownload(job, file)
        } else if (state.status == DownloadStatus.DOWNLOADING) {
            setState(
                state.copy(
                    downloadedBytes = local?.downloadedSize ?: state.downloadedBytes,
                    totalBytes = total,
                    localPath = localPath
                )
            )
        }
    }

    private fun pump() {
        while (active.size < MAX_CONCURRENT && queue.isNotEmpty()) {
            val fileId = queue.removeFirst()
            val job = jobs[fileId] ?: continue
            if (_states.value[fileId]?.status != DownloadStatus.QUEUED) continue
            active.add(fileId)
            setState(DownloadState(fileId, DownloadStatus.DOWNLOADING))
            scope.launch {
                try {
                    val file = client.send<TdApi.File>(
                        TdApi.DownloadFile(fileId, PRIORITY, 0L, 0L, false)
                    )
                    val local = file.local
                    val localPath = local?.path?.takeIf { it.isNotEmpty() }
                    if (localPath != null) {
                        val current = _states.value[fileId]
                        if (current != null && current.status == DownloadStatus.DOWNLOADING && current.localPath != localPath) {
                            setState(current.copy(localPath = localPath))
                        }
                    }
                    if (local?.isDownloadingCompleted == true && !local.path.isNullOrEmpty()) {
                        finishDownload(job, file)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: TdException) {
                    fail(fileId, errorText(e))
                } catch (e: Exception) {
                    fail(fileId, e.message ?: "Download failed")
                }
            }
        }
    }

    private fun finishDownload(job: Job, file: TdApi.File) {
        if (!finishing.add(job.fileId)) return
        val local = file.local ?: run {
            finishing.remove(job.fileId)
            return
        }
        val capturedGeneration = generation(job.fileId)
        val finishJob = scope.launch {
            try {
                // Already saved in a previous process life: don't save twice.
                val existingUri = savedUriFor(job.chatId, job.messageId, job.fileId)
                val uri = existingUri
                    ?: saver.save(File(local.path), job.displayName, job.mimeType, job.kind)
                if (generation(job.fileId) != capturedGeneration ||
                    _states.value[job.fileId]?.status == DownloadStatus.CANCELLED
                ) {
                    // Cancelled while saving: remove the just-saved copy.
                    if (existingUri == null) saver.deleteSaved(uri)
                    return@launch
                }
                val total = when {
                    file.size > 0 -> file.size
                    file.expectedSize > 0 -> file.expectedSize
                    else -> local.downloadedSize
                }
                setState(
                    DownloadState(
                        fileId = job.fileId,
                        status = DownloadStatus.DONE,
                        downloadedBytes = total,
                        totalBytes = total,
                        localPath = _states.value[job.fileId]?.localPath ?: local.path?.takeIf { it.isNotEmpty() }
                    )
                )
                _completions.tryEmit(
                    DownloadRecord(
                        fileId = job.fileId,
                        name = job.displayName,
                        sizeBytes = total,
                        savedUri = uri,
                        finishedAtEpochMs = System.currentTimeMillis(),
                        chatId = job.chatId,
                        messageId = job.messageId
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generation(job.fileId) == capturedGeneration) {
                    setState(
                        DownloadState(
                            fileId = job.fileId,
                            status = DownloadStatus.FAILED,
                            downloadedBytes = local.downloadedSize,
                            totalBytes = file.size,
                            error = e.message ?: "Save failed"
                        )
                    )
                }
            } finally {
                finishing.remove(job.fileId)
                finishJobs.remove(job.fileId)
                active.remove(job.fileId)
                persistPending()
                pump()
            }
        }
        finishJobs[job.fileId] = finishJob
    }

    private fun fail(fileId: Int, error: String) {
        val state = _states.value[fileId] ?: return
        setState(state.copy(status = DownloadStatus.FAILED, error = error))
        active.remove(fileId)
        queue.remove(fileId)
        persistPending()
        pump()
    }

    private fun setState(state: DownloadState) {
        _states.value = _states.value + (state.fileId to state)
    }

    private fun errorText(e: TdException): String = when {
        e.message.contains("FILE_REFERENCE_EXPIRED") -> "File expired. Tap to retry."
        e.errorCode == 420 && e.floodWaitSeconds != null ->
            "Too many attempts. Try again in ${e.floodWaitSeconds} seconds."
        else -> e.message
    }

    private companion object {
        const val MAX_CONCURRENT = 2
        const val PRIORITY = 32
        const val STREAM_WAIT_MS = 45_000L
    }
}
