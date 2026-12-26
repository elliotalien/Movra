package com.movra.android.ui

import android.content.Context
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import com.movra.android.domain.MediaRequest
import com.movra.android.domain.SaveKind
import com.movra.android.ui.theme.MovraTheme
import android.graphics.Color as AndroidColor

/**
 * Hosts the full-screen video player in a normal activity window, so the
 * black surface spans the whole display, including the system bar areas,
 * without the light app background showing above or below the video.
 */
class VideoPlayerActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val request = intent.getMediaRequest()

        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.setBackgroundDrawable(ColorDrawable(AndroidColor.BLACK))
        @Suppress("DEPRECATION")
        window.statusBarColor = AndroidColor.BLACK
        @Suppress("DEPRECATION")
        window.navigationBarColor = AndroidColor.BLACK
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            @Suppress("DEPRECATION")
            window.isStatusBarContrastEnforced = false
            @Suppress("DEPRECATION")
            window.isNavigationBarContrastEnforced = false
        }
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        setContent {
            MovraTheme(darkTheme = true) {
                VideoPlayerScreen(
                    request = request,
                    onDismiss = { finish() },
                )
            }
        }
    }

    companion object {
        fun intent(context: Context, request: MediaRequest): Intent =
            Intent(context, VideoPlayerActivity::class.java)
                .putMediaRequest(request)

        fun intent(context: Context, uriString: String, loop: Boolean = false): Intent =
            intent(
                context,
                MediaRequest(
                    savedUri = uriString,
                    mimeType = "video/mp4",
                    kind = SaveKind.VIDEO,
                    loop = loop,
                ),
            )
    }
}
