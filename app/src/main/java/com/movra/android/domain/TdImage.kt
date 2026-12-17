package com.movra.android.domain

import android.graphics.BitmapFactory
import coil.ImageLoader
import coil.decode.DataSource
import coil.decode.ImageSource
import okio.FileSystem
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.fetch.SourceResult
import coil.key.Keyer
import coil.request.Options
import com.movra.android.td.TdClient
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import okio.Path.Companion.toOkioPath
import org.drinkless.tdlib.TdApi

enum class CacheBucket { IMAGE, DOCUMENT }

/**
 * Coil model for a Telegram image or document thumbnail. [cacheKey] is stable
 * across app restarts (chat/message based), while [fileId] is the current
 * TDLib file handle used only when the cache misses.
 */
data class TdImage(
    val fileId: Int,
    val cacheKey: String,
    val bucket: CacheBucket = CacheBucket.IMAGE,
    val complete: Boolean = false,
)

class TdImageKeyer : Keyer<TdImage> {
    override fun key(data: TdImage, options: Options): String = data.cacheKey
}

/** Loads Telegram previews into Coil's memory + disk cache (images) or the separate document preview cache. */
class TdImageFetcher(
    private val data: TdImage,
    private val imageLoader: ImageLoader,
    private val mediaCache: MediaCache,
) : Fetcher {

    override suspend fun fetch(): FetchResult? {
        mediaCache.beginImageUse(data.cacheKey)
        var delivered = false
        try {
            val client = MediaRuntime.client ?: return null
            val result = when (data.bucket) {
                CacheBucket.DOCUMENT -> fetchDocument(client)
                CacheBucket.IMAGE -> fetchImage(client)
            }
            delivered = result != null
            return result
        } finally {
            if (!delivered) mediaCache.endImageUse(data.cacheKey)
        }
    }

    private suspend fun fetchDocument(client: TdClient): FetchResult? {
        val file = mediaCache.ensureDocumentPreview(
            client = client,
            fileId = data.fileId,
            stableKey = data.cacheKey,
            complete = data.complete,
            priority = 8,
        ) ?: return null
        if (!isUsablePreview(file)) return null
        val mime = guessMimeType(file)
        return SourceResult(
            source = ImageSource(
                file = file.toOkioPath(),
                fileSystem = FileSystem.SYSTEM,
                diskCacheKey = null,
                closeable = mediaCache.imageUseCloseable(data.cacheKey, null),
            ),
            mimeType = mime,
            dataSource = DataSource.DISK,
        )
    }

    private suspend fun fetchImage(client: TdClient): FetchResult? {
        val disk = imageLoader.diskCache
        if (disk != null) {
            val snapshot = runCatching { disk.openSnapshot(data.cacheKey) }.getOrNull()
            if (snapshot != null) {
                val file = snapshot.data.toFile()
                if (file.exists() && file.length() > 0L && isUsablePreview(file)) {
                    mediaCache.touchImageKey(data.cacheKey)
                    return SourceResult(
                        source = ImageSource(
                            file = snapshot.data,
                            fileSystem = FileSystem.SYSTEM,
                            diskCacheKey = null,
                            closeable = mediaCache.imageUseCloseable(data.cacheKey, snapshot),
                        ),
                        mimeType = "image/*",
                        dataSource = DataSource.DISK,
                    )
                }
                runCatching { snapshot.close() }
                runCatching { disk.remove(data.cacheKey) }
            }
        }

        val sourceFile = mediaCache.downloadTdlibFile(
            client = client,
            fileId = data.fileId,
            complete = data.complete,
            priority = 4,
        ) ?: return null
        if (!isUsablePreview(sourceFile)) {
            client.post(TdApi.DeleteFile(data.fileId))
            return null
        }
        val mime = guessMimeType(sourceFile)

        if (disk != null && mediaCache.hasSpaceForCacheWrite()) {
            val editor = runCatching { disk.openEditor(data.cacheKey) }.getOrNull()
            if (editor != null) {
                try {
                    val target = editor.data.toFile()
                    target.parentFile?.mkdirs()
                    sourceFile.inputStream().use { input ->
                        target.outputStream().use { output -> input.copyTo(output) }
                    }
                    val snapshot = editor.commitAndOpenSnapshot()
                    if (snapshot != null) {
                        mediaCache.touchImageKey(data.cacheKey)
                        return SourceResult(
                            source = ImageSource(
                                file = snapshot.data,
                                fileSystem = FileSystem.SYSTEM,
                                diskCacheKey = null,
                                closeable = mediaCache.imageUseCloseable(data.cacheKey, snapshot),
                            ),
                            mimeType = mime,
                            dataSource = DataSource.NETWORK,
                        )
                    }
                    runCatching { editor.abort() }
                } catch (e: CancellationException) {
                    runCatching { editor.abort() }
                    throw e
                } catch (e: Exception) {
                    runCatching { editor.abort() }
                }
            }
        }

        // Low storage or cache write failure: still show the preview directly.
        return SourceResult(
            source = ImageSource(
                file = sourceFile.toOkioPath(),
                fileSystem = FileSystem.SYSTEM,
                diskCacheKey = null,
                closeable = mediaCache.imageUseCloseable(data.cacheKey, null),
            ),
            mimeType = mime,
            dataSource = DataSource.NETWORK,
        )
    }

    class Factory(private val mediaCache: MediaCache) : Fetcher.Factory<TdImage> {
        override fun create(data: TdImage, options: Options, imageLoader: ImageLoader): Fetcher =
            TdImageFetcher(data, imageLoader, mediaCache)
    }
}

internal fun isUsablePreview(file: File): Boolean {
    if (!file.isFile || file.length() <= 0L) return false
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    runCatching { BitmapFactory.decodeFile(file.absolutePath, bounds) }
    if (bounds.outWidth > 0 && bounds.outHeight > 0) return true
    // Some vector/sticker previews are not decoded by BitmapFactory bounds;
    // keep files with recognizable image signatures.
    return try {
        val head = ByteArray(12)
        val read = file.inputStream().use { it.read(head) }
        hasImageSignature(head, read)
    } catch (e: IOException) {
        false
    }
}

internal fun hasImageSignature(bytes: ByteArray, length: Int): Boolean {
    if (length >= 3 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte()) return true
    if (length >= 8 && bytes[0] == 0x89.toByte() && bytes[1] == 'P'.code.toByte() &&
        bytes[2] == 'N'.code.toByte() && bytes[3] == 'G'.code.toByte()
    ) return true
    if (length >= 3 && bytes[0] == 'G'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
        bytes[2] == 'F'.code.toByte()
    ) return true
    if (length >= 12 && bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
        bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
        bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
        bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
    ) return true
    return false
}

private fun guessMimeType(file: File): String {
    return try {
        val head = ByteArray(12)
        val read = file.inputStream().use { it.read(head) }
        when {
            read >= 3 && head[0] == 0xFF.toByte() && head[1] == 0xD8.toByte() -> "image/jpeg"
            read >= 8 && head[0] == 0x89.toByte() && head[1] == 'P'.code.toByte() -> "image/png"
            read >= 3 && head[0] == 'G'.code.toByte() && head[1] == 'I'.code.toByte() -> "image/gif"
            read >= 12 && head[8] == 'W'.code.toByte() -> "image/webp"
            else -> "image/*"
        }
    } catch (e: IOException) {
        "image/*"
    }
}
