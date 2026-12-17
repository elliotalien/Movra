package com.movra.android.domain

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.movra.android.MovraApplication
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

/**
 * Background temporary-cache maintenance. Runs periodically with WorkManager,
 * plus a one-time pass at startup when cleanup is due. It only cleans app
 * cache dirs and temporary TDLib cached copies; gallery/Downloads files are
 * never touched.
 */
class CacheMaintenanceWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? MovraApplication ?: return Result.success()
        return try {
            // Attaching the image loader lets maintenance trim/expire Coil entries too.
            app.currentImageLoader()
            app.mediaCache.maintainIfNeeded(MediaRuntime.client, force = false)
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.success()
        }
    }

    companion object {
        private const val PERIODIC_WORK = "movra-cache-maintenance-periodic"
        private const val ONE_TIME_WORK = "movra-cache-maintenance-once"

        fun schedulePeriodic(context: Context) {
            val request = PeriodicWorkRequestBuilder<CacheMaintenanceWorker>(
                12,
                TimeUnit.HOURS,
                1,
                TimeUnit.HOURS,
            )
                .setConstraints(
                    Constraints.Builder()
                        .setRequiresBatteryNotLow(true)
                        .build(),
                )
                .build()
            runCatching {
                WorkManager.getInstance(context.applicationContext)
                    .enqueueUniquePeriodicWork(
                        PERIODIC_WORK,
                        ExistingPeriodicWorkPolicy.KEEP,
                        request,
                    )
            }
        }

        fun scheduleNow(context: Context) {
            val request = OneTimeWorkRequestBuilder<CacheMaintenanceWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiresBatteryNotLow(true)
                        .build(),
                )
                .build()
            runCatching {
                WorkManager.getInstance(context.applicationContext)
                    .enqueueUniqueWork(
                        ONE_TIME_WORK,
                        ExistingWorkPolicy.KEEP,
                        request,
                    )
            }
        }
    }
}
