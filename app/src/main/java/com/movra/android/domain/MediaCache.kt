package com.movra.android.domain

import android.content.Context
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSink
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.CacheDataSink
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.SimpleCache
import coil.ImageLoader
import coil.memory.MemoryCache
import com.movra.android.td.TdClient
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.drinkless.tdlib.TdApi

/**
 * App-managed temporary media cache, kept completely apart from the gallery /
 * Downloads copies the user explicitly saves. Images live in Coil's disk +
 * memory cache, streamed video segments in a Media3 SimpleCache, and document
 * previews / other temporary previews in a separately tracked LRU folder.
 */
class MediaCache(context: Context) {
    private val appContext = context.applicationContext
    private val rootDir = File(appContext.cacheDir, CACHE_DIR_NAME).apply { mkdirs() }
    val imageCacheDir = File(rootDir, "images").apply { mkdirs() }
    private val videoDir = File(rootDir, "videos").apply { mkdirs() }
    private val documentDir = File(rootDir, "documents").apply { mkdirs() }
    private val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val metaLock = Any()
    private val videoLock = Any()
    private val activeLock = Any()
    private val activeVideoKeys = mutableMapOf<String, Int>()
    private val activeImageKeys = mutableMapOf<String, Int>()
    private val activeTdlibIds = mutableSetOf<Int>()
    private val documentLocks = ConcurrentHashMap<String, Mutex>()

    @Volatile
    private var imageLoader: ImageLoader? = null

    @Volatile
    private var videoCache: SimpleCache? = null

    @Volatile
    private var pendingVideoLimitApply: Boolean = false

    @Volatile
    private var pendingFullImageClear: Boolean = false

    init {
        cleanupIncompleteOnStartup()
    }

    private val databaseLock = Any()
    private var databaseProvider: StandaloneDatabaseProvider? = null

    private fun database(): StandaloneDatabaseProvider = synchronized(databaseLock) {
        databaseProvider ?: StandaloneDatabaseProvider(appContext).also { databaseProvider = it }
    }

    private fun resetVideoDatabase() {
        synchronized(databaseLock) {
            runCatching { databaseProvider?.close() }
            databaseProvider = null
            runCatching { appContext.deleteDatabase("exoplayer_internal.db") }
        }
    }

    private var docEntries: MutableMap<String, DocEntry>? = null
    private var imageEntries: MutableMap<String, Long>? = null
    private var metadataDirty = false
    private var lastMetadataFlushMs = 0L

    private val _stats = MutableStateFlow(CacheStats())
    val stats: StateFlow<CacheStats> = _stats.asStateFlow()

    fun attachImageLoader(loader: ImageLoader) {
        imageLoader = loader
    }

    /** Removes temp files left by a process kill during a cache write. */
    private fun cleanupIncompleteOnStartup() {
        runCatching {
            documentDir.listFiles()?.forEach { file ->
                if (file.isFile && file.name.endsWith(".tmp")) file.delete()
            }
            rootDir.listFiles()?.forEach { file ->
                if (file.isFile && (file.name.endsWith(".tmp") || file.name.startsWith("preview-"))) {
                    file.delete()
                }
            }
        }
    }

    fun resetImageCacheDir() {
        runCatching {
            imageCacheDir.listFiles()?.forEach { it.deleteRecursively() }
        }
    }

    fun cacheLimitBytes(): Long =
        CachePolicy.clampLimit(prefs.getLong(KEY_LIMIT, CachePolicy.DEFAULT_LIMIT_BYTES))

    fun cacheBudget(): CacheBudget = CachePolicy.allocate(cacheLimitBytes())

    fun cacheSizeBytes(): Long = refreshStats().totalBytes

    fun hasSpaceForCacheWrite(): Boolean =
        CachePolicy.canCacheWrite(appContext.cacheDir.usableSpace)

    fun needsMaintenance(): Boolean {
        val last = prefs.getLong(KEY_LAST_CLEANUP, 0L)
        return last <= 0L || System.currentTimeMillis() - last > MAINTENANCE_INTERVAL_MS
    }

    /** Recomputes category usage from the actual cache stores. */
    fun refreshStats(): CacheStats {
        val limit = cacheLimitBytes()
        val imageLoaderNow = imageLoader
        val imageBytes = imageLoaderNow?.diskCache?.let {
            runCatching { it.size }.getOrNull()
        } ?: dirSize(imageCacheDir)
        val videoCacheNow = synchronized(videoLock) { videoCache }
        val videoBytes = videoCacheNow?.let {
            runCatching { it.cacheSpace }.getOrNull()
        } ?: dirSize(videoDir)
        val documentBytes = dirSize(documentDir)
        val value = CacheStats(
            totalBytes = imageBytes + videoBytes + documentBytes,
            imageBytes = imageBytes,
            videoBytes = videoBytes,
            documentBytes = documentBytes,
            limitBytes = limit,
            lastCleanupMs = prefs.getLong(KEY_LAST_CLEANUP, 0L),
        )
        _stats.value = value
        return value
    }

