package com.movra.android.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.movra.android.data.DownloadHistoryStore
import com.movra.android.domain.DownloadRecord
import com.movra.android.domain.MediaMapper
import com.movra.android.ui.components.LiquidGlassBackdrop
import com.movra.android.ui.components.LiquidGlassOrb
import com.movra.android.ui.components.LiquidGlassSurface
import com.movra.android.ui.components.MovraEmptyState
import com.movra.android.ui.components.MovraIcon
import com.movra.android.ui.components.MovraSpinner
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val DownloadsCardShape = RoundedCornerShape(24.dp)
private val DownloadsDialogShape = RoundedCornerShape(28.dp)
private val DownloadsDialogTint = Color(0xFF16161C).copy(alpha = 0.90f)
private val DownloadsGlassDividerColor = Color.White.copy(alpha = 0.08f)

@Composable
fun DownloadsScreen(
    store: DownloadHistoryStore,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit = {},
    activeDownloadCount: Int = 0,
    onCancelAllDownloads: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }
    val records by store.records.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    DownloadsContent(
        records = records,
        onBack = onBack,
        onOpenRecord = { record ->
            val mime = mimeFromName(record.name)
            if (mime.startsWith("image/")) {
                context.startActivity(ImageViewerActivity.intent(context, record.savedUri, mime))
            } else {
                openSavedMedia(context, record.savedUri, mime)
            }
        },
        onOpenSettings = onOpenSettings,
        onClearHistory = { scope.launch { store.clear() } },
        activeDownloadCount = activeDownloadCount,
        onCancelAllDownloads = onCancelAllDownloads,
        modifier = modifier,
    )
}

