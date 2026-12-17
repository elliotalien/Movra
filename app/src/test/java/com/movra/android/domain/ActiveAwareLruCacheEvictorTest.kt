package com.movra.android.domain

import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheSpan
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.ContentMetadataMutations
import androidx.media3.datasource.cache.DefaultContentMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.NavigableSet

class ActiveAwareLruCacheEvictorTest {

    private class FakeCache(private val evictor: ActiveAwareLruCacheEvictor) : Cache {
        val removed = mutableListOf<String>()
        private var space = 0L
        private val listeners = mutableMapOf<String, Cache.Listener>()
        private val spans = mutableListOf<CacheSpan>()

        fun addSpan(key: String, length: Long, timestamp: Long) {
            val span = CacheSpan(key, 0L, length, timestamp, File("/tmp/$key"))
            spans.add(span)
            space += length
            evictor.onSpanAdded(this, span)
        }

        override fun getUid(): Long = 1L
        override fun release() = Unit
        override fun addListener(key: String, listener: Cache.Listener): NavigableSet<CacheSpan> {
            listeners[key] = listener
            return sortedSetOf()
        }
        override fun removeListener(key: String, listener: Cache.Listener) {
            listeners.remove(key)
        }
        override fun getCachedSpans(key: String): NavigableSet<CacheSpan> =
            sortedSetOf<CacheSpan>().apply { addAll(spans.filter { it.key == key }) }
        override fun getKeys(): MutableSet<String> = spans.map { it.key }.toMutableSet()
        override fun getCacheSpace(): Long = space
        override fun startReadWrite(key: String, position: Long, length: Long): CacheSpan =
            throw UnsupportedOperationException()
        override fun startReadWriteNonBlocking(key: String, position: Long, length: Long): CacheSpan? = null
        override fun startFile(key: String, position: Long, length: Long): File =
            throw UnsupportedOperationException()
        override fun commitFile(file: File, length: Long) = Unit
        override fun releaseHoleSpan(holeSpan: CacheSpan) = Unit
        override fun removeResource(key: String) {
            spans.filter { it.key == key }.forEach { removeSpan(it) }
        }
        override fun removeSpan(span: CacheSpan) {
            if (spans.remove(span)) {
                removed.add(span.key)
                space -= span.length
                evictor.onSpanRemoved(this, span)
                listeners[span.key]?.onSpanRemoved(this, span)
            }
        }
        override fun isCached(key: String, position: Long, length: Long): Boolean = false
        override fun getCachedLength(key: String, position: Long, length: Long): Long = 0L
        override fun getCachedBytes(key: String, position: Long, length: Long): Long = 0L
        override fun applyContentMetadataMutations(
            key: String,
            mutations: ContentMetadataMutations,
        ) = throw Cache.CacheException("unused")
        override fun getContentMetadata(key: String): ContentMetadata = DefaultContentMetadata.EMPTY
    }

    @Test
    fun activePlaybackSpansAreNotEvictedWhileOtherSpansAre() {
        val active = mutableSetOf("playing")
        val evictor = ActiveAwareLruCacheEvictor(maxBytes = 100L) { active.toSet() }
        val cache = FakeCache(evictor)

        cache.addSpan("playing", 60L, 10L)
        cache.addSpan("old", 50L, 20L)

        // Over limit: the active span stays even though it is the oldest.
        assertTrue(cache.removed.contains("old"))
        assertFalse(cache.removed.contains("playing"))
        assertTrue(cache.getCachedSpans("playing").isNotEmpty())
    }

    @Test
    fun spansBecomeEvictableAfterPlaybackEnds() {
        val active = mutableSetOf("playing")
        val evictor = ActiveAwareLruCacheEvictor(maxBytes = 100L) { active.toSet() }
        val cache = FakeCache(evictor)

        cache.addSpan("playing", 60L, 10L)
        cache.addSpan("newer", 30L, 30L)
        assertEquals(2, cache.getKeys().size)

        active.clear()
        cache.addSpan("newest", 30L, 40L)

        // Over limit again; oldest span is now evictable.
        assertTrue(cache.removed.contains("playing"))
        assertFalse(cache.getCachedSpans("playing").isNotEmpty())
    }

    @Test
    fun allActiveSpansCanRemainOverLimitWithoutCrashing() {
        val active = mutableSetOf("a", "b")
        val evictor = ActiveAwareLruCacheEvictor(maxBytes = 50L) { active.toSet() }
        val cache = FakeCache(evictor)
        cache.addSpan("a", 40L, 10L)
        cache.addSpan("b", 40L, 20L)
        assertEquals(setOf("a", "b"), cache.getKeys())
        assertTrue(cache.removed.isEmpty())
    }
}
