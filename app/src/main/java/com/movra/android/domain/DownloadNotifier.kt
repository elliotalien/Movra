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
        notify(
            id = record.fileId,
            title = record.name,
            text = "Saved to Gallery/Downloads",
            icon = android.R.drawable.stat_sys_download_done,
        )
    }

    fun notifyFailed(fileId: Int, name: String, error: String) {
        notify(
            id = fileId,
            title = name.ifBlank { "Download failed" },
            text = error.ifBlank { "Download failed" },
            icon = android.R.drawable.stat_notify_error,
        )
    }

    private fun notify(id: Int, title: String, text: String, icon: Int) {
        ensureChannel()
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(icon)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (e: SecurityException) {
            // POST_NOTIFICATIONS not granted (API 33+): silently skip.
        }
    }

    private companion object {
        const val CHANNEL_ID = "downloads"
    }
}
