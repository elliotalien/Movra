package com.movra.android

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.movra.android.domain.CacheMaintenanceWorker
import com.movra.android.domain.CachePolicy
import com.movra.android.domain.MediaCache
import com.movra.android.domain.TdImageFetcher
import com.movra.android.domain.TdImageKeyer

class MovraApplication : Application(), ImageLoaderFactory {
    lateinit var mediaCache: MediaCache
        private set

    @Volatile
    private var imageLoaderRef: ImageLoader? = null

    override fun onCreate() {
        super.onCreate()
        mediaCache = MediaCache(this)
        CacheMaintenanceWorker.schedulePeriodic(this)
        if (mediaCache.needsMaintenance()) {
            CacheMaintenanceWorker.scheduleNow(this)
        }
    }

    override fun newImageLoader(): ImageLoader = synchronized(this) {
        imageLoaderRef ?: buildImageLoader().also {
            imageLoaderRef = it
            mediaCache.attachImageLoader(it)
        }
    }

    fun currentImageLoader(): ImageLoader = newImageLoader()

    private fun buildImageLoader(): ImageLoader {
        return try {
            buildImageLoaderOnce()
        } catch (e: Exception) {
            // A corrupt disk-cache journal must never prevent images loading.
            runCatching { mediaCache.resetImageCacheDir() }
            buildImageLoaderOnce()
        }
    }

    private fun buildImageLoaderOnce(): ImageLoader {
        // Fixed safety ceiling; the active configured budget is enforced by
        // MediaCache's LRU trim (which can change without reopening Coil's journal).
        val imageLimit = CachePolicy.allocate(CachePolicy.MAX_LIMIT_BYTES).imageBytes
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(mediaCache.imageCacheDir)
                    .maxSizeBytes(imageLimit)
                    .build()
            }
            .components {
                add(TdImageKeyer(), com.movra.android.domain.TdImage::class.java)
                add(TdImageFetcher.Factory(mediaCache), com.movra.android.domain.TdImage::class.java)
            }
            .build()
    }
}
