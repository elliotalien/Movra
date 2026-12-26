package com.movra.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.movra.android.BuildConfig
import com.movra.android.R
import com.movra.android.data.PLAYBACK_SPEED_OPTIONS
import com.movra.android.data.formatPlaybackSpeed
import com.movra.android.domain.AppUpdateState
import com.movra.android.domain.CachePolicy
import com.movra.android.domain.CacheStats
import com.movra.android.domain.MediaMapper
import com.movra.android.ui.components.MovraIcon

private val XBackground = Color(0xFF000000)
private val XSurface = Color(0xFF16181C)
private val XWell = Color(0xFF202327)
private val XDivider = Color(0xFF2F3336)
private val XTextPrimary = Color(0xFFE7E9EA)
private val XTextSecondary = Color(0xFF71767B)
private val XBlue = Color(0xFF1D9BF0)
private val XBlueContainer = Color(0xFF0C2B42)
private val XRed = Color(0xFFF4212E)
private val XRedContainer = Color(0xFF330C10)
private val SettingsCardShape = RoundedCornerShape(16.dp)
private val SettingsDialogShape = RoundedCornerShape(16.dp)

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
    playbackSpeed: Float = 1.0f,
    onSelectPlaybackSpeed: (Float) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    BackHandler { onBack() }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showLimitPicker by remember { mutableStateOf(false) }
    var showSpeedPicker by remember { mutableStateOf(false) }

    if (showClearConfirm) {
        SettingsDialog(
            onDismissRequest = { showClearConfirm = false },
            title = "Clear temporary cache?",
            confirmLabel = "Clear cache",
            confirmColor = XRed,
            onConfirm = {
                showClearConfirm = false
                onClearCache()
            },
            dismissLabel = "Cancel",
            onDismiss = { showClearConfirm = false },
        ) {
            Text(
                text = "This removes cached images, video buffers and document previews only. " +
                    "Your downloaded files in Gallery and Downloads will remain untouched.",
                style = MaterialTheme.typography.bodyMedium,
                color = XTextSecondary,
            )
        }
    }

    if (showLimitPicker) {
        SettingsDialog(
            onDismissRequest = { showLimitPicker = false },
            title = "Maximum cache size",
            dismissLabel = "Cancel",
            onDismiss = { showLimitPicker = false },
        ) {
            Column {
                Text(
                    text = "When this limit is reached, MOVRA removes the least recently used cached items first. " +
                        "Downloaded files are never counted or removed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = XTextSecondary,
                )
                Spacer(modifier = Modifier.height(12.dp))
                CachePolicy.LIMIT_OPTIONS_BYTES.forEach { option ->
                    val selected = option == cacheStats.limitBytes
                    PickerOptionRow(
                        label = cacheSizeLabel(option),
                        selected = selected,
                        tabular = true,
                        onClick = {
                            showLimitPicker = false
                            onSelectCacheLimit(option)
                        },
                    )
                    if (option != CachePolicy.LIMIT_OPTIONS_BYTES.last()) {
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                }
            }
        }
    }

    if (showSpeedPicker) {
        SettingsDialog(
            onDismissRequest = { showSpeedPicker = false },
            title = "Default playback speed",
            dismissLabel = "Cancel",
            onDismiss = { showSpeedPicker = false },
        ) {
            Column {
                PLAYBACK_SPEED_OPTIONS.forEach { option ->
                    val selected = option == playbackSpeed
                    PickerOptionRow(
                        label = formatPlaybackSpeed(option),
                        selected = selected,
                        tabular = true,
                        onClick = {
                            showSpeedPicker = false
                            onSelectPlaybackSpeed(option)
                        },
                    )
                    if (option != PLAYBACK_SPEED_OPTIONS.last()) {
                        Spacer(modifier = Modifier.height(2.dp))
                    }
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(XBackground),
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
                thickness = 0.5.dp,
                color = XDivider,
            )

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(top = 4.dp, bottom = 32.dp),
            ) {
                item(key = "section-about") {
                    SectionLabel("About")
                    SettingsCard {
                        MovraAboutRow(versionName = BuildConfig.VERSION_NAME)
                    }
                }

                item(key = "section-storage") {
                    SectionLabel("Storage & cache")
                    SettingsCard {
                        StorageOverview(cacheStats)
                        CardDivider(insetStart = 16.dp)
                        StorageDetailRow(
                            icon = MovraIcon.Image,
                            dotColor = XBlue,
                            title = "Images",
                            bytes = cacheStats.imageBytes,
                        )
                        StorageDetailRow(
                            icon = MovraIcon.Video,
                            dotColor = XTextPrimary,
                            title = "Videos",
                            bytes = cacheStats.videoBytes,
                        )
                        StorageDetailRow(
                            icon = MovraIcon.File,
                            dotColor = XTextSecondary,
                            title = "Documents & previews",
                            bytes = cacheStats.documentBytes,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        CardDivider(insetStart = 16.dp)
                        SettingsActionRow(
                            icon = MovraIcon.Settings,
                            title = "Maximum cache size",
                            subtitle = "Oldest unused items are removed first. Downloads are never touched.",
                            trailing = cacheSizeLabel(cacheStats.limitBytes),
                            onClick = { showLimitPicker = true },
                        )
                        CardDivider()
                        InfoRow(
                            icon = MovraIcon.Check,
                            title = "Automatic cleanup",
                            subtitle = "On · runs in the background and when the limit is reached",
                        )
                        CardDivider()
                        SettingsActionRow(
                            icon = MovraIcon.Download,
                            title = "Clear cache",
                            subtitle = if (cacheStats.totalBytes > 0L) {
                                "${MediaMapper.formatBytes(cacheStats.totalBytes)} of temporary data. Downloaded files are kept."
                            } else {
                                "Temporary data only. Downloaded files are kept."
                            },
                            tabularSubtitle = true,
                            onClick = { showClearConfirm = true },
                        )
                    }
                }

                item(key = "section-playback") {
                    SectionLabel("Playback")
                    SettingsCard {
                        SettingsActionRow(
                            icon = MovraIcon.Video,
                            title = "Playback speed",
                            subtitle = "Default speed when playing videos.",
                            trailing = formatPlaybackSpeed(playbackSpeed),
                            onClick = { showSpeedPicker = true },
                        )
                    }
                }

                item(key = "section-chats") {
                    SectionLabel("Chats")
                    SettingsCard {
                        SettingsSwitchRow(
                            icon = MovraIcon.Chat,
                            title = "Hide text messages",
                            subtitle = if (hideTextMessages) {
                                "Only photos, videos, documents and audio are shown."
                            } else {
                                "Show only media messages in chats and hide text."
                            },
                            checked = hideTextMessages,
                            onToggle = onToggleHideTextMessages,
                        )
                    }
                }

                item(key = "section-account") {
                    SectionLabel("Account")
                    SettingsCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 64.dp)
                                .clickable(role = Role.Button, onClick = onLogout)
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(XRedContainer)
                                    .border(
                                        width = 0.5.dp,
                                        color = XRed.copy(alpha = 0.28f),
                                        shape = RoundedCornerShape(10.dp),
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                MovraIcon(
                                    icon = MovraIcon.LogOut,
                                    contentDescription = null,
                                    size = 20.dp,
                                    tint = XRed,
                                )
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Sign out",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = XRed,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Log out of your Telegram account.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = XTextSecondary,
                                )
                            }
                        }
                    }
                }

                item(key = "section-update") {
                    SectionLabel("App update")
                    SettingsCard {
                        AppUpdateSection(
                            state = updateState,
                            currentVersion = BuildConfig.VERSION_NAME,
                            onCheck = onCheckUpdate,
                            onDownload = onDownloadUpdate,
                            onRetry = onRetryUpdate,
                            inCard = true,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(SettingsCardShape)
            .background(XSurface)
            .border(
                width = 0.5.dp,
                color = XDivider,
                shape = SettingsCardShape,
            ),
        content = content,
    )
}

@Composable
private fun CardDivider(insetStart: Dp = 70.dp) {
    HorizontalDivider(
        modifier = Modifier.padding(start = insetStart, end = 16.dp),
        thickness = 0.5.dp,
        color = XDivider,
    )
}

@Composable
private fun SettingsDialog(
    onDismissRequest: () -> Unit,
    title: String,
    dismissLabel: String,
    onDismiss: () -> Unit,
    confirmLabel: String? = null,
    confirmColor: Color = XBlue,
    onConfirm: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Dialog(onDismissRequest = onDismissRequest) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(SettingsDialogShape)
                .background(XSurface)
                .border(
                    width = 1.dp,
                    color = XDivider,
                    shape = SettingsDialogShape,
                )
                .padding(start = 24.dp, end = 24.dp, top = 22.dp, bottom = 12.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = XTextPrimary,
            )
            Spacer(modifier = Modifier.height(12.dp))
            content()
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(
                    onClick = onDismiss,
                    shape = CircleShape,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = XTextSecondary,
                    ),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(text = dismissLabel, style = MaterialTheme.typography.labelLarge)
                }
                if (confirmLabel != null && onConfirm != null) {
                    Spacer(modifier = Modifier.width(4.dp))
                    TextButton(
                        onClick = onConfirm,
                        shape = CircleShape,
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = confirmColor,
                        ),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(text = confirmLabel, style = MaterialTheme.typography.labelLarge)
                    }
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
    val limit = stats.limitBytes.coerceAtLeast(1L).toFloat()
    val totalFraction = (stats.totalBytes.toFloat() / limit).coerceIn(0f, 1f)
    val imageColor = XBlue
    val videoColor = XTextPrimary
    val documentColor = XTextSecondary

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(
            verticalAlignment = Alignment.Bottom,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = MediaMapper.formatBytes(stats.totalBytes),
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFeatureSettings = "tnum",
                ),
                color = XTextPrimary,
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "used of ${cacheSizeLabel(stats.limitBytes)}",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFeatureSettings = "tnum",
                ),
                color = XTextSecondary,
                modifier = Modifier
                    .weight(1f)
                    .padding(bottom = 3.dp),
            )
            val percent = (totalFraction * 100f).toInt().coerceIn(0, 100)
            Text(
                text = "$percent%",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFeatureSettings = "tnum",
                ),
                color = XTextSecondary,
                modifier = Modifier.padding(bottom = 3.dp),
            )
        }
        Spacer(modifier = Modifier.height(10.dp))

        // Segmented horizontal bar across Images (X Blue), Videos (Crisp White), Documents (Muted Gray).
        val categorySum = (stats.imageBytes + stats.videoBytes + stats.documentBytes).coerceAtLeast(0L)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(XDivider),
        ) {
            if (categorySum > 0L && totalFraction > 0f) {
                val imageWeight = (stats.imageBytes.toFloat() / categorySum.toFloat()) * totalFraction
                val videoWeight = (stats.videoBytes.toFloat() / categorySum.toFloat()) * totalFraction
                val docWeight = (stats.documentBytes.toFloat() / categorySum.toFloat()) * totalFraction
                if (imageWeight > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .weight(imageWeight)
                            .background(imageColor),
                    )
                }
                if (videoWeight > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .weight(videoWeight)
                            .background(videoColor),
                    )
                }
                if (docWeight > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .weight(docWeight)
                            .background(documentColor),
                    )
                }
                val remaining = (1f - totalFraction).coerceAtLeast(0f)
                if (remaining > 0f) {
                    Spacer(modifier = Modifier.weight(remaining))
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LegendItem(color = imageColor, label = "Images")
            LegendItem(color = videoColor, label = "Videos")
            LegendItem(color = documentColor, label = "Docs")
        }
    }
}

