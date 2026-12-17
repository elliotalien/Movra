package com.movra.android.domain

import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheEvictor
import androidx.media3.datasource.cache.CacheSpan
import java.util.TreeSet

/**
 * Media3 LRU evictor that refuses to evict spans belonging to a currently
 * active playback session. Media3's stock LeastRecentlyUsedCacheEvictor can
 * remove just-written spans of the file being played when the cache fills;
 * deferring those removals keeps active playback uninterrupted. The cache is
 * trimmed on the next maintenance pass after playback ends.
 */
class ActiveAwareLruCacheEvictor(
    private val maxBytes: Long,
    private val activeKeys: () -> Set<String>,
) : CacheEvictor {

    private val leastRecentlyUsed = TreeSet<CacheSpan> { a, b ->
        val diff = a.lastTouchTimestamp - b.lastTouchTimestamp
        if (diff != 0L) diff.toInt() else a.compareTo(b)
    }
    private var currentSize = 0L

    override fun requiresCacheSpanTouches(): Boolean = true

    override fun onCacheInitialized() = Unit

    override fun onStartFile(cache: Cache, key: String, position: Long, length: Long) {
        if (length != -1L) evictCache(cache, length)
    }

    @Synchronized
    override fun onSpanAdded(cache: Cache, span: CacheSpan) {
        if (leastRecentlyUsed.add(span)) currentSize += span.length
        evictCache(cache, 0L)
    }

    @Synchronized
    override fun onSpanRemoved(cache: Cache, span: CacheSpan) {
        if (leastRecentlyUsed.remove(span)) currentSize -= span.length
    }

    @Synchronized
    override fun onSpanTouched(cache: Cache, oldSpan: CacheSpan, newSpan: CacheSpan) {
        onSpanRemoved(cache, oldSpan)
        onSpanAdded(cache, newSpan)
    }

    private fun evictCache(cache: Cache, requiredSpace: Long) {
        while (currentSize + requiredSpace > maxBytes) {
            val protectedKeys = activeKeys()
            // Find the oldest evictable span without holding an iterator across
            // cache.removeSpan(), which synchronously calls onSpanRemoved().
            val candidate = leastRecentlyUsed.firstOrNull { it.key !in protectedKeys } ?: break
            val before = currentSize
            cache.removeSpan(candidate)
            if (leastRecentlyUsed.contains(candidate)) {
                // Fallback if the cache did not notify onSpanRemoved.
                leastRecentlyUsed.remove(candidate)
                currentSize -= candidate.length
            }
            if (before == currentSize) break
        }
    }
}
