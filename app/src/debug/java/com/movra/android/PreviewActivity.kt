package com.movra.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import com.movra.android.ui.ImageViewerActivity
import com.movra.android.ui.VideoPlayerActivity

/** Debug-only launcher for the full-screen media viewers. */
class PreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val imagePath = intent.getStringExtra("image")
        if (imagePath != null) {
            startActivity(ImageViewerActivity.intent(this, imagePath))
        } else {
            val path = intent.getStringExtra("path")
                ?: "/sdcard/Android/data/com.movra.android/files/portrait.mp4"
            startActivity(VideoPlayerActivity.intent(this, path))
        }
        finish()
    }
}
