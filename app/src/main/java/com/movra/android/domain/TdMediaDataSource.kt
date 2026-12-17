package com.movra.android.domain

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import com.movra.android.td.TdClient
import java.io.IOException
import java.io.RandomAccessFile
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.drinkless.tdlib.TdApi

/**
 * A Media3 DataSource that streams a Telegram file directly out of TDLib's
 * sparse local cache. It requests bounded byte ranges with `DownloadFile`
 * (offset + limit) and uses `GetFileDownloadedPrefixSize` to read only bytes
 * that are already available, so playback starts without downloading the
 * whole file. Seeking starts a new bounded range at the target offset.
 */
@OptIn(UnstableApi::class)
class TdMediaDataSource(
    private val client: TdClient,
    private val cache: MediaCache?,
    private val fileId: Int,
    private val fallbackSizeBytes: Long = 0L,
    private val priority: Int = 12,
) : DataSource {

    private var uri: Uri? = null
    private var transferListener: TransferListener? = null
    private var fileSize: Long = fallbackSizeBytes
    private var localPath: String? = null
    private var readPosition: Long = 0L
    private var requestedStart: Long = -1L
    private var requestedEnd: Long = -1L
    private var lastRequestMs: Long = 0L
    private var lastProgressMs: Long = 0L
    private var issuedRangeRequest: Boolean = false
    private var closed: Boolean = false

    override fun addTransferListener(transferListener: TransferListener) {
        this.transferListener = transferListener
    }

    override fun getUri(): Uri? = uri

    override fun open(dataSpec: DataSpec): Long {
        closed = false
        uri = dataSpec.uri
        readPosition = dataSpec.position.coerceAtLeast(0L)
        requestedStart = -1L
        requestedEnd = -1L
        lastProgressMs = System.currentTimeMillis()
        val file = try {
            runBlocking { client.send<TdApi.File>(TdApi.GetFile(fileId)) }
        } catch (e: Exception) {
            throw IOException(e.message ?: "Unable to open Telegram file", e)
        }
        if (file.size > 0L) fileSize = file.size
        localPath = file.local?.path
        if (fileSize > 0L) cache?.trackStreamedFile(fileId, fileSize)
        cache?.beginStreamFile(fileId)
        val completed = file.local?.isDownloadingCompleted == true && !localPath.isNullOrEmpty()
        if (!completed) {
            val available = prefixAt(readPosition)
            if (available <= 0L) requestRange(readPosition)
        }
        val remaining = if (fileSize > 0L) (fileSize - readPosition).coerceAtLeast(0L) else C.LENGTH_UNSET.toLong()
        if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
            return if (remaining != C.LENGTH_UNSET.toLong()) minOf(remaining, dataSpec.length) else dataSpec.length
        }
        return remaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (closed) throw IOException("Stream closed")
        if (length == 0) return 0
        if (fileSize > 0L && readPosition >= fileSize) return C.RESULT_END_OF_INPUT
        val deadline = System.currentTimeMillis() + STALL_TIMEOUT_MS
        while (true) {
            if (closed) throw IOException("Stream closed")
            if (fileSize > 0L && readPosition >= fileSize) return C.RESULT_END_OF_INPUT
            val available = prefixAt(readPosition)
            if (available > 0L) {
                val path = localPath
                if (path.isNullOrEmpty()) {
                    refreshLocalPath()
                }
                val pathNow = localPath
                if (!pathNow.isNullOrEmpty()) {
                    try {
                        RandomAccessFile(pathNow, "r").use { raf ->
                            raf.seek(readPosition)
                            val want = minOf(length.toLong(), available, 1024L * 1024L).toInt()
                            val read = raf.read(buffer, offset, want)
                            if (read > 0) {
                                readPosition += read
                                lastProgressMs = System.currentTimeMillis()
                                return read
                            }
                        }
                    } catch (e: IOException) {
                        // The local path may be moving/growing; retry until timeout.
                    }
                }
            }
            val now = System.currentTimeMillis()
            if (!MediaRuntime.isExplicitDownloadActive(fileId)) {
                val insideRange = readPosition >= requestedStart && readPosition < requestedEnd
                val stalled = now - lastProgressMs > STALL_TIMEOUT_MS
                if (!insideRange || (now - lastRequestMs > REREQUEST_MS)) {
                    if (stalled) throw IOException("Stream timed out")
                    requestRange(readPosition)
                }
            }
            if (now > deadline) throw IOException("Video stream timed out")
            try {
                Thread.sleep(POLL_MS)
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                throw IOException("Stream interrupted", e)
            }
        }
    }

    override fun close() {
        closed = true
        if (issuedRangeRequest && !MediaRuntime.isExplicitDownloadActive(fileId)) {
            runCatching { client.post(TdApi.CancelDownloadFile(fileId, false)) }
        }
        cache?.endStreamFile(fileId)
        issuedRangeRequest = false
        transferListener = null
    }

    private fun prefixAt(position: Long): Long {
        return try {
            val result = runBlocking {
                client.send<TdApi.FileDownloadedPrefixSize>(
                    TdApi.GetFileDownloadedPrefixSize(fileId, position)
                )
            }
            result.size.coerceAtLeast(0L)
        } catch (e: Exception) {
            0L
        }
    }

    private fun refreshLocalPath() {
        try {
            val file = runBlocking { client.send<TdApi.File>(TdApi.GetFile(fileId)) }
            if (file.size > 0L) fileSize = file.size
            localPath = file.local?.path
        } catch (e: Exception) {
            // Retry on the next loop iteration.
        }
    }

    private fun requestRange(position: Long) {
        if (MediaRuntime.isExplicitDownloadActive(fileId)) return
        val aligned = position and RANGE_ALIGN_MASK.inv()
        val limit = boundedChunkLimit(position, fileSize, CHUNK_BYTES)
        try {
            val file = runBlocking {
                client.send<TdApi.File>(TdApi.DownloadFile(fileId, priority, aligned, limit, false))
            }
            if (file.size > 0L) fileSize = file.size
            if (!file.local?.path.isNullOrEmpty()) localPath = file.local?.path
            requestedStart = aligned
            requestedEnd = aligned + limit
            lastRequestMs = System.currentTimeMillis()
            issuedRangeRequest = true
        } catch (e: Exception) {
            throw IOException(e.message ?: "Unable to stream file", e)
        }
    }

    class Factory(
        private val client: TdClient,
        private val cache: MediaCache?,
        private val fileId: Int,
        private val fallbackSizeBytes: Long = 0L,
        private val priority: Int = 12,
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource =
            TdMediaDataSource(client, cache, fileId, fallbackSizeBytes, priority)
    }

    internal companion object {
        const val CHUNK_BYTES = 4L * 1024 * 1024
        const val RANGE_ALIGN_MASK = 0xFFFL
        const val POLL_MS = 40L
        const val REREQUEST_MS = 2500L
        const val STALL_TIMEOUT_MS = 30_000L

        /**
         * Streaming only ever requests bounded aligned ranges; limit is never
         * zero/unbounded (0 means "whole file" in TdLib DownloadFile).
         */
        fun boundedChunkLimit(position: Long, fileSize: Long, chunkBytes: Long = CHUNK_BYTES): Long {
            val aligned = position and RANGE_ALIGN_MASK.inv()
            return if (fileSize > 0L) {
                (fileSize - aligned).coerceAtLeast(1L).coerceAtMost(chunkBytes)
            } else {
                chunkBytes
            }
        }
    }
}
