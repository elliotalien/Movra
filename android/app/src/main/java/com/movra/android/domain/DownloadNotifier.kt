package com.movra.android.domain

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

/** Completion notifications for finished downloads (no ongoing progress UI). */
class DownloadNotifier(private val context: Context) {

    fun ensureChannel() {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Downloads", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
    }

    fun notifyCompleted(record: DownloadRecord) {
        ensureChannel()
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(record.name)
            .setContentText("Saved to Gallery/Downloads")
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(record.fileId, notification)
        } catch (e: SecurityException) {
            // POST_NOTIFICATIONS not granted (API 33+): silently skip.
        }
    }

    private companion object {
        const val CHANNEL_ID = "downloads"
    }
}
