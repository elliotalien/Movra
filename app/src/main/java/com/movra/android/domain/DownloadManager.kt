package com.movra.android.domain

import com.movra.android.data.PendingJobRecord
import com.movra.android.data.PendingJobs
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
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import java.io.File

enum class DownloadStatus { QUEUED, DOWNLOADING, DONE, FAILED, CANCELLED }

data class DownloadState(
    val fileId: Int,
    val status: DownloadStatus,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val error: String? = null,
    /**
     * TDLib's local copy, set only once the whole file is there. While a
     * download runs TDLib reports a temp file with missing parts, which no
     * player or decoder can open, so that path is never published.
     */
    val localPath: String? = null,
    val displayName: String = "",
    val startedAtEpochMs: Long = 0L,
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

data class DownloadFailure(
    val fileId: Int,
    val name: String,
    val error: String,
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
    private val pendingStore: PendingJobs? = null,
    private val savedUriFor: (chatId: Long, messageId: Long, fileId: Int) -> String? = { _, _, _ -> null }
) {
    /** Set by the visible chat screen so retry-refreshes update its bubbles. */
    var onMessageRefreshed: ((chatId: Long, messageId: Long) -> Unit)? = null

    /** The saved MediaStore URI for a file, if it was downloaded before. */
    fun savedUri(chatId: Long, messageId: Long, fileId: Int): String? =
        savedUriFor(chatId, messageId, fileId)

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

    private val _failures = MutableSharedFlow<DownloadFailure>(extraBufferCapacity = 32)
    val failures: SharedFlow<DownloadFailure> = _failures.asSharedFlow()

    /** Local cache copies fetched only for inline GIF/animation playback. */
    private val _previewPaths = MutableStateFlow<Map<Int, String>>(emptyMap())
    val previewPaths: StateFlow<Map<Int, String>> = _previewPaths.asStateFlow()
    private val previewJobs = mutableSetOf<Int>()

    private val jobs = mutableMapOf<Int, Job>()
    private val finishing = mutableSetOf<Int>()
    private val finishJobs = mutableMapOf<Int, CoroutineJob>()
    private var restoreJob: CoroutineJob? = null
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

    /**
     * Re-enqueues jobs that were queued/in flight when the process died.
     * TDLib file ids only last as long as the client that issued them, so a
     * saved id may now belong to a different file: each job's file is looked
     * up again from its message.
     */
    fun restorePending() {
        val store = pendingStore ?: return
        restoreJob?.cancel()
        restoreJob = scope.launch {
            store.load().forEach { saved ->
                val fileId = try {
                    currentFileId(saved.chatId, saved.messageId)
                } catch (e: TdException) {
                    null
                } ?: return@forEach
                enqueue(saved.chatId, saved.messageId, fileId, saved.displayName, saved.mimeType, saved.kind)
            }
        }
    }

    /** The id TDLib currently uses for the downloadable file of a message. */
    private suspend fun currentFileId(chatId: Long, messageId: Long): Int? {
        val message = client.send<TdApi.Message>(TdApi.GetMessage(chatId, messageId))
        return when (val media = message.content?.let { MediaMapper.map(it) }) {
            is MediaUi.Photo -> media.fullFileId
            is MediaUi.Video -> media.fileId
            is MediaUi.Voice -> media.fileId
            is MediaUi.Audio -> media.fileId
            is MediaUi.Document -> media.fileId
            is MediaUi.Gif -> media.fileId
            else -> null
        }
    }

    init {
        scope.launch {
            client.updates.collect { update ->
                if (update is TdApi.UpdateFile) {
                    onFileUpdate(update.file)
                    onPreviewUpdate(update.file)
                }
            }
        }
    }

    /**
     * Fetches an animation into TDLib's cache so it can loop inline in chat.
     * This is a preview only: nothing is saved to the gallery and no
     * completion notification is emitted.
     */
    fun ensurePreview(fileId: Int) {
        if (_previewPaths.value.containsKey(fileId) || !previewJobs.add(fileId)) return
        scope.launch {
            try {
                val file = client.send<TdApi.File>(
                    TdApi.DownloadFile(fileId, PREVIEW_PRIORITY, 0L, 0L, false)
                )
                val local = file.local
                if (local?.isDownloadingCompleted == true && !local.path.isNullOrEmpty()) {
                    _previewPaths.value = _previewPaths.value + (fileId to local.path)
                    previewJobs.remove(fileId)
                    MediaRuntime.cache?.trackStreamedFile(fileId, local.downloadedSize)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                previewJobs.remove(fileId)
            }
        }
    }

    private fun onPreviewUpdate(file: TdApi.File) {
        if (file.id !in previewJobs) return
        val local = file.local
        if (local?.isDownloadingCompleted == true && !local.path.isNullOrEmpty()) {
            _previewPaths.value = _previewPaths.value + (file.id to local.path)
            previewJobs.remove(file.id)
        }
    }

    fun enqueue(chatId: Long, messageId: Long, fileId: Int, displayName: String, mimeType: String, kind: SaveKind) {
        val current = _states.value[fileId]
        if (current != null && current.status != DownloadStatus.FAILED && current.status != DownloadStatus.CANCELLED) {
            return
        }
        // Already saved in an earlier session for this message: don't fetch
        // and save a second copy just because TDLib handed out a new file id.
        if (savedUriFor(chatId, messageId, fileId) != null) {
            setState(DownloadState(fileId, DownloadStatus.DONE))
            return
        }
        val job = Job(chatId, messageId, fileId, displayName, mimeType, kind)
        jobs[fileId] = job
        setState(
            DownloadState(
                fileId = fileId,
                status = DownloadStatus.QUEUED,
                displayName = displayName,
                startedAtEpochMs = System.currentTimeMillis(),
            )
        )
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

    /** Stops every queued, in-flight, and pending-restore download immediately. */
    fun cancelAll() {
        restoreJob?.cancel()
        restoreJob = null
        val targetIds = buildSet {
            addAll(active)
            addAll(queue)
            _states.value.forEach { (fileId, state) ->
                if (state.status == DownloadStatus.QUEUED || state.status == DownloadStatus.DOWNLOADING) {
                    add(fileId)
                }
            }
        }
        queue.clear()
        active.clear()
        targetIds.forEach { fileId ->
            generations[fileId] = generation(fileId) + 1
            finishJobs[fileId]?.cancel()
            scope.launch {
                try {
                    client.send<TdApi.Ok>(TdApi.CancelDownloadFile(fileId, false))
                } catch (e: TdException) {
                    // Best-effort cancel; local state settled below.
                }
            }
            val current = _states.value[fileId]
            if (current != null && current.status != DownloadStatus.DONE) {
                setState(current.copy(status = DownloadStatus.CANCELLED, error = null))
            }
        }
        val store = pendingStore
        if (store != null) {
            scope.launch { store.saveAll(emptyList()) }
        }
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
                val freshId = currentFileId(job.chatId, job.messageId)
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
                    localPath = local.path
                )
            )
            finishDownload(job, file)
        } else if (state.status == DownloadStatus.DOWNLOADING) {
            setState(
                state.copy(
                    downloadedBytes = local?.downloadedSize ?: state.downloadedBytes,
                    totalBytes = total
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
            val prev = _states.value[fileId]
            setState(
                DownloadState(
                    fileId = fileId,
                    status = DownloadStatus.DOWNLOADING,
                    displayName = job.displayName,
                    startedAtEpochMs = prev?.startedAtEpochMs?.takeIf { it > 0L }
                        ?: System.currentTimeMillis(),
                )
            )
            scope.launch {
                try {
                    val file = client.send<TdApi.File>(
                        TdApi.DownloadFile(fileId, PRIORITY, 0L, 0L, false)
                    )
                    val local = file.local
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
                        localPath = local.path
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
                    val message = e.message ?: "Save failed"
                    setState(
                        DownloadState(
                            fileId = job.fileId,
                            status = DownloadStatus.FAILED,
                            downloadedBytes = local.downloadedSize,
                            totalBytes = file.size,
                            error = message
                        )
                    )
                    _failures.tryEmit(DownloadFailure(job.fileId, job.displayName, message))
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
        _failures.tryEmit(DownloadFailure(fileId, jobs[fileId]?.displayName.orEmpty(), error))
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
        const val PREVIEW_PRIORITY = 4
    }
}
