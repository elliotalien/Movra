package com.movra.android.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CachePolicyTest {

    @Test
    fun defaultAndMaximumLimitsAreEnforced() {
        assertEquals(500L * CachePolicy.MB, CachePolicy.DEFAULT_LIMIT_BYTES)
        assertEquals(CachePolicy.MAX_LIMIT_BYTES, CachePolicy.clampLimit(Long.MAX_VALUE))
        assertEquals(CachePolicy.MIN_LIMIT_BYTES, CachePolicy.clampLimit(1L))
        assertEquals(2048L * CachePolicy.MB, CachePolicy.MAX_LIMIT_BYTES)
    }

    @Test
    fun budgetSharesSumToConfiguredLimit() {
        for (option in CachePolicy.LIMIT_OPTIONS_BYTES) {
            val budget = CachePolicy.allocate(option)
            assertEquals(option, budget.limitBytes)
            assertEquals(option, budget.imageBytes + budget.videoBytes + budget.documentBytes)
            assertTrue(budget.imageBytes > 0L)
            assertTrue(budget.videoBytes > 0L)
            assertTrue(budget.documentBytes > 0L)
        }
    }

    @Test
    fun lruEvictionRemovesOldestUnusedEntriesFirst() {
        val entries = listOf(
            CacheEntry("old", 40, 100L),
            CacheEntry("mid", 40, 200L),
            CacheEntry("new", 40, 300L),
        )
        val evicted = CachePolicy.lruEvictionKeys(entries, maxBytes = 80L)
        assertEquals(listOf("old"), evicted)
    }

    @Test
    fun lruEvictionStopsAtMaxBytesAndSkipsActiveEntries() {
        val entries = listOf(
            CacheEntry("active-oldest", 60, 100L),
            CacheEntry("second", 50, 200L),
            CacheEntry("third", 50, 300L),
            CacheEntry("newest", 50, 400L),
        )
        val evicted = CachePolicy.lruEvictionKeys(
            entries = entries,
            maxBytes = 100L,
            activeKeys = setOf("active-oldest"),
        )
        // active-oldest stays; remaining 60 + 50 > 100, so the newest is removed too.
        assertEquals(listOf("second", "third", "newest"), evicted)
        assertFalse("active-oldest" in evicted)
    }

    @Test
    fun expirationSelectsUnusedEntriesEvenWhenUnderLimit() {
        val entries = listOf(
            CacheEntry("expired", 10, 500L),
            CacheEntry("fresh", 10, 5_000L),
            CacheEntry("active-expired", 10, 400L),
        )
        val evicted = CachePolicy.lruEvictionKeys(
            entries = entries,
            maxBytes = 1_000L,
            activeKeys = setOf("active-expired"),
            expireBeforeMs = 1_000L,
        )
        assertEquals(listOf("expired"), evicted)
    }

    @Test
    fun lowStorageThresholdStopsNewCacheWrites() {
        assertTrue(CachePolicy.canCacheWrite(CachePolicy.MIN_FREE_SPACE_BYTES + 1))
        assertFalse(CachePolicy.canCacheWrite(CachePolicy.MIN_FREE_SPACE_BYTES))
        assertFalse(CachePolicy.canCacheWrite(0L))
    }

    @Test
    fun stableFileNameIsDeterministicAndSafe() {
        val first = CachePolicy.stableFileName("doc", "msg-1-2")
        val second = CachePolicy.stableFileName("doc", "msg-1-2")
        val other = CachePolicy.stableFileName("doc", "msg-1-3")
        assertEquals(first, second)
        assertTrue(first.startsWith("doc-"))
        assertTrue(first.endsWith(".bin"))
        assertFalse(first.contains('/'))
        assertFalse(first.contains(':'))
        assertFalse(first == other)
    }
}
