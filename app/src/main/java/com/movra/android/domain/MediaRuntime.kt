package com.movra.android.domain

import com.movra.android.td.TdClient

/**
 * Process-wide media services shared by the chat screen and the full-screen
 * viewer activities. Initialized once the Telegram session is ready.
 */
object MediaRuntime {
    @Volatile var client: TdClient? = null
    @Volatile var downloadManager: DownloadManager? = null
    @Volatile var cache: MediaCache? = null
    @Volatile var savedUriFor: (chatId: Long, messageId: Long, fileId: Int) -> String? =
        { _, _, _ -> null }

    fun install(
        client: TdClient,
        downloadManager: DownloadManager,
        cache: MediaCache,
        savedUriFor: (chatId: Long, messageId: Long, fileId: Int) -> String?,
    ) {
        this.client = client
        this.downloadManager = downloadManager
        this.cache = cache
        this.savedUriFor = savedUriFor
    }

    fun clear() {
        client = null
        downloadManager = null
        cache = null
        savedUriFor = { _, _, _ -> null }
    }

    /** True while the user-initiated download manager owns this file. */
    fun isExplicitDownloadActive(fileId: Int): Boolean {
        val status = downloadManager?.states?.value?.get(fileId)?.status ?: return false
        return status == DownloadStatus.QUEUED || status == DownloadStatus.DOWNLOADING
    }
}
