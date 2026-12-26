package com.movra.android.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Opens a saved MediaStore entry in another app (gallery, video player, ...).
 * Falls back to the share chooser when no app can view the file.
 * Returns true when an app was started.
 */
internal fun openSavedMedia(context: Context, uriString: String, mimeType: String): Boolean {
    val uri = Uri.parse(uriString)
    if (!uri.scheme.equals("content", ignoreCase = true)) return false
    val baseFlags = if (context is Activity) 0 else Intent.FLAG_ACTIVITY_NEW_TASK
    val viewIntent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, mimeType)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or baseFlags)
    }
    try {
        context.startActivity(viewIntent)
        return true
    } catch (e: ActivityNotFoundException) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or baseFlags)
        }
        return try {
            context.startActivity(Intent.createChooser(shareIntent, "Open with"))
            true
        } catch (e: ActivityNotFoundException) {
            false
        }
    }
}
