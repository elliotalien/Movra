package com.movra.android.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.movra.android.domain.AppUpdateState
import com.movra.android.domain.MediaMapper
import com.movra.android.ui.components.MovraIcon
import com.movra.android.ui.components.MovraSpinner

private enum class InstallOutcome { STARTED, NEEDS_PERMISSION, FAILED }

private val XUpdSurface = Color(0xFF16181C)
private val XUpdWell = Color(0xFF202327)
private val XUpdDivider = Color(0xFF2F3336)
private val XUpdTextPrimary = Color(0xFFE7E9EA)
private val XUpdTextSecondary = Color(0xFF71767B)
private val XUpdBlue = Color(0xFF1D9BF0)
private val XUpdGreen = Color(0xFF00BA7C)
private val XUpdRed = Color(0xFFF4212E)
private val UpdateCardShape = RoundedCornerShape(16.dp)

private fun installApk(context: Context, apkPath: String): InstallOutcome {
    val file = java.io.File(apkPath)
    if (!file.exists()) return InstallOutcome.FAILED
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
        !context.packageManager.canRequestPackageInstalls()
    ) {
        val settings = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        ).apply {
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(settings)
            InstallOutcome.NEEDS_PERMISSION
        } catch (e: Exception) {
            InstallOutcome.FAILED
        }
    }
    return try {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        InstallOutcome.STARTED
    } catch (e: Exception) {
        InstallOutcome.FAILED
    }
}

/** Update row/card used in Settings. Shows version + Check when idle. */
@Composable
internal fun AppUpdateSection(
    state: AppUpdateState,
    currentVersion: String,
    onCheck: () -> Unit,
    onDownload: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    inCard: Boolean = false,
) {
    if (state is AppUpdateState.Idle) {
        val rowContent: @Composable () -> Unit = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(XUpdWell)
                        .border(
                            width = 0.5.dp,
                            color = XUpdDivider,
                            shape = RoundedCornerShape(10.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    MovraIcon(
                        icon = MovraIcon.Download,
                        contentDescription = null,
                        size = 20.dp,
                        tint = XUpdTextPrimary,
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "App update",
                        style = MaterialTheme.typography.titleSmall,
                        color = XUpdTextPrimary,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Version $currentVersion",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFeatureSettings = "tnum",
                        ),
                        color = XUpdTextSecondary,
                    )
                }
                BannerAction(
                    label = "Check",
                    onClick = onCheck,
                )
            }
        }
        if (inCard) {
            Box(modifier = modifier.fillMaxWidth()) {
                rowContent()
            }
        } else {
            Box(
                modifier = modifier
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .fillMaxWidth()
                    .clip(UpdateCardShape)
                    .background(XUpdSurface)
                    .border(
                        width = 0.5.dp,
                        color = XUpdDivider,
                        shape = UpdateCardShape,
                    ),
            ) {
                rowContent()
            }
        }
    } else {
        AppUpdateBanner(
            state = state,
            onDownload = onDownload,
            onRetry = onRetry,
            modifier = modifier,
            inCard = inCard,
        )
    }
}