    // ---------------------------------------------------------------------
    // Images (Coil memory + disk)
    // ---------------------------------------------------------------------

    fun beginImageUse(cacheKey: String) {
        if (cacheKey.isBlank()) return
        synchronized(activeLock) {
            activeImageKeys[cacheKey] = (activeImageKeys[cacheKey] ?: 0) + 1
        }
    }

    fun endImageUse(cacheKey: String) {
        if (cacheKey.isBlank()) return
        var shouldClear = false
        synchronized(activeLock) {
            val count = (activeImageKeys[cacheKey] ?: 0) - 1
            if (count <= 0) activeImageKeys.remove(cacheKey) else activeImageKeys[cacheKey] = count
            if (activeImageKeys.isEmpty() && pendingFullImageClear) {
                pendingFullImageClear = false
                shouldClear = true
            }
        }
        if (shouldClear) clearImageCacheFull()
    }

    private fun activeImageKeysSnapshot(): Set<String> =
        synchronized(activeLock) { activeImageKeys.keys.toSet() }

    /**
     * Wraps an ImageSource closeable so a cache entry stays protected until
     * Coil has finished decoding it (or cancels the request).
     */
    fun imageUseCloseable(cacheKey: String, inner: Closeable?): Closeable {
        val released = AtomicBoolean(false)
        return Closeable {
            if (released.compareAndSet(false, true)) {
                runCatching { inner?.close() }
                endImageUse(cacheKey)
            }
        }
    }

    fun touchImageKey(cacheKey: String) {
        if (cacheKey.isBlank()) return
        val now = System.currentTimeMillis()
        synchronized(metaLock) {
            val entries = imageEntriesLocked()
            val previous = entries.put(cacheKey, now)
            metadataDirty = true
            // Persist a brand-new key right away so a crash can't orphan its
            // LRU metadata; hit-timestamps are flushed at most every few minutes.
            if (previous == null) {
                flushMetadataLocked(now)
                trimImageCacheLocked(now, applyExpiry = false)
            } else {
                maybeFlushMetadataLocked(now)
            }
        }
    }

    fun clearImageCache() {
        if (activeImageKeysSnapshot().isEmpty()) {
            clearImageCacheFull()
        } else {
            // Keep files in use by active Coil requests. The remaining entries
            // are cleared automatically once those requests finish.
            pendingFullImageClear = true
            val active = activeImageKeysSnapshot()
            val loader = imageLoader
            val disk = loader?.diskCache
            synchronized(metaLock) {
                val entries = imageEntriesLocked()
                for (key in entries.keys.toList()) {
                    if (key in active) continue
                    if (disk != null) runCatching { disk.remove(key) }
                    runCatching { loader?.memoryCache?.remove(MemoryCache.Key(key)) }
                    entries.remove(key)
                }
                metadataDirty = true
                flushMetadataLocked()
            }
        }
    }

    private fun clearImageCacheFull() {
        synchronized(activeLock) {
            if (activeImageKeys.isNotEmpty()) {
                pendingFullImageClear = true
                return
            }
            pendingFullImageClear = false
        }
        val loader = imageLoader
        runCatching { loader?.diskCache?.clear() }
        runCatching { loader?.memoryCache?.clear() }
        if (loader == null) {
            runCatching { imageCacheDir.listFiles()?.forEach { it.deleteRecursively() } }
        }
        synchronized(metaLock) {
            imageEntriesLocked().clear()
            metadataDirty = true
            flushMetadataLocked()
        }
    }

    private fun trimImageCacheLocked(now: Long, applyExpiry: Boolean) {
        val loader = imageLoader ?: return
        val disk = loader.diskCache ?: return
        val entries = imageEntriesLocked()
        val active = activeImageKeysSnapshot()
        val cutoff = now - UNUSED_TTL_MS
        val ordered = entries.entries.sortedBy { it.value }
        for ((key, lastAccess) in ordered.toList()) {
            if (key in active) continue
            if (applyExpiry && lastAccess > 0L && lastAccess < cutoff) {
                runCatching { disk.remove(key) }
                runCatching { loader.memoryCache?.remove(MemoryCache.Key(key)) }
                entries.remove(key)
            }
        }
        val maxImage = cacheBudget().imageBytes
        var current = runCatching { disk.size }.getOrDefault(dirSize(imageCacheDir))
        if (current <= maxImage) return
        for ((key, _) in entries.entries.sortedBy { it.value }) {
            if (current <= maxImage) break
            if (key in active) continue
            if (runCatching { disk.remove(key) }.getOrDefault(false)) {
                runCatching { loader.memoryCache?.remove(MemoryCache.Key(key)) }
                entries.remove(key)
                current = runCatching { disk.size }.getOrDefault(current)
            }
        }
    }