@Composable
private fun LegendItem(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun StorageDetailRow(
    icon: MovraIcon,
    dotColor: Color,
    title: String,
    bytes: Long,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 42.dp)
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Spacer(modifier = Modifier.width(10.dp))
        MovraIcon(
            icon = icon,
            contentDescription = null,
            size = 16.dp,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = MediaMapper.formatBytes(bytes),
            style = MaterialTheme.typography.labelLarge.copy(
                fontFeatureSettings = "tnum",
            ),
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
    tabularSubtitle: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconWell(icon = icon)
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = if (tabularSubtitle) {
                    MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum")
                } else {
                    MaterialTheme.typography.bodySmall
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = trailing,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFeatureSettings = "tnum",
                ),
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
private fun SettingsSwitchRow(
    icon: MovraIcon,
    title: String,
    subtitle: String,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = { onToggle() },
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconWell(icon = icon)
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = XBlue,
                checkedBorderColor = XBlue,
                uncheckedThumbColor = XTextSecondary,
                uncheckedTrackColor = XWell,
                uncheckedBorderColor = XDivider,
            ),
        )
    }
}

@Composable
private fun IconWell(icon: MovraIcon) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(XWell)
            .border(
                width = 0.5.dp,
                color = XDivider,
                shape = RoundedCornerShape(10.dp),
            ),
        contentAlignment = Alignment.Center,
    ) {
        MovraIcon(
            icon = icon,
            contentDescription = null,
            size = 20.dp,
            tint = XTextPrimary,
        )
    }
}

