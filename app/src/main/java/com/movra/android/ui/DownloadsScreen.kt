package com.movra.android.ui

import android.content.Context
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.movra.android.data.DownloadHistoryStore
import com.movra.android.domain.DownloadRecord
import com.movra.android.domain.DownloadState
import com.movra.android.domain.DownloadStatus
import com.movra.android.domain.MediaMapper
import com.movra.android.domain.MediaZipExporter
import com.movra.android.domain.ZipExportMeta
import com.movra.android.domain.ZipExportState
import com.movra.android.ui.components.MovraEmptyState
import com.movra.android.ui.components.MovraIcon
import com.movra.android.ui.components.MovraSpinner
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val XDlBackground = Color(0xFF000000)
private val XDlSurface = Color(0xFF16181C)
private val XDlWell = Color(0xFF202327)
private val XDlDivider = Color(0xFF2F3336)
private val XDlTextPrimary = Color(0xFFE7E9EA)
private val XDlTextSecondary = Color(0xFF71767B)
private val XDlBlue = Color(0xFF1D9BF0)
private val XDlGreen = Color(0xFF00BA7C)
private val XDlRed = Color(0xFFF4212E)
private val DownloadsCardShape = RoundedCornerShape(16.dp)
private val DownloadsDialogShape = RoundedCornerShape(16.dp)