    // ---------------------------------------------------------------------
    // Documents / temporary previews (separate LRU folder)
    // ---------------------------------------------------------------------

    /**
     * Ensures a small Telegram preview (document thumbnail, GIF preview, etc.)
     * is in the temporary preview cache and returns its path. Never called
     * with the full original file of a photo/document merely to preview it.
     */
    suspend fun ensureDocumentPreview(
        client: TdClient,
        fileId: Int,
        stableKey: String,
        complete: Boolean = true,
        priority: Int = 8,
    ): File? {
        if (fileId == 0) return null
        val key = stableKey.ifBlank { "file-$fileId" }
        val mutex = documentLocks.getOrPut(key) { Mutex() }
        return mutex.withLock {
            val fileName = CachePolicy.stableFileName("doc", key)
            val dest = File(documentDir, fileName)
            val cached = synchronized(metaLock) {
                val entries = docEntriesLocked()
                val entry = entries[key]
                if (dest.isFile && dest.length() > 0L && entry != null &&
                    entry.sizeBytes == dest.length() && isUsablePreview(dest)
                ) {
                    touchDocumentLocked(key, entry, System.currentTimeMillis())
                    dest
                } else {
                    if (dest.exists()) dest.delete()
                    if (entry != null) {
                        entries.remove(key)
                        metadataDirty = true
                    }
                    null
                }
            }
            if (cached != null) return@withLock cached

            if (!hasSpaceForCacheWrite()) {
                emergencyTrim()
                if (!hasSpaceForCacheWrite()) return@withLock null
            }
            val source = downloadTdlibFile(client, fileId, complete = complete, priority = priority)
                ?: return@withLock null
            if (!source.isFile || source.length() <= 0L) return@withLock null

            if (!hasSpaceForCacheWrite()) {
                emergencyTrim()
                if (!hasSpaceForCacheWrite()) return@withLock source
            }

            val tmp = File(documentDir, "$fileName.${System.nanoTime()}.tmp")
            try {
                source.inputStream().use { input ->
                    tmp.outputStream().use { output -> input.copyTo(output) }
                }
                if (tmp.length() <= 0L) {
                    tmp.delete()
                    return@withLock null
                }
                if (dest.exists()) dest.delete()
                if (!tmp.renameTo(dest)) {
                    tmp.delete()
                    return@withLock null
                }
                val now = System.currentTimeMillis()
                dest.setLastModified(now)
                synchronized(metaLock) {
                    val entries = docEntriesLocked()
                    entries[key] = DocEntry(fileName, dest.length(), now, fileId)
                    metadataDirty = true
                    trimDocumentsLocked(
                        entries,
                        activeImageKeysSnapshot(),
                        now,
                        applyExpiry = false,
                    )
                    maybeFlushMetadataLocked(now)
                }
                if (dest.isFile && dest.length() > 0L) dest else null
            } catch (e: CancellationException) {
                tmp.delete()
                throw e
            } catch (e: Exception) {
                tmp.delete()
                null
            } finally {
                if (!mutex.isLocked) documentLocks.remove(key, mutex)
            }
        }
    }

    /** Backwards-compatible helper used by the GIF preview path. */
    suspend fun ensurePreviewFile(client: TdClient, fileId: Int, priority: Int = 8): String? =
        ensureDocumentPreview(
            client = client,
            fileId = fileId,
            stableKey = "legacy-file-$fileId",
            complete = true,
            priority = priority,
        )?.absolutePath

    private fun touchDocumentLocked(key: String, entry: DocEntry, now: Long) {
        val entries = docEntriesLocked()
        if (entry.fileId == 0 || entry.sizeBytes == 0L) return
        entries[key] = entry.copy(lastAccessMs = now)
        metadataDirty = true
        maybeFlushMetadataLocked(now)
    }

    private fun trimDocumentsLocked(
        entries: MutableMap<String, DocEntry>,
        activeKeys: Set<String>,
        now: Long,
        applyExpiry: Boolean,
    ) {
        val cutoff = now - UNUSED_TTL_MS
        if (applyExpiry) {
            val expired = entries.filter { (key, entry) ->
                key !in activeKeys && entry.lastAccessMs in 1 until cutoff
            }.keys.toList()
            for (key in expired) {
                val entry = entries.remove(key) ?: continue
                File(documentDir, entry.fileName).delete()
            }
        }
        val budget = cacheBudget().documentBytes
        val cacheEntries = entries.map { (key, entry) ->
            CacheEntry(key, entry.sizeBytes, entry.lastAccessMs)
        }
        val evict = CachePolicy.lruEvictionKeys(
            entries = cacheEntries,
            maxBytes = budget,
            activeKeys = activeKeys,
        )
        for (key in evict) {
            val entry = entries.remove(key) ?: continue
            File(documentDir, entry.fileName).delete()
        }
        metadataDirty = true
    }

