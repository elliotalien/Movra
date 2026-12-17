package com.movra.android.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.remember
import com.movra.android.domain.MediaCache

/**
 * Acquires a cache-in-use lease during composition (before player creation)
 * and releases it when the composable leaves composition or is abandoned.
 */
internal class VideoCacheLease(
    private val cache: MediaCache?,
    private val key: String,
) : RememberObserver {
    private var active = false

    init {
        if (cache != null && key.isNotBlank()) {
            cache.beginVideoUse(key)
            active = true
        }
    }

    override fun onRemembered() = Unit

    override fun onForgotten() = release()

    override fun onAbandoned() = release()

    private fun release() {
        if (active) {
            active = false
            cache?.endVideoUse(key)
        }
    }
}

@Composable
internal fun rememberVideoCacheLease(cacheKey: String, enabled: Boolean = true) {
    remember(cacheKey, enabled) {
        if (enabled) VideoCacheLease(MediaRuntimeBridge.cache(), cacheKey) else null
    }
}

internal class ImageCacheLease(
    private val cache: MediaCache?,
    private val key: String,
) : RememberObserver {
    private var active = false

    init {
        if (cache != null && key.isNotBlank()) {
            cache.beginImageUse(key)
            active = true
        }
    }

    override fun onRemembered() = Unit

    override fun onForgotten() = release()

    override fun onAbandoned() = release()

    private fun release() {
        if (active) {
            active = false
            cache?.endImageUse(key)
        }
    }
}

@Composable
internal fun rememberImageCacheLease(cacheKey: String, enabled: Boolean = true) {
    remember(cacheKey, enabled) {
        if (enabled) ImageCacheLease(MediaRuntimeBridge.cache(), cacheKey) else null
    }
}

private object MediaRuntimeBridge {
    fun cache(): MediaCache? = com.movra.android.domain.MediaRuntime.cache
}
