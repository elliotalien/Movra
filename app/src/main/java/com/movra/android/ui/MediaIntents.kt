package com.movra.android.ui

import android.content.Intent
import com.movra.android.domain.MediaRequest
import com.movra.android.domain.SaveKind

private const val KEY_FILE_ID = "com.movra.android.extra.FILE_ID"
private const val KEY_THUMB_ID = "com.movra.android.extra.THUMB_ID"
private const val KEY_PREVIEW_IDS = "com.movra.android.extra.PREVIEW_IDS"
private const val KEY_MIME = "com.movra.android.extra.MIME"
private const val KEY_FILE_NAME = "com.movra.android.extra.FILE_NAME"
private const val KEY_DISPLAY_NAME = "com.movra.android.extra.DISPLAY_NAME"
private const val KEY_SIZE = "com.movra.android.extra.SIZE"
private const val KEY_KIND = "com.movra.android.extra.KIND"
private const val KEY_CHAT_ID = "com.movra.android.extra.CHAT_ID"
private const val KEY_MESSAGE_ID = "com.movra.android.extra.MESSAGE_ID"
private const val KEY_SAVED_URI = "com.movra.android.extra.SAVED_URI"
private const val KEY_LOOP = "com.movra.android.extra.LOOP"
private const val KEY_WIDTH = "com.movra.android.extra.WIDTH"
private const val KEY_HEIGHT = "com.movra.android.extra.HEIGHT"

internal fun Intent.putMediaRequest(request: MediaRequest): Intent = apply {
    putExtra(KEY_FILE_ID, request.fileId)
    putExtra(KEY_THUMB_ID, request.thumbFileId ?: -1)
    putExtra(KEY_PREVIEW_IDS, request.previewFileIds.toIntArray())
    putExtra(KEY_MIME, request.mimeType)
    putExtra(KEY_FILE_NAME, request.fileName)
    putExtra(KEY_DISPLAY_NAME, request.displayName)
    putExtra(KEY_SIZE, request.sizeBytes)
    putExtra(KEY_KIND, request.kind.name)
    putExtra(KEY_CHAT_ID, request.chatId)
    putExtra(KEY_MESSAGE_ID, request.messageId)
    putExtra(KEY_SAVED_URI, request.savedUri)
    putExtra(KEY_LOOP, request.loop)
    putExtra(KEY_WIDTH, request.width)
    putExtra(KEY_HEIGHT, request.height)
}

internal fun Intent.getMediaRequest(): MediaRequest {
    val kindName = getStringExtra(KEY_KIND)
    val kind = runCatching { SaveKind.valueOf(kindName ?: "") }.getOrDefault(SaveKind.IMAGE)
    return MediaRequest(
        fileId = getIntExtra(KEY_FILE_ID, 0),
        thumbFileId = getIntExtra(KEY_THUMB_ID, -1).takeIf { it > 0 },
        previewFileIds = getIntArrayExtra(KEY_PREVIEW_IDS)?.toList().orEmpty(),
        mimeType = getStringExtra(KEY_MIME) ?: "application/octet-stream",
        fileName = getStringExtra(KEY_FILE_NAME),
        displayName = getStringExtra(KEY_DISPLAY_NAME) ?: "",
        sizeBytes = getLongExtra(KEY_SIZE, 0L),
        kind = kind,
        chatId = getLongExtra(KEY_CHAT_ID, 0L),
        messageId = getLongExtra(KEY_MESSAGE_ID, 0L),
        savedUri = getStringExtra(KEY_SAVED_URI),
        loop = getBooleanExtra(KEY_LOOP, false),
        width = getIntExtra(KEY_WIDTH, 0),
        height = getIntExtra(KEY_HEIGHT, 0),
    )
}