    private fun reconcileDocumentsLocked(activeKeys: Set<String> = activeImageKeysSnapshot()) {
        val entries = docEntriesLocked()
        for ((key, entry) in entries.entries.toList()) {
            if (key in activeKeys) continue
            val file = File(documentDir, entry.fileName)
            if (!file.isFile || file.length() <= 0L || file.length() != entry.sizeBytes) {
                if (file.exists()) file.delete()
                entries.remove(key)
            }
        }
        val now = System.currentTimeMillis()
        val referenced = entries.values.map { it.fileName }.toSet()
        documentDir.listFiles()?.forEach { file ->
            if (file.isDirectory) return@forEach
            if (file.name.endsWith(".tmp")) {
                if (now - file.lastModified() > INCOMPLETE_TTL_MS) file.delete()
            } else if (file.name !in referenced && now - file.lastModified() > INCOMPLETE_TTL_MS) {
                file.delete()
            }
        }
    }

    // ---------------------------------------------------------------------
    // Video (Media3 SimpleCache + CacheDataSource)
    // ---------------------------------------------------------------------

    fun beginVideoUse(cacheKey: String) {
        if (cacheKey.isBlank()) return
        synchronized(activeLock) {
            activeVideoKeys[cacheKey] = (activeVideoKeys[cacheKey] ?: 0) + 1
        }
    }

    fun endVideoUse(cacheKey: String) {
        if (cacheKey.isBlank()) return
        var shouldRelease = false
        synchronized(activeLock) {
            val count = (activeVideoKeys[cacheKey] ?: 0) - 1
            if (count <= 0) activeVideoKeys.remove(cacheKey) else activeVideoKeys[cacheKey] = count
            shouldRelease = activeVideoKeys.isEmpty() && pendingVideoLimitApply
        }
        var scheduleTrim = false
        synchronized(videoLock) {
            if (shouldRelease) {
                releaseVideoCacheLocked()
                pendingVideoLimitApply = false
                scheduleTrim = true
            } else if (activeVideoKeysSnapshot().isEmpty()) {
                val space = runCatching { videoCache?.cacheSpace }.getOrNull() ?: 0L
                if (space > cacheBudget().videoBytes) scheduleTrim = true
            }
        }
        if (scheduleTrim) {
            CacheMaintenanceWorker.scheduleNow(appContext)
        }
    }

    private fun activeVideoKeysSnapshot(): Set<String> =
        synchronized(activeLock) { activeVideoKeys.keys.toSet() }

    private fun videoCacheLocked(): SimpleCache? {
        videoCache?.let { return it }
        val limit = cacheBudget().videoBytes.coerceAtLeast(8L * CachePolicy.MB)
        val cache = try {
            SimpleCache(
                videoDir,
                ActiveAwareLruCacheEvictor(limit) { activeVideoKeysSnapshot() },
                database(),
            )
        } catch (e: Exception) {
            // Corrupt cache folder/index: recreate both temp storage and index DB.
            runCatching { videoDir.deleteRecursively() }
            videoDir.mkdirs()
            runCatching { SimpleCache.delete(videoDir, database()) }
            resetVideoDatabase()
            try {
                SimpleCache(
                    videoDir,
                    ActiveAwareLruCacheEvictor(limit) { activeVideoKeysSnapshot() },
                    database(),
                )
            } catch (e2: Exception) {
                // Last resort: stream without disk caching rather than crash.
                return null
            }
        }
        videoCache = cache
        trimVideoCacheLocked(
            cache = cache,
            maxBytes = limit,
            activeKeys = activeVideoKeysSnapshot(),
            applyExpiry = false,
            now = System.currentTimeMillis(),
        )
        return cache
    }

    private fun releaseVideoCacheLocked() {
        runCatching { videoCache?.release() }
        videoCache = null
    }