@Composable
fun DownloadsScreen(
    store: DownloadHistoryStore,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit = {},
    activeDownloadCount: Int = 0,
    activeDownloads: List<DownloadState> = emptyList(),
    activeZipExports: List<Pair<ZipExportMeta?, ZipExportState>> = emptyList(),
    onCancelDownload: (Int) -> Unit = {},
    onCancelZipExport: (Long) -> Unit = {},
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
        activeDownloads = activeDownloads,
        activeZipExports = activeZipExports,
        onCancelDownload = onCancelDownload,
        onCancelZipExport = onCancelZipExport,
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
    activeDownloads: List<DownloadState> = emptyList(),
    activeZipExports: List<Pair<ZipExportMeta?, ZipExportState>> = emptyList(),
    onCancelDownload: (Int) -> Unit = {},
    onCancelZipExport: (Long) -> Unit = {},
    onCancelAllDownloads: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var showClearConfirm by remember { mutableStateOf(false) }

    if (showClearConfirm) {
        Dialog(onDismissRequest = { showClearConfirm = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(DownloadsDialogShape)
                    .background(XDlSurface)
                    .border(
                        width = 1.dp,
                        color = XDlDivider,
                        shape = DownloadsDialogShape,
                    )
                    .padding(start = 24.dp, end = 24.dp, top = 22.dp, bottom = 12.dp),
            ) {
                Text(
                    text = "Clear download history?",
                    style = MaterialTheme.typography.titleMedium,
                    color = XDlTextPrimary,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "This removes the list of saved files only. Files you already downloaded stay in Gallery and Downloads.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = XDlTextSecondary,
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
                            contentColor = XDlTextSecondary,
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
                            contentColor = XDlRed,
                        ),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Clear history", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(XDlBackground),
    ) {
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
                thickness = 0.5.dp,
                color = XDlDivider,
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
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp),
                    ) {
                        if (activeZipExports.isNotEmpty() || activeDownloads.isNotEmpty()) {
                            item(key = "active-progress-card") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp)
                                        .clip(DownloadsCardShape)
                                        .background(XDlSurface)
                                        .border(
                                            width = 0.5.dp,
                                            color = XDlDivider,
                                            shape = DownloadsCardShape,
                                        ),
                                ) {
                                    activeZipExports.forEachIndexed { index, (meta, state) ->
                                        ActiveZipProgressRow(
                                            meta = meta,
                                            state = state,
                                            isLast = index == activeZipExports.lastIndex && activeDownloads.isEmpty(),
                                            onStop = { meta?.chatId?.let(onCancelZipExport) },
                                        )
                                    }
                                    activeDownloads.forEachIndexed { index, state ->
                                        ActiveDownloadProgressRow(
                                            state = state,
                                            isLast = index == activeDownloads.lastIndex,
                                            onStop = { onCancelDownload(state.fileId) },
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                            }
                        } else if (activeDownloadCount > 0) {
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
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp)
                                        .clip(DownloadsCardShape)
                                        .background(XDlSurface)
                                        .border(
                                            width = 0.5.dp,
                                            color = XDlDivider,
                                            shape = DownloadsCardShape,
                                        ),
                                ) {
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
            .heightIn(min = 56.dp)
            .padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.size(48.dp),
        ) {
            MovraIcon(
                icon = MovraIcon.Back,
                contentDescription = "Back",
                tint = XDlTextPrimary,
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Downloads",
                style = MaterialTheme.typography.titleLarge,
                color = XDlTextPrimary,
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
                    color = XDlTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (count > 0) {
            IconButton(
                onClick = onClearHistory,
                modifier = Modifier.size(48.dp),
            ) {
                MovraIcon(
                    icon = MovraIcon.Delete,
                    contentDescription = "Clear download history",
                    tint = XDlTextSecondary,
                    size = 20.dp,
                )
            }
        }
        IconButton(
            onClick = onOpenSettings,
            modifier = Modifier.size(48.dp),
        ) {
            MovraIcon(
                icon = MovraIcon.Settings,
                contentDescription = "Settings",
                tint = XDlTextSecondary,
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
                    .clip(RoundedCornerShape(10.dp))
                    .background(style.containerColor)
                    .border(
                        width = 0.5.dp,
                        color = style.borderColor,
                        shape = RoundedCornerShape(10.dp),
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
                    color = XDlTextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${MediaMapper.formatBytes(record.sizeBytes)} · Finished ${formatDate(record.finishedAtEpochMs)}",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFeatureSettings = "tnum",
                    ),
                    color = XDlTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            MovraIcon(
                icon = MovraIcon.ChevronRight,
                contentDescription = null,
                size = 20.dp,
                tint = XDlTextSecondary,
            )
        }
        if (!isLast) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 72.dp, end = 16.dp),
                thickness = 0.5.dp,
                color = XDlDivider,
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
            containerColor = XDlWell,
            borderColor = XDlDivider,
            iconTint = XDlBlue,
        )
        "mp4", "mov", "webm", "mkv", "avi", "3gp" -> FileIconStyle(
            icon = MovraIcon.Video,
            containerColor = XDlWell,
            borderColor = XDlDivider,
            iconTint = XDlTextPrimary,
        )
        "ogg", "mp3", "m4a", "wav", "flac", "aac", "opus" -> FileIconStyle(
            icon = MovraIcon.Music,
            containerColor = XDlWell,
            borderColor = XDlDivider,
            iconTint = XDlGreen,
        )
        else -> FileIconStyle(
            icon = MovraIcon.File,
            containerColor = XDlWell,
            borderColor = XDlDivider,
            iconTint = XDlTextSecondary,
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
        "zip" -> "application/zip"
        else -> "application/octet-stream"
    }
}

private fun formatDate(epochMs: Long): String =
    SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date(epochMs))

private fun formatClockTime(epochMs: Long): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(epochMs))