@Composable
internal fun DownloadsContent(
    records: List<DownloadRecord>,
    onBack: () -> Unit,
    onOpenRecord: (DownloadRecord) -> Unit,
    onOpenSettings: () -> Unit = {},
    onClearHistory: () -> Unit = {},
    activeDownloadCount: Int = 0,
    onCancelAllDownloads: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var showClearConfirm by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val isScrolled by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0
        }
    }
    val dividerAlpha by animateFloatAsState(
        targetValue = if (isScrolled) 1f else 0f,
        animationSpec = tween(durationMillis = 160),
        label = "downloads-top-divider",
    )

    if (showClearConfirm) {
        Dialog(onDismissRequest = { showClearConfirm = false }) {
            LiquidGlassSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = DownloadsDialogShape,
                tintColor = DownloadsDialogTint,
            ) {
                Column(
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 22.dp, bottom = 12.dp),
                ) {
                    Text(
                        text = "Clear download history?",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "This removes the list of saved files only. Files you already downloaded stay in Gallery and Downloads.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(
                            onClick = { showClearConfirm = false },
                            shape = CircleShape,
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text("Cancel", style = MaterialTheme.typography.labelLarge)
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        TextButton(
                            onClick = {
                                showClearConfirm = false
                                onClearHistory()
                            },
                            shape = CircleShape,
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.error,
                            ),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text("Clear history", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }

    LiquidGlassBackdrop(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .widthIn(max = 720.dp)
                .align(Alignment.TopCenter)
                .statusBarsPadding(),
        ) {
            DownloadsTopBar(
                count = records.size,
                onBack = onBack,
                onOpenSettings = onOpenSettings,
                onClearHistory = { showClearConfirm = true },
            )
            HorizontalDivider(
                thickness = Dp.Hairline,
                color = DownloadsGlassDividerColor,
                modifier = Modifier.alpha(dividerAlpha),
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .navigationBarsPadding(),
            ) {
                if (records.isEmpty() && activeDownloadCount == 0) {
                    MovraEmptyState(
                        icon = MovraIcon.Download,
                        title = "Nothing saved yet",
                        body = "Download a photo, video, or file from any chat. Saved items appear here.",
                        modifier = Modifier.align(Alignment.Center),
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp),
                    ) {
                        if (activeDownloadCount > 0) {
                            item(key = "active-downloads-banner") {
                                ActiveDownloadsBanner(
                                    count = activeDownloadCount,
                                    onStopAll = onCancelAllDownloads,
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                            }
                        }
                        if (records.isNotEmpty()) {
                            item(key = "downloads-card") {
                                LiquidGlassSurface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                    shape = DownloadsCardShape,
                                ) {
                                    Column {
                                        records.forEachIndexed { index, record ->
                                            DownloadRow(
                                                record = record,
                                                isLast = index == records.lastIndex,
                                                onClick = { onOpenRecord(record) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadsTopBar(
    count: Int,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onClearHistory: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LiquidGlassOrb(
            onClick = onBack,
            contentDescription = "Back",
            size = 48.dp,
        ) {
            MovraIcon(
                icon = MovraIcon.Back,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onBackground,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Downloads",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (count > 0) {
                val noun = if (count == 1) "file" else "files"
                Text(
                    text = "$count saved $noun",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFeatureSettings = "tnum",
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (count > 0) {
            LiquidGlassOrb(
                onClick = onClearHistory,
                contentDescription = "Clear download history",
                size = 48.dp,
            ) {
                MovraIcon(
                    icon = MovraIcon.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    size = 20.dp,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
        }
        LiquidGlassOrb(
            onClick = onOpenSettings,
            contentDescription = "Settings",
            size = 48.dp,
        ) {
            MovraIcon(
                icon = MovraIcon.Settings,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                size = 20.dp,
            )
        }
    }
}

@Composable
private fun DownloadRow(
    record: DownloadRecord,
    isLast: Boolean,
    onClick: () -> Unit,
) {
    val style = fileIconStyle(record.name)
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 68.dp)
                .clickable(role = Role.Button, onClickLabel = "Open file", onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(style.containerColor)
                    .border(
                        width = 0.5.dp,
                        color = style.borderColor,
                        shape = RoundedCornerShape(14.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                MovraIcon(
                    icon = style.icon,
                    contentDescription = null,
                    size = 20.dp,
                    tint = style.iconTint,
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = record.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${MediaMapper.formatBytes(record.sizeBytes)} · ${formatDate(record.finishedAtEpochMs)}",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFeatureSettings = "tnum",
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            MovraIcon(
                icon = MovraIcon.ChevronRight,
                contentDescription = null,
                size = 20.dp,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (!isLast) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 72.dp, end = 16.dp),
                thickness = Dp.Hairline,
                color = DownloadsGlassDividerColor,
            )
        }
    }
}

private data class FileIconStyle(
    val icon: MovraIcon,
    val containerColor: Color,
    val borderColor: Color,
    val iconTint: Color,
)

@Composable
private fun fileIconStyle(name: String): FileIconStyle {
    val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
    return when (ext) {
        "jpg", "jpeg", "png", "webp", "gif", "bmp", "heic" -> FileIconStyle(
            icon = MovraIcon.Image,
            containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
            borderColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.28f),
            iconTint = MaterialTheme.colorScheme.tertiary,
        )
        "mp4", "mov", "webm", "mkv", "avi", "3gp" -> FileIconStyle(
            icon = MovraIcon.Video,
            containerColor = Color.White.copy(alpha = 0.08f),
            borderColor = Color.White.copy(alpha = 0.16f),
            iconTint = MaterialTheme.colorScheme.primary,
        )
        "ogg", "mp3", "m4a", "wav", "flac", "aac", "opus" -> FileIconStyle(
            icon = MovraIcon.Music,
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
            borderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.22f),
            iconTint = MaterialTheme.colorScheme.secondary,
        )
        else -> FileIconStyle(
            icon = MovraIcon.File,
            containerColor = Color.White.copy(alpha = 0.06f),
            borderColor = Color.White.copy(alpha = 0.12f),
            iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun openRecord(context: Context, record: DownloadRecord) {
    openSavedMedia(context, record.savedUri, mimeFromName(record.name))
}

private fun mimeFromName(name: String): String {
    val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
    return when (ext) {
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "bmp" -> "image/bmp"
        "heic" -> "image/heic"
        "mp4", "m4v" -> "video/mp4"
        "mkv" -> "video/x-matroska"
        "mov" -> "video/quicktime"
        "webm" -> "video/webm"
        "avi" -> "video/x-msvideo"
        "3gp" -> "video/3gpp"
        "ogg", "opus" -> "audio/ogg"
        "mp3" -> "audio/mpeg"
        "m4a" -> "audio/mp4"
        "wav" -> "audio/wav"
        "flac" -> "audio/flac"
        "aac" -> "audio/aac"
        "pdf" -> "application/pdf"
        else -> "application/octet-stream"
    }
}

private fun formatDate(epochMs: Long): String =
    SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date(epochMs))

@Composable
private fun ActiveDownloadsBanner(
    count: Int,
    onStopAll: () -> Unit,
) {
    val noun = if (count == 1) "download" else "downloads"
    LiquidGlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(20.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MovraSpinner(
                color = MaterialTheme.colorScheme.tertiary,
                size = 18.dp,
                strokeWidth = 2.dp,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = "$count active $noun",
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFeatureSettings = "tnum",
                ),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            TextButton(
                onClick = onStopAll,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error,
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .widthIn(min = 48.dp),
            ) {
                Text(
                    text = "Stop all",
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                )
            }
        }
    }
}