    private fun trimVideoCacheLocked(
        cache: SimpleCache,
        maxBytes: Long,
        activeKeys: Set<String>,
        applyExpiry: Boolean,
        now: Long,
        expireUnused: Boolean = applyExpiry,
    ) {
        val spans = mutableListOf<androidx.media3.datasource.cache.CacheSpan>()
        for (key in runCatching { cache.keys }.getOrDefault(emptySet())) {
            if (key in activeKeys) continue
            val keySpans = runCatching { cache.getCachedSpans(key) }.getOrNull() ?: continue
            spans.addAll(keySpans)
        }
        if (expireUnused) {
            val cutoff = now - UNUSED_TTL_MS
            val ordered = spans.sortedBy { it.lastTouchTimestamp }
            for (span: androidx.media3.datasource.cache.CacheSpan in ordered) {
                if (span.lastTouchTimestamp in 1 until cutoff) {
                    runCatching { cache.removeSpan(span) }
                }
            }
        }
        if (!applyExpiry && runCatching { cache.cacheSpace }.getOrDefault(0L) <= maxBytes) return
        val byAge = spans.sortedBy { it.lastTouchTimestamp }
        for (span: androidx.media3.datasource.cache.CacheSpan in byAge) {
            val space = runCatching { cache.cacheSpace }.getOrDefault(0L)
            if (space <= maxBytes) break
            runCatching { cache.removeSpan(span) }
        }
    }

