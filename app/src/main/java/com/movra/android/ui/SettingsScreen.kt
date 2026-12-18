package com.movra.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.movra.android.BuildConfig
import com.movra.android.domain.AppUpdateState
import com.movra.android.domain.CachePolicy
import com.movra.android.domain.CacheStats
import com.movra.android.domain.MediaMapper
import com.movra.android.ui.components.MovraIcon

@Composable
fun SettingsScreen(
    updateState: AppUpdateState,
    onCheckUpdate: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onRetryUpdate: () -> Unit,
    onLogout: () -> Unit,
    onBack: () -> Unit,
    cacheStats: CacheStats = CacheStats(),
    onSelectCacheLimit: (Long) -> Unit = {},
    onClearCache: () -> Unit = {},
    hideTextMessages: Boolean = false,
    onToggleHideTextMessages: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    BackHandler { onBack() }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showLimitPicker by remember { mutableStateOf(false) }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = {
                Text(
                    text = "Clear temporary cache?",
                    style = MaterialTheme.typography.titleMedium,
                )
            },
            text = {
                Text(
                    text = "This removes cached images, video buffers and document previews only. " +
                        "Your downloaded files in Gallery and Downloads will remain untouched.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirm = false
                        onClearCache()
                    },
                ) {
                    Text("Clear cache")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("Cancel")
                }
            },
            containerColor = MaterialTheme.colorScheme.surface,
        )
    }

    if (showLimitPicker) {
        AlertDialog(
            onDismissRequest = { showLimitPicker = false },
            title = {
                Text(
                    text = "Maximum cache size",
                    style = MaterialTheme.typography.titleMedium,
                )
            },
            text = {
                Column {
                    Text(
                        text = "When this limit is reached, MOVRA removes the least recently used cached items first. " +
                            "Downloaded files are never counted or removed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.size(12.dp))
                    CachePolicy.LIMIT_OPTIONS_BYTES.forEach { option ->
                        val selected = option == cacheStats.limitBytes
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable(role = Role.Button) {
                                    showLimitPicker = false
                                    onSelectCacheLimit(option)
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = cacheSizeLabel(option),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.weight(1f),
                            )
                            if (selected) {
                                MovraIcon(
                                    icon = MovraIcon.Check,
                                    contentDescription = "Selected",
                                    size = 18.dp,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLimitPicker = false }) {
                    Text("Cancel")
                }
            },
            containerColor = MaterialTheme.colorScheme.surface,
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .widthIn(max = 720.dp)
                .align(Alignment.TopCenter)
                .statusBarsPadding(),
        ) {
            SettingsTopBar(onBack = onBack)
            HorizontalDivider(
                thickness = Dp.Hairline,
                color = MaterialTheme.colorScheme.outlineVariant,
            )

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .navigationBarsPadding(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp),
            ) {
                item(key = "label-about") {
                    SectionLabel("About")
                }
                item(key = "version") {
                    InfoRow(
                        icon = MovraIcon.Chat,
                        title = "MOVRA",
                        subtitle = "Version ${BuildConfig.VERSION_NAME}",
                    )
                }
                item(key = "update") {
                    AppUpdateSection(
                        state = updateState,
                        currentVersion = BuildConfig.VERSION_NAME,
                        onCheck = onCheckUpdate,
                        onDownload = onDownloadUpdate,
                        onRetry = onRetryUpdate,
                    )
                }

                item(key = "label-storage") {
                    SectionLabel("Storage & cache")
                }
                item(key = "storage-overview") {
                    StorageOverview(cacheStats)
                }
                item(key = "storage-images") {
                    StorageDetailRow(MovraIcon.Image, "Images", cacheStats.imageBytes)
                }
                item(key = "storage-videos") {
                    StorageDetailRow(MovraIcon.Video, "Videos", cacheStats.videoBytes)
                }
                item(key = "storage-documents") {
                    StorageDetailRow(MovraIcon.File, "Documents & previews", cacheStats.documentBytes)
                }
                item(key = "storage-limit") {
                    SettingsActionRow(
                        icon = MovraIcon.Settings,
                        title = "Maximum cache size",
                        subtitle = "Oldest unused items are removed first. Downloads are never touched.",
                        trailing = cacheSizeLabel(cacheStats.limitBytes),
                        onClick = { showLimitPicker = true },
                    )
                }
                item(key = "storage-cleanup") {
                    InfoRow(
                        icon = MovraIcon.Check,
                        title = "Automatic cleanup",
                        subtitle = "On · runs in the background and when the limit is reached",
                    )
                }
                item(key = "clear-cache") {
                    SettingsActionRow(
                        icon = MovraIcon.Download,
                        title = "Clear cache",
                        subtitle = if (cacheStats.totalBytes > 0L) {
                            "${MediaMapper.formatBytes(cacheStats.totalBytes)} of temporary data. Downloaded files are kept."
                        } else {
                            "Temporary data only. Downloaded files are kept."
                        },
                        onClick = { showClearConfirm = true },
                    )
                }

                item(key = "label-chats") {
                    SectionLabel("Chats")
                }
                item(key = "hide-text-messages") {
                    SettingsActionRow(
                        icon = MovraIcon.Chat,
                        title = "Hide text messages",
                        subtitle = if (hideTextMessages) {
                            "Only photos, videos, documents and audio are shown. Tap to show text again."
                        } else {
                            "Show only media messages in chats and hide text messages."
                        },
                        trailing = if (hideTextMessages) "On" else "Off",
                        onClick = onToggleHideTextMessages,
                    )
                }

                item(key = "label-account") {
                    SectionLabel("Account")
                }
                item(key = "signout") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 64.dp)
                            .clickable(role = Role.Button, onClick = onLogout)
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center,
                        ) {
                            MovraIcon(
                                icon = MovraIcon.LogOut,
                                contentDescription = null,
                                size = 20.dp,
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Sign out",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Spacer(modifier = Modifier.size(2.dp))
                            Text(
                                text = "Log out of your Telegram account.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                item(key = "label-soon") {
                    SectionLabel("Coming soon")
                }
                item(key = "soon-autodownload") {
                    InfoRow(
                        icon = MovraIcon.Download,
                        title = "Auto-download",
                        subtitle = "Save new media from chosen chats automatically.",
                        muted = true,
                    )
                }
                item(key = "soon-filters") {
                    InfoRow(
                        icon = MovraIcon.Image,
                        title = "Media filters",
                        subtitle = "Show only photos, videos, or files in a chat.",
                        muted = true,
                    )
                }
                item(key = "soon-speed") {
                    InfoRow(
                        icon = MovraIcon.Video,
                        title = "Playback speed",
                        subtitle = "Watch videos faster or slower.",
                        muted = true,
                    )
                }
                item(key = "soon-theme") {
                    InfoRow(
                        icon = MovraIcon.Settings,
                        title = "Theme",
                        subtitle = "Choose light, dark, or follow the system.",
                        muted = true,
                    )
                }
            }
        }
    }
}

@Composable
private fun cacheSizeLabel(bytes: Long): String {
    val mb = bytes / (1024L * 1024L)
    return when {
        mb >= 1024L && mb % 1024L == 0L -> "${mb / 1024L} GB"
        mb > 0L && bytes % (1024L * 1024L) == 0L -> "$mb MB"
        else -> MediaMapper.formatBytes(bytes)
    }
}

@Composable
private fun StorageOverview(stats: CacheStats) {
    val fraction = if (stats.limitBytes > 0L) {
        (stats.totalBytes.toFloat() / stats.limitBytes.toFloat()).coerceIn(0f, 1f)
    } else 0f
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = MediaMapper.formatBytes(stats.totalBytes),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "used of ${cacheSizeLabel(stats.limitBytes)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 3.dp),
            )
        }
        Spacer(modifier = Modifier.size(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .heightIn(min = 3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

@Composable
private fun StorageDetailRow(icon: MovraIcon, title: String, bytes: Long) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .padding(horizontal = 20.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MovraIcon(
            icon = icon,
            contentDescription = null,
            size = 18.dp,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = MediaMapper.formatBytes(bytes),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}

@Composable
private fun SettingsActionRow(
    icon: MovraIcon,
    title: String,
    subtitle: String,
    trailing: String? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            MovraIcon(
                icon = icon,
                contentDescription = null,
                size = 20.dp,
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(modifier = Modifier.size(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = trailing,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(modifier = Modifier.width(4.dp))
            MovraIcon(
                icon = MovraIcon.ChevronRight,
                contentDescription = null,
                size = 18.dp,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SettingsTopBar(onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(start = 4.dp, end = 20.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.size(48.dp),
        ) {
            MovraIcon(
                icon = MovraIcon.Back,
                contentDescription = "Back",
                tint = MaterialTheme.colorScheme.onBackground,
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = "Settings",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        letterSpacing = 1.4.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 6.dp),
    )
}

@Composable
private fun InfoRow(
    icon: MovraIcon,
    title: String,
    subtitle: String,
    muted: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            MovraIcon(
                icon = icon,
                contentDescription = null,
                size = 20.dp,
                tint = if (muted) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = if (muted) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onBackground
                },
            )
            Spacer(modifier = Modifier.size(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (muted) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Soon",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