@Composable
private fun ActiveZipProgressRow(
    meta: ZipExportMeta?,
    state: ZipExportState,
    isLast: Boolean,
    onStop: () -> Unit,
) {
    val chatLabel = meta?.chatTitle?.takeIf { it.isNotBlank() } ?: "Chat"
    val startedText = meta?.startedAtEpochMs?.takeIf { it > 0L }?.let { "Started ${formatClockTime(it)}" }
    val title = when (state) {
        is ZipExportState.Scanning -> "ZIP · $chatLabel (${MediaZipExporter.filterLabel(state.filter)})"
        is ZipExportState.Running -> "ZIP · $chatLabel (${MediaZipExporter.filterLabel(state.filter)})"
        else -> "ZIP · $chatLabel"
    }
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = XDlTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (state is ZipExportState.Running) {
                        val percent = (state.overallProgress * 100f).toInt().coerceIn(0, 100)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "$percent%",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = XDlBlue,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                val detail = when (state) {
                    is ZipExportState.Scanning -> "Scanning files…"
                    is ZipExportState.Running -> {
                        val fileBytes = when {
                            state.fileTotalBytes > 0L ->
                                "${MediaMapper.formatBytes(state.fileDownloadedBytes)} / ${MediaMapper.formatBytes(state.fileTotalBytes)}"
                            state.fileDownloadedBytes > 0L -> MediaMapper.formatBytes(state.fileDownloadedBytes)
                            else -> null
                        }
                        listOfNotNull(
                            "${state.done} / ${state.total}",
                            state.currentFileName.takeIf { it.isNotBlank() },
                            fileBytes,
                        ).joinToString(" · ")
                    }
                    else -> ""
                }
                if (detail.isNotBlank()) {
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = XDlTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (startedText != null) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = startedText,
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = XDlTextSecondary,
                        maxLines = 1,
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                if (state is ZipExportState.Running) {
                    LinearProgressIndicator(
                        progress = { state.overallProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = XDlBlue,
                        trackColor = XDlDivider,
                        strokeCap = StrokeCap.Round,
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = XDlBlue,
                        trackColor = XDlDivider,
                        strokeCap = StrokeCap.Round,
                    )
                }
            }
            TextButton(
                onClick = onStop,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(
                    text = "Stop",
                    style = MaterialTheme.typography.labelLarge,
                    color = XDlRed,
                )
            }
        }
        if (!isLast) {
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 16.dp),
                thickness = 0.5.dp,
                color = XDlDivider,
            )
        }
    }
}

@Composable
private fun ActiveDownloadProgressRow(
    state: DownloadState,
    isLast: Boolean,
    onStop: () -> Unit,
) {
    val progress = if (state.totalBytes > 0L) {
        (state.downloadedBytes.toFloat() / state.totalBytes).coerceIn(0f, 1f)
    } else {
        0f
    }
    val percent = (progress * 100f).toInt().coerceIn(0, 100)
    val startedText = state.startedAtEpochMs.takeIf { it > 0L }?.let { "Started ${formatClockTime(it)}" }
    val statusText = when {
        state.status == DownloadStatus.QUEUED -> "Queued"
        state.totalBytes > 0L ->
            "${MediaMapper.formatBytes(state.downloadedBytes)} / ${MediaMapper.formatBytes(state.totalBytes)}"
        state.downloadedBytes > 0L -> MediaMapper.formatBytes(state.downloadedBytes)
        else -> "Downloading…"
    }
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = state.displayName.ifBlank { "File #${state.fileId}" },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = XDlTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (state.totalBytes > 0L) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "$percent%",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = XDlBlue,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = XDlTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (startedText != null) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = startedText,
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = XDlTextSecondary,
                        maxLines = 1,
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                if (state.totalBytes > 0L) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = XDlBlue,
                        trackColor = XDlDivider,
                        strokeCap = StrokeCap.Round,
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = XDlBlue,
                        trackColor = XDlDivider,
                        strokeCap = StrokeCap.Round,
                    )
                }
            }
            TextButton(
                onClick = onStop,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(
                    text = "Stop",
                    style = MaterialTheme.typography.labelLarge,
                    color = XDlRed,
                )
            }
        }
        if (!isLast) {
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 16.dp),
                thickness = 0.5.dp,
                color = XDlDivider,
            )
        }
    }
}

@Composable
private fun ActiveDownloadsBanner(
    count: Int,
    onStopAll: () -> Unit,
) {
    val noun = if (count == 1) "download" else "downloads"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(DownloadsCardShape)
            .background(XDlSurface)
            .border(
                width = 1.dp,
                color = XDlDivider,
                shape = DownloadsCardShape,
            )
            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MovraSpinner(
            color = XDlBlue,
            size = 18.dp,
            strokeWidth = 2.dp,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = "$count active $noun",
            style = MaterialTheme.typography.titleSmall.copy(
                fontFeatureSettings = "tnum",
            ),
            color = XDlTextPrimary,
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
                contentColor = XDlRed,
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
