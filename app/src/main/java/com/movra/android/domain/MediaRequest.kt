package com.movra.android.domain

/**
 * Describes a media item the viewers can show or stream. When [savedUri] is
 * present the viewer opens the already-downloaded copy; otherwise it previews
 * or streams from TDLib using [fileId] without saving anything to the gallery.
 */
data class MediaRequest(
    val fileId: Int = 0,
    val thumbFileId: Int? = null,
    /** Lower-resolution photo sizes ordered smallest to largest. */
    val previewFileIds: List<Int> = emptyList(),
    val mimeType: String = "application/octet-stream",
    val fileName: String? = null,
    val displayName: String = "",
    val sizeBytes: Long = 0L,
    val kind: SaveKind = SaveKind.IMAGE,
    val chatId: Long = 0L,
    val messageId: Long = 0L,
    val savedUri: String? = null,
    val loop: Boolean = false,
    val width: Int = 0,
    val height: Int = 0,
    /** Stable identity for cache reuse across app restarts (TDLib file ids can change). */
    val cacheKey: String = "",
) {
    fun stableCacheKey(label: String): String = cacheKey.ifBlank {
        if (chatId != 0L && messageId != 0L) "msg-$chatId-$messageId-$label" else "file-$fileId-$label"
    }
}
