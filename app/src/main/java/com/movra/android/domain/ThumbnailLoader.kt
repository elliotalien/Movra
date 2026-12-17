package com.movra.android.domain

import com.movra.android.td.TdClient
import com.movra.android.td.TdException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi

sealed interface ThumbnailState {
    data object Loading : ThumbnailState
    data class Ready(val path: String) : ThumbnailState
    data object Failed : ThumbnailState
}

/**
 * Downloads small thumbnails through TDLib with a byte limit and resolves
 * them to local file paths. Duplicate observers share one download; results
 * are kept in a small in-memory LRU cache keyed by file id.
 *
 * Files observed with `complete = true` (stickers) are downloaded in full and
 * only reported ready once TDLib has the whole file: a partial TGS, WebP or
 * WebM prefix cannot be decoded.
 */
class ThumbnailLoader(
    private val client: TdClient,
    private val scope: CoroutineScope
) {
    private val lock = Any()
    private val states = mutableMapOf<Int, MutableStateFlow<ThumbnailState>>()
    private val requested = mutableSetOf<Int>()
    private val completeOnly = mutableSetOf<Int>()

    init {
        scope.launch {
            client.updates.collect { update ->
                if (update is TdApi.UpdateFile) {
                    val file = update.file
                    synchronized(lock) {
                        val flow = states[file.id] ?: return@synchronized
                        usablePath(file, file.id in completeOnly)?.let {
                            flow.value = ThumbnailState.Ready(it)
                        }
                    }
                }
            }
        }
    }

    fun observe(fileId: Int, complete: Boolean = false): StateFlow<ThumbnailState> = synchronized(lock) {
        val flow = states.getOrPut(fileId) { MutableStateFlow<ThumbnailState>(ThumbnailState.Loading) }
        while (states.size > MAX_ENTRIES) {
            val eldest = states.keys.firstOrNull { it != fileId } ?: break
            states.remove(eldest)
            requested.remove(eldest)
            completeOnly.remove(eldest)
        }
        if (complete && completeOnly.add(fileId)) {
            // A limited request for the same file must not satisfy a full one.
            requested.remove(fileId)
        }
        if (requested.add(fileId)) {
            flow.value = ThumbnailState.Loading
            scope.launch {
                try {
                    val limit = if (complete) 0L else LIMIT_BYTES.toLong()
                    val file = client.send<TdApi.File>(
                        TdApi.DownloadFile(fileId, PRIORITY, 0L, limit, false)
                    )
                    usablePath(file, complete)?.let { flow.value = ThumbnailState.Ready(it) }
                    // Otherwise the prefix/completion arrives via UpdateFile above.
                } catch (e: TdException) {
                    synchronized(lock) { requested.remove(fileId) }
                    flow.value = ThumbnailState.Failed
                }
            }
        }
        flow
    }

    private companion object {
        /**
         * A limited download may stop at the byte limit with a usable prefix
         * even though it never "completes"; complete-only files need it all.
         */
        fun usablePath(file: TdApi.File, complete: Boolean): String? {
            val local = file.local ?: return null
            if (local.path.isNullOrEmpty()) return null
            val usable = local.isDownloadingCompleted ||
                (!complete && local.downloadedPrefixSize > 0)
            return if (usable) local.path else null
        }

        const val PRIORITY = 1
        const val LIMIT_BYTES = 64 * 1024
        const val MAX_ENTRIES = 128
    }
}