/** Compact update card shown at the top of the chat list or embedded inside Settings. */
@Composable
internal fun AppUpdateBanner(
    state: AppUpdateState,
    onDownload: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    inCard: Boolean = false,
) {
    if (state is AppUpdateState.Idle) return
    val context = LocalContext.current
    var installMessage by remember(state) { mutableStateOf<String?>(null) }

    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val isDone = state is AppUpdateState.Ready || state is AppUpdateState.UpToDate
            val isDownloading = state is AppUpdateState.Downloading
            val wellBg = when {
                isDone -> XUpdGreen.copy(alpha = 0.14f)
                isDownloading -> XUpdBlue.copy(alpha = 0.14f)
                else -> XUpdWell
            }
            val wellBorder = when {
                isDone -> XUpdGreen.copy(alpha = 0.35f)
                isDownloading -> XUpdBlue.copy(alpha = 0.35f)
                else -> XUpdDivider
            }
            val iconTint = when {
                isDone -> XUpdGreen
                isDownloading -> XUpdBlue
                else -> XUpdTextPrimary
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(wellBg)
                    .border(
                        width = 0.5.dp,
                        color = wellBorder,
                        shape = RoundedCornerShape(10.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                MovraIcon(
                    icon = if (isDone) MovraIcon.Check else MovraIcon.Download,
                    contentDescription = null,
                    size = 20.dp,
                    tint = iconTint,
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                when (state) {
                    AppUpdateState.Idle -> Unit
                    AppUpdateState.Checking -> {
                        Text(
                            text = "Checking for updates",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    AppUpdateState.UpToDate -> {
                        Text(
                            text = "Up to date",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "You have the latest version.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    is AppUpdateState.Available -> {
                        Text(
                            text = "Update available",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Version ${state.release.versionName} is ready to download.",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFeatureSettings = "tnum",
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    is AppUpdateState.Downloading -> {
                        Text(
                            text = "Downloading update",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        val total = state.totalBytes
                        val label = if (total > 0) {
                            val percent = ((state.downloadedBytes * 100) / total).coerceIn(0, 100)
                            "$percent% of ${MediaMapper.formatBytes(total)}"
                        } else {
                            MediaMapper.formatBytes(state.downloadedBytes)
                        }
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFeatureSettings = "tnum",
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        if (total > 0) {
                            LinearProgressIndicator(
                                progress = { (state.downloadedBytes.toFloat() / total).coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp)),
                                color = XUpdBlue,
                                trackColor = XUpdDivider,
                                strokeCap = StrokeCap.Round,
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(2.dp)),
                                color = XUpdBlue,
                                trackColor = XUpdDivider,
                                strokeCap = StrokeCap.Round,
                            )
                        }
                    }
                    is AppUpdateState.Ready -> {
                        Text(
                            text = "Update ready",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = installMessage
                                ?: "Version ${state.release.versionName} is downloaded.",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFeatureSettings = "tnum",
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    is AppUpdateState.Failed -> {
                        Text(
                            text = "Update failed",
                            style = MaterialTheme.typography.titleSmall,
                            color = XUpdRed,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = XUpdTextSecondary,
                        )
                    }
                }
            }
            when (state) {
                AppUpdateState.Checking -> {
                    Box(
                        modifier = Modifier.size(48.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        MovraSpinner(
                            size = 20.dp,
                            color = XUpdBlue,
                        )
                    }
                }
                is AppUpdateState.Available -> {
                    Spacer(modifier = Modifier.width(4.dp))
                    BannerAction("Update", onDownload)
                }
                is AppUpdateState.Ready -> {
                    Spacer(modifier = Modifier.width(4.dp))
                    BannerAction("Install") {
                        installMessage = when (installApk(context, state.apkPath)) {
                            InstallOutcome.STARTED -> null
                            InstallOutcome.NEEDS_PERMISSION ->
                                "Allow installs for MOVRA, then tap Install again."
                            InstallOutcome.FAILED -> "Could not open the installer."
                        }
                    }
                }
                is AppUpdateState.Failed -> {
                    Spacer(modifier = Modifier.width(4.dp))
                    BannerAction("Retry", onRetry)
                }
                else -> Unit
            }
        }
    }

    if (inCard) {
        Box(modifier = modifier.fillMaxWidth()) {
            content()
        }
    } else {
        Box(
            modifier = modifier
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .fillMaxWidth()
                .clip(UpdateCardShape)
                .background(XUpdSurface)
                .border(
                    width = 0.5.dp,
                    color = XUpdDivider,
                    shape = UpdateCardShape,
                ),
        ) {
            content()
        }
    }
}

@Composable
private fun BannerAction(label: String, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        shape = CircleShape,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
        colors = ButtonDefaults.textButtonColors(
            contentColor = XUpdBlue,
        ),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .widthIn(min = 48.dp),
    ) {
        Text(text = label, style = MaterialTheme.typography.labelLarge)
    }
}