    fun videoDataSourceFactory(
        client: TdClient,
        fileId: Int,
        fallbackSizeBytes: Long,
        cacheKey: String,
        priority: Int = 12,
    ): DataSource.Factory {
        val cache = synchronized(videoLock) { videoCacheLocked() }
        val upstream = TdMediaDataSource.Factory(
            client = client,
            cache = this,
            fileId = fileId,
            fallbackSizeBytes = fallbackSizeBytes,
            priority = priority,
        )
        if (cache == null) return upstream
        val sinkFactory = DataSink.Factory {
            LowSpaceAwareCacheSink(
                delegate = CacheDataSink.Factory()
                    .setCache(cache)
                    .setFragmentSize(VIDEO_FRAGMENT_BYTES)
                    .createDataSink(),
            )
        }
        return CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(upstream)
            .setCacheWriteDataSinkFactory(sinkFactory)
            .setCacheKeyFactory { cacheKey }
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    fun trackStreamedFile(fileId: Int, sizeBytes: Long) {
        if (fileId == 0) return
        val now = System.currentTimeMillis()
        synchronized(metaLock) {
            val entries = loadStreamEntries().toMutableMap()
            val previous = entries[fileId]
            val next = StreamEntry(sizeBytes.coerceAtLeast(0L), now)
            entries[fileId] = next
            // Avoid rewriting preferences on every range/seek open.
            if (previous == null || previous.sizeBytes != next.sizeBytes ||
                now - previous.lastUsedMs > STREAM_TOUCH_PERSIST_MS
            ) {
                saveStreamEntriesLocked(entries)
            }
        }
    }

    fun beginStreamFile(fileId: Int) {
        if (fileId == 0) return
        synchronized(activeLock) { activeTdlibIds.add(fileId) }
    }

    fun endStreamFile(fileId: Int) {
        if (fileId == 0) return
        synchronized(activeLock) { activeTdlibIds.remove(fileId) }
    }

    // ---------------------------------------------------------------------
    // TDLib temporary file fetches
    // ---------------------------------------------------------------------

    /**
     * Downloads a Telegram preview / small temporary file into TDLib's local
     * cache and returns the local path. Never used for the full original of a
     * photo or document just to preview it.
     */
    suspend fun downloadTdlibFile(
        client: TdClient,
        fileId: Int,
        complete: Boolean,
        priority: Int,
        timeoutMs: Long = TD_DOWNLOAD_TIMEOUT_MS,
    ): File? {
        if (fileId == 0) return null
        var issuedRequest = false
        try {
            var file = try {
                client.send<TdApi.File>(TdApi.GetFile(fileId))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return null
            }
            if (!isUsableTdFile(file, complete)) {
                if (!MediaRuntime.isExplicitDownloadActive(fileId)) {
                    client.post(TdApi.DownloadFile(fileId, priority, 0L, 0L, false))
                    issuedRequest = true
                }
                val deadline = System.currentTimeMillis() + timeoutMs
                while (System.currentTimeMillis() < deadline) {
                    delay(120)
                    currentCoroutineContext().ensureActive()
                    file = try {
                        client.send<TdApi.File>(TdApi.GetFile(fileId))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        break
                    }
                    if (isUsableTdFile(file, complete)) break
                    val local = file.local
                    if (local != null && local.canBeDeleted && !local.isDownloadingActive &&
                        !local.isDownloadingCompleted && !local.canBeDownloaded
                    ) break
                }
            }
            if (!isUsableTdFile(file, complete)) return null
            val local = file.local ?: return null
            val path = local.path
            if (path.isNullOrEmpty()) return null
            if (complete && !local.isDownloadingCompleted) return null
            val result = File(path)
            if (!result.isFile || result.length() <= 0L) {
                client.post(TdApi.DeleteFile(fileId))
                return null
            }
            return result
        } finally {
            if (issuedRequest && !MediaRuntime.isExplicitDownloadActive(fileId)) {
                runCatching { client.post(TdApi.CancelDownloadFile(fileId, false)) }
            }
        }
    }

    private fun isUsableTdFile(file: TdApi.File, complete: Boolean): Boolean {
        val local = file.local ?: return false
        if (local.path.isNullOrEmpty()) return false
        return if (complete) {
            local.isDownloadingCompleted && local.downloadedSize > 0L
        } else {
            local.isDownloadingCompleted || local.downloadedPrefixSize > 0L
        }
    }

    // ---------------------------------------------------------------------
    // Limits, clear and maintenance
    // ---------------------------------------------------------------------

    fun setCacheLimit(newLimitBytes: Long) {
        val clamped = CachePolicy.clampLimit(newLimitBytes)
        val oldVideoLimit = cacheBudget().videoBytes
        prefs.edit().putLong(KEY_LIMIT, clamped).apply()
        val now = System.currentTimeMillis()
        synchronized(metaLock) {
            val entries = docEntriesLocked()
            trimDocumentsLocked(entries, activeImageKeysSnapshot(), now, applyExpiry = false)
            flushMetadataLocked()
        }
        val newVideoLimit = cacheBudget().videoBytes
        if (newVideoLimit != oldVideoLimit) {
            synchronized(videoLock) {
                if (activeVideoKeysSnapshot().isEmpty()) {
                    releaseVideoCacheLocked()
                    // Re-open with the new evictor and trim already-cached spans.
                    videoCacheLocked()
                } else {
                    pendingVideoLimitApply = true
                }
            }
        }
        synchronized(metaLock) {
            trimImageCacheLocked(now, applyExpiry = false)
            metadataDirty = true
            flushMetadataLocked()
        }
        refreshStats()
    }

    /** Clears temporary caches only. Gallery / Downloads copies are never touched. */
    fun clearCache(client: TdClient?) {
        synchronized(metaLock) {
            clearDocumentsLocked(activeImageKeysSnapshot())
            metadataDirty = true
            flushMetadataLocked()
        }
        clearImageCache()

        synchronized(videoLock) {
            val activeKeys = activeVideoKeysSnapshot()
            val cache = videoCache
            if (cache != null) {
                if (activeKeys.isEmpty()) {
                    releaseVideoCacheLocked()
                    val deleted = runCatching { SimpleCache.delete(videoDir, database()) }.isSuccess
                    if (!deleted || videoDir.exists()) {
                        runCatching { videoDir.deleteRecursively() }
                        if (!deleted) resetVideoDatabase()
                    }
                    if (!videoDir.exists()) videoDir.mkdirs()
                } else {
                    for (key in runCatching { cache.keys }.getOrDefault(emptySet()).toList()) {
                        if (key !in activeKeys) runCatching { cache.removeResource(key) }
                    }
                }
            } else if (activeKeys.isEmpty()) {
                videoDir.deleteRecursively()
                videoDir.mkdirs()
                resetVideoDatabase()
            }
            pendingVideoLimitApply = false
        }

        rootDir.listFiles()?.forEach { file ->
            if (file.isFile && file.name.endsWith(".tmp")) file.delete()
        }

        val activeIds = synchronized(activeLock) { activeTdlibIds.toSet() }
        val activeVideoPlaying = activeVideoKeysSnapshot().isNotEmpty()
        val deleteIds = mutableListOf<Int>()
        synchronized(metaLock) {
            val streamEntries = loadStreamEntries()
            val remaining = mutableMapOf<Int, StreamEntry>()
            for ((id, entry) in streamEntries) {
                if (activeVideoPlaying || id in activeIds || MediaRuntime.isExplicitDownloadActive(id)) {
                    remaining[id] = entry
                } else {
                    deleteIds.add(id)
                }
            }
            saveStreamEntriesLocked(remaining)
        }
        for (id in deleteIds) runCatching { client?.post(TdApi.DeleteFile(id)) }
        refreshStats()
    }

    private fun clearDocumentsLocked(activeKeys: Set<String>) {
        val entries = docEntriesLocked()
        for ((key, entry) in entries.entries.toList()) {
            if (key in activeKeys) continue
            File(documentDir, entry.fileName).delete()
            entries.remove(key)
        }
        val now = System.currentTimeMillis()
        val referenced = entries.values.map { it.fileName }.toSet()
        val keepActive = activeKeys.isNotEmpty()
        documentDir.listFiles()?.forEach { file ->
            if (file.isDirectory) {
                if (!keepActive) file.deleteRecursively()
                return@forEach
            }
            if (file.name in referenced) return@forEach
            if (!keepActive || now - file.lastModified() > INCOMPLETE_TTL_MS) {
                file.delete()
            }
        }
    }

    /** Runs full temporary-cache maintenance, skipping anything in active use. */
    fun maintain(client: TdClient?) {
        val now = System.currentTimeMillis()
        synchronized(metaLock) {
            val activeImages = activeImageKeysSnapshot()
            reconcileDocumentsLocked(activeImages)
            val entries = docEntriesLocked()
            trimDocumentsLocked(entries, activeImages, now, applyExpiry = true)
            trimImageCacheLocked(now, applyExpiry = true)
            // Remove legacy/leftover preview files from older app versions.
            rootDir.listFiles()?.forEach { file ->
                if (file.isFile && (file.name.startsWith("preview-") || file.name.endsWith(".tmp"))) {
                    file.delete()
                }
            }
            flushMetadataLocked()
        }
        synchronized(videoLock) {
            val cache = videoCacheLocked()
            if (cache != null) {
                trimVideoCacheLocked(
                    cache = cache,
                    maxBytes = cacheBudget().videoBytes.coerceAtLeast(8L * CachePolicy.MB),
                    activeKeys = activeVideoKeysSnapshot(),
                    applyExpiry = true,
                    now = now,
                )
            }
        }
        val activeIds = synchronized(activeLock) { activeTdlibIds.toSet() }
        val activeVideoPlaying = activeVideoKeysSnapshot().isNotEmpty()
        val deleteIds = mutableListOf<Int>()
        synchronized(metaLock) {
            val entries = loadStreamEntries().toMutableMap()
            val protectedKeys = if (activeVideoPlaying) {
                entries.keys.map { it.toString() }.toSet()
            } else {
                activeIds.map { it.toString() }.toSet()
            }
            val evict = CachePolicy.lruEvictionKeys(
                entries = entries.map { (id, e) -> CacheEntry(id.toString(), e.sizeBytes, e.lastUsedMs) },
                maxBytes = cacheBudget().videoBytes,
                activeKeys = protectedKeys,
                expireBeforeMs = now - UNUSED_TTL_MS,
            )
            for (key in evict) {
                val id = key.toIntOrNull() ?: continue
                entries.remove(id)
                if (!activeVideoPlaying && id !in activeIds && !MediaRuntime.isExplicitDownloadActive(id)) {
                    deleteIds.add(id)
                }
            }
            saveStreamEntriesLocked(entries)
            prefs.edit().putLong(KEY_LAST_CLEANUP, now).apply()
        }
        for (id in deleteIds) runCatching { client?.post(TdApi.DeleteFile(id)) }
        refreshStats()
    }

    fun maintainIfNeeded(client: TdClient?, force: Boolean = false): Boolean {
        if (!force && !needsMaintenance()) {
            val statsNow = refreshStats()
            if (statsNow.totalBytes <= statsNow.limitBytes) return false
        }
        maintain(client)
        return true
    }

    private fun emergencyTrim() {
        val now = System.currentTimeMillis()
        synchronized(metaLock) {
            val entries = docEntriesLocked()
            trimDocumentsLocked(entries, activeImageKeysSnapshot(), now, applyExpiry = true)
            trimImageCacheLocked(now, applyExpiry = true)
        }
        synchronized(videoLock) {
            val cache = videoCache
            if (cache != null) {
                trimVideoCacheLocked(
                    cache = cache,
                    maxBytes = (cacheBudget().videoBytes / 2).coerceAtLeast(0L),
                    activeKeys = activeVideoKeysSnapshot(),
                    applyExpiry = false,
                    now = now,
                )
            }
        }
    }

    fun flushMetadata() {
        synchronized(metaLock) { flushMetadataLocked() }
    }

    // ---------------------------------------------------------------------
    // Metadata persistence
    // ---------------------------------------------------------------------

    private fun docEntriesLocked(): MutableMap<String, DocEntry> {
        docEntries?.let { return it }
        val map = mutableMapOf<String, DocEntry>()
        val raw = prefs.getString(KEY_DOCUMENTS, null).orEmpty()
        raw.lineSequence().forEach { line ->
            if (line.isBlank()) return@forEach
            val parts = line.split('\t')
            if (parts.size >= 5) {
                val key = parts[0]
                val fileName = parts[1]
                val size = parts[2].toLongOrNull()
                val last = parts[3].toLongOrNull()
                val id = parts[4].toIntOrNull()
                if (key.isNotBlank() && fileName.isNotBlank() && size != null && last != null && id != null) {
                    map[key] = DocEntry(fileName, size, last, id)
                }
            }
        }
        docEntries = map
        return map
    }

    private fun imageEntriesLocked(): MutableMap<String, Long> {
        imageEntries?.let { return it }
        val map = mutableMapOf<String, Long>()
        val raw = prefs.getString(KEY_IMAGE_KEYS, null).orEmpty()
        raw.lineSequence().forEach { line ->
            val parts = line.split('\t')
            if (parts.size == 2) {
                val time = parts[1].toLongOrNull()
                if (parts[0].isNotBlank() && time != null) map[parts[0]] = time
            }
        }
        imageEntries = map
        return map
    }

    private fun maybeFlushMetadataLocked(now: Long) {
        if (metadataDirty && now - lastMetadataFlushMs > METADATA_FLUSH_INTERVAL_MS) {
            flushMetadataLocked(now)
        }
    }

    private fun flushMetadataLocked(now: Long = System.currentTimeMillis()) {
        val docs = docEntries?.orEmpty().orEmpty()
            .entries.joinToString("\n") { (key, e) ->
                val safeKey = key.replace('\t', '_').replace('\n', '_')
                "$safeKey\t${e.fileName}\t${e.sizeBytes}\t${e.lastAccessMs}\t${e.fileId}"
            }
        val images = imageEntries?.orEmpty().orEmpty()
            .entries.joinToString("\n") { (key, time) ->
                val safeKey = key.replace('\t', '_').replace('\n', '_')
                "$safeKey\t$time"
            }
        prefs.edit()
            .putString(KEY_DOCUMENTS, docs)
            .putString(KEY_IMAGE_KEYS, images)
            .apply()
        metadataDirty = false
        lastMetadataFlushMs = now
    }

    private fun loadStreamEntries(): Map<Int, StreamEntry> {
        val raw = prefs.getString(KEY_STREAMS, null) ?: return emptyMap()
        val out = mutableMapOf<Int, StreamEntry>()
        raw.lineSequence().forEach { line ->
            val parts = line.split('\t')
            if (parts.size == 3) {
                val id = parts[0].toIntOrNull()
                val size = parts[1].toLongOrNull()
                val used = parts[2].toLongOrNull()
                if (id != null && size != null && used != null) {
                    out[id] = StreamEntry(size, used)
                }
            }
        }
        return out
    }

    private fun saveStreamEntriesLocked(entries: Map<Int, StreamEntry>) {
        val encoded = entries.entries.joinToString("\n") { (id, e) ->
            "$id\t${e.sizeBytes}\t${e.lastUsedMs}"
        }
        prefs.edit().putString(KEY_STREAMS, encoded).apply()
    }

    private fun dirSize(dir: File): Long {
        if (!dir.exists()) return 0L
        var total = 0L
        dir.walkTopDown().forEach { file ->
            if (file.isFile) total += runCatching { file.length() }.getOrDefault(0L)
        }
        return total
    }

    private data class DocEntry(
        val fileName: String,
        val sizeBytes: Long,
        val lastAccessMs: Long,
        val fileId: Int,
    )

    private data class StreamEntry(val sizeBytes: Long, val lastUsedMs: Long)

    private companion object {
        const val CACHE_DIR_NAME = "media-cache"
        const val PREFS = "movra_cache_meta"
        const val KEY_LIMIT = "limit_bytes"
        const val KEY_DOCUMENTS = "document_entries"
        const val KEY_IMAGE_KEYS = "image_keys"
        const val KEY_STREAMS = "streams"
        const val KEY_LAST_CLEANUP = "last_cleanup_ms"

        const val TD_DOWNLOAD_TIMEOUT_MS = 60_000L
        const val INCOMPLETE_TTL_MS = 60L * 60 * 1000
        const val UNUSED_TTL_MS = 30L * 24 * 60 * 60 * 1000
        const val MAINTENANCE_INTERVAL_MS = 6L * 60 * 60 * 1000
        const val METADATA_FLUSH_INTERVAL_MS = 5L * 60 * 1000
        const val STREAM_TOUCH_PERSIST_MS = 5L * 60 * 1000
        const val VIDEO_FRAGMENT_BYTES = 2L * 1024 * 1024
    }

    /** Skips cache writes under low storage so streaming playback keeps working. */
    private inner class LowSpaceAwareCacheSink(
        private val delegate: DataSink,
    ) : DataSink {
        private var active = false

        override fun open(dataSpec: DataSpec) {
            active = false
            if (!hasSpaceForCacheWrite()) {
                emergencyTrim()
                if (!hasSpaceForCacheWrite()) return
            }
            try {
                delegate.open(dataSpec)
                active = true
            } catch (e: IOException) {
                active = false
            }
        }

        override fun write(buffer: ByteArray, offset: Int, length: Int) {
            if (!active) return
            try {
                delegate.write(buffer, offset, length)
            } catch (e: IOException) {
                active = false
                runCatching { delegate.close() }
            }
        }

        override fun close() {
            if (active) {
                active = false
                runCatching { delegate.close() }
            }
        }
    }
}
