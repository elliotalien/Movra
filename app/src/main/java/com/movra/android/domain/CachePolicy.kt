package com.movra.android.domain

import java.security.MessageDigest

/** Sizes and shares for the temporary media cache. Pure logic, easy to test. */
data class CacheBudget(
    val limitBytes: Long,
    val imageBytes: Long,
    val videoBytes: Long,
    val documentBytes: Long,
)

data class CacheStats(
    val totalBytes: Long = 0L,
    val imageBytes: Long = 0L,
    val videoBytes: Long = 0L,
    val documentBytes: Long = 0L,
    val limitBytes: Long = CachePolicy.DEFAULT_LIMIT_BYTES,
    val lastCleanupMs: Long = 0L,
)

/** One entry considered for last-recently-used eviction. */
data class CacheEntry(
    val key: String,
    val sizeBytes: Long,
    val lastAccessedMs: Long,
)

object CachePolicy {
    const val MB = 1024L * 1024L
    const val DEFAULT_LIMIT_BYTES = 500L * MB
    const val MIN_LIMIT_BYTES = 64L * MB
    const val MAX_LIMIT_BYTES = 2048L * MB
    const val MIN_FREE_SPACE_BYTES = 32L * MB

    fun canCacheWrite(usableSpaceBytes: Long): Boolean =
        usableSpaceBytes > MIN_FREE_SPACE_BYTES

    val LIMIT_OPTIONS_BYTES: List<Long> = listOf(
        100L * MB,
        250L * MB,
        500L * MB,
        1024L * MB,
        MAX_LIMIT_BYTES,
    )

    private const val IMAGE_SHARE = 0.35
    private const val VIDEO_SHARE = 0.50

    fun clampLimit(bytes: Long): Long =
        bytes.coerceIn(MIN_LIMIT_BYTES, MAX_LIMIT_BYTES)

    fun allocate(limitBytes: Long): CacheBudget {
        val limit = clampLimit(limitBytes)
        val image = (limit * IMAGE_SHARE).toLong()
        val video = (limit * VIDEO_SHARE).toLong()
        return CacheBudget(
            limitBytes = limit,
            imageBytes = image,
            videoBytes = video,
            documentBytes = (limit - image - video).coerceAtLeast(0L),
        )
    }

    /**
     * Picks entries to remove so the remaining total fits [maxBytes]. Oldest
     * access times go first; active keys are never selected. If [expireBeforeMs]
     * is set, entries unused since before that timestamp are selected too.
     */
    fun lruEvictionKeys(
        entries: List<CacheEntry>,
        maxBytes: Long,
        activeKeys: Set<String> = emptySet(),
        expireBeforeMs: Long? = null,
    ): List<String> {
        val candidates = entries.filter { it.key !in activeKeys }
        val selected = LinkedHashSet<String>()
        var total = entries.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        if (expireBeforeMs != null) {
            for (entry in candidates) {
                if (entry.lastAccessedMs > 0L && entry.lastAccessedMs < expireBeforeMs) {
                    if (selected.add(entry.key)) total -= entry.sizeBytes.coerceAtLeast(0L)
                }
            }
        }
        if (total <= maxBytes) return selected.toList()
        for (entry in candidates.sortedBy { it.lastAccessedMs }) {
            if (total <= maxBytes) break
            if (selected.add(entry.key)) total -= entry.sizeBytes.coerceAtLeast(0L)
        }
        return selected.toList()
    }

    fun stableFileName(prefix: String, key: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(key.toByteArray(Charsets.UTF_8))
        val hex = digest.take(12).joinToString("") { "%02x".format(it) }
        return "$prefix-$hex.bin"
    }
}
