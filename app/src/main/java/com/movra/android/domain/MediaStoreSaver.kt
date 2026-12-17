package com.movra.android.domain

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Minimal MediaStore surface used by [MediaStoreSaver]. Values travel as
 * plain maps (instead of `ContentValues`, an android.jar stub on the JVM)
 * and are converted only at this Android boundary.
 */
interface MediaGateway {
    fun insert(kind: SaveKind, values: Map<String, Any?>): String?
    fun openOutput(uri: String): OutputStream?
    fun update(uri: String, values: Map<String, Any?>): Int
    fun delete(uri: String): Int
}

class AndroidMediaGateway(private val resolver: ContentResolver) : MediaGateway {
    override fun insert(kind: SaveKind, values: Map<String, Any?>): String? {
        val collection = when (kind) {
            SaveKind.IMAGE -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            SaveKind.VIDEO -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            SaveKind.AUDIO -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            SaveKind.DOCUMENT -> MediaStore.Downloads.EXTERNAL_CONTENT_URI
        }
        return resolver.insert(collection, values.toContentValues())?.toString()
    }

    override fun openOutput(uri: String): OutputStream? = resolver.openOutputStream(Uri.parse(uri))

    override fun update(uri: String, values: Map<String, Any?>): Int =
        resolver.update(Uri.parse(uri), values.toContentValues(), null, null)

    override fun delete(uri: String): Int = resolver.delete(Uri.parse(uri), null, null)

    private fun Map<String, Any?>.toContentValues(): ContentValues {
        val values = ContentValues()
        forEach { (key, value) ->
            when (value) {
                is String -> values.put(key, value)
                is Int -> values.put(key, value)
                is Long -> values.put(key, value)
                is Boolean -> values.put(key, value)
            }
        }
        return values
    }
}

enum class SaveKind { IMAGE, VIDEO, AUDIO, DOCUMENT }

/**
 * Streams a downloaded file into Android media storage. The entry is
 * inserted pending, filled, then published; any failure deletes the pending
 * entry so no partial file is left visible.
 */
open class MediaStoreSaver(
    private val gateway: MediaGateway,
    private val ioDispatcher: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.IO
) {

    open suspend fun save(source: File, displayName: String, mimeType: String, kind: SaveKind): String =
        saveStream(displayName, mimeType, kind) { source.inputStream() }

    /** Saves bytes from an already-openable source (file path or content URI). */
    open suspend fun saveStream(
        displayName: String,
        mimeType: String,
        kind: SaveKind,
        openInput: () -> java.io.InputStream?,
    ): String = withContext(ioDispatcher) {
        val relativePath = when (kind) {
            SaveKind.IMAGE, SaveKind.VIDEO -> "DCIM/MOVRA"
            SaveKind.AUDIO, SaveKind.DOCUMENT -> "Download/MOVRA"
        }
        val values = mapOf<String, Any?>(
            MediaStore.MediaColumns.DISPLAY_NAME to displayName,
            MediaStore.MediaColumns.MIME_TYPE to mimeType,
            MediaStore.MediaColumns.RELATIVE_PATH to relativePath,
            MediaStore.MediaColumns.IS_PENDING to 1
        )
        val uri = gateway.insert(kind, values)
            ?: throw IOException("MediaStore insert failed for $displayName")
        try {
            val out = gateway.openOutput(uri)
                ?: throw IOException("openOutputStream returned null for $displayName")
            val input = openInput() ?: throw IOException("openInput returned null for $displayName")
            out.use { output ->
                input.use { stream -> stream.copyTo(output) }
            }
            gateway.update(uri, mapOf(MediaStore.MediaColumns.IS_PENDING to 0))
            uri
        } catch (e: Exception) {
            gateway.delete(uri)
            throw e
        }
    }

    /** Deletes a previously saved entry (e.g. a save that finished after cancel). */
    open fun deleteSaved(uri: String) {
        gateway.delete(uri)
    }

    companion object {
        fun create(context: Context): MediaStoreSaver =
            MediaStoreSaver(AndroidMediaGateway(context.contentResolver))
    }
}

/** Display-name handling for saved files. */
object FileNames {

    private val fallbackStamp: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss").withZone(ZoneOffset.UTC)
    private val illegalChars = Regex("[/\\\\:*?\"<>|\\p{Cntrl}]")

    fun sanitize(rawName: String?, mimeType: String, now: Instant): String {
        val ext = extensionForMime(mimeType)
        val base = rawName
            ?.substringAfterLast('/')
            ?.substringAfterLast('\\')
            ?.replace(illegalChars, "")
            ?.trim()
        if (base.isNullOrEmpty()) {
            return "MOVRA_${fallbackStamp.format(now)}.$ext"
        }
        return if (base.contains('.')) base else "$base.$ext"
    }

    fun extensionForMime(mimeType: String): String =
        when (mimeType.lowercase(Locale.US).substringBefore(';').trim()) {
            "image/jpeg" -> "jpg"
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/gif" -> "gif"
            "video/mp4" -> "mp4"
            "video/quicktime" -> "mov"
            "video/webm" -> "webm"
            "audio/ogg" -> "ogg"
            "audio/mpeg" -> "mp3"
            "audio/mp4" -> "m4a"
            "audio/x-m4a" -> "m4a"
            "application/pdf" -> "pdf"
            else -> "bin"
        }
}