@Composable
private fun SettingsTopBar(onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(start = 8.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.size(48.dp),
        ) {
            MovraIcon(
                icon = MovraIcon.Back,
                contentDescription = "Back",
                tint = XTextPrimary,
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "Settings",
            style = MaterialTheme.typography.titleLarge,
            color = XTextPrimary,
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        letterSpacing = 1.4.sp,
        color = XTextSecondary,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp),
    )
}

@Composable
private fun InfoRow(
    icon: MovraIcon,
    title: String,
    subtitle: String,
    tabularSubtitle: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconWell(icon = icon)
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = if (tabularSubtitle) {
                    MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum")
                } else {
                    MaterialTheme.typography.bodySmall
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PickerOptionRow(
    label: String,
    selected: Boolean,
    tabular: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(
                color = if (selected) XBlueContainer else Color.Transparent,
                shape = RoundedCornerShape(10.dp),
            )
            .border(
                width = if (selected) 0.5.dp else 0.dp,
                color = if (selected) XBlue.copy(alpha = 0.4f) else Color.Transparent,
                shape = RoundedCornerShape(10.dp),
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = if (tabular) {
                MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum")
            } else {
                MaterialTheme.typography.titleSmall
            },
            color = if (selected) {
                MaterialTheme.colorScheme.onTertiaryContainer
            } else {
                XTextPrimary
            },
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            MovraIcon(
                icon = MovraIcon.Check,
                contentDescription = "Selected",
                size = 18.dp,
                tint = XBlue,
            )
        }
    }
}

@Composable
private fun MovraAboutRow(versionName: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(XBackground)
                .border(
                    width = 1.dp,
                    color = XDivider,
                    shape = RoundedCornerShape(10.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(64.dp),
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "MOVRA",
                style = MaterialTheme.typography.titleSmall,
                color = XTextPrimary,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Version $versionName",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFeatureSettings = "tnum",
                ),
                color = XTextSecondary,
            )
        }
    }
}
