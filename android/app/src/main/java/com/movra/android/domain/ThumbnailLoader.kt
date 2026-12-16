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
 */
class ThumbnailLoader(
    private val client: TdClient,
    private val scope: CoroutineScope
) {
    private val lock = Any()
    private val states = mutableMapOf<Int, MutableStateFlow<ThumbnailState>>()
    private val requested = mutableSetOf<Int>()

    init {
        scope.launch {
            client.updates.collect { update ->
                if (update is TdApi.UpdateFile) {
                    val file = update.file
                    val local = file.local
                    // A limited download may stop at the byte limit with a
                    // usable prefix even though it never "completes".
                    val usable = local != null && !local.path.isNullOrEmpty() &&
                        (local.isDownloadingCompleted || local.downloadedPrefixSize > 0)
                    if (usable) {
                        synchronized(lock) {
                            states[file.id]?.value = ThumbnailState.Ready(local!!.path)
                        }
                    }
                }
            }
        }
    }

    fun observe(fileId: Int): StateFlow<ThumbnailState> = synchronized(lock) {
        val flow = states.getOrPut(fileId) { MutableStateFlow<ThumbnailState>(ThumbnailState.Loading) }
        while (states.size > MAX_ENTRIES) {
            val eldest = states.keys.firstOrNull { it != fileId } ?: break
            states.remove(eldest)
            requested.remove(eldest)
        }
        if (requested.add(fileId)) {
            flow.value = ThumbnailState.Loading
            scope.launch {
                try {
                    val file = client.send<TdApi.File>(
                        TdApi.DownloadFile(fileId, PRIORITY, 0L, LIMIT_BYTES.toLong(), false)
                    )
                    val local = file.local
                    val usable = local != null && !local.path.isNullOrEmpty() &&
                        (local.isDownloadingCompleted || local.downloadedPrefixSize > 0)
                    if (usable) {
                        flow.value = ThumbnailState.Ready(local!!.path)
                    }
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
        const val PRIORITY = 1
        const val LIMIT_BYTES = 64 * 1024
        const val MAX_ENTRIES = 128
    }
}
