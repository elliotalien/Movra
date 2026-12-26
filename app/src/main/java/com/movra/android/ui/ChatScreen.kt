package com.movra.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.movra.android.domain.ChatMediaCounts
import com.movra.android.domain.ChatViewModel
import com.movra.android.domain.MediaFilter
import com.movra.android.domain.MediaMapper
import com.movra.android.domain.MediaStoreSaver
import com.movra.android.domain.MediaZipExporter
import com.movra.android.domain.ZipExportState
import com.movra.android.domain.matchesFilter
import com.movra.android.ui.components.MediaMessage
import com.movra.android.ui.components.MovraEmptyState
import com.movra.android.ui.components.MovraErrorBanner
import com.movra.android.ui.components.MovraIcon
import com.movra.android.ui.components.MovraSpinner
import kotlinx.coroutines.launch
import java.io.File
import java.text.NumberFormat

@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    title: String = "",
    onBack: () -> Unit,
    hideTextMessages: Boolean = false,
    zipState: ZipExportState = ZipExportState.Idle,
    onStartZipExport: (MediaFilter, File, MediaStoreSaver) -> Unit = { _, _, _ -> },
    onCancelZipExport: () -> Unit = {},
    onDismissZipState: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }
    val messages by viewModel.messages.collectAsState()
    val mediaCounts by viewModel.mediaCounts.collectAsState()
    val context = LocalContext.current
    val mediaSaver = remember(context) { MediaStoreSaver.create(context) }
    var selectedFilter by remember(viewModel.chatId) { mutableStateOf(MediaFilter.ALL) }
    val visibleMessages = remember(messages, hideTextMessages, selectedFilter) {
        messages
            .filter { it.matchesFilter(selectedFilter) }
            .let { list ->
                if (hideTextMessages || selectedFilter != MediaFilter.ALL) {
                    list.filter { it.media != null }
                        .let { mediaOnly ->
                            if (hideTextMessages) mediaOnly.map { it.copy(text = null) } else mediaOnly
                        }
                } else {
                    list
                }
            }
    }
    val error by viewModel.error.collectAsState()
    val listState = rememberLazyListState()

    var didInitialScroll by remember(viewModel.chatId, selectedFilter) { mutableStateOf(false) }
    var prevFirstId by remember(viewModel.chatId, selectedFilter) { mutableStateOf<Long?>(null) }
    var prevLastId by remember(viewModel.chatId, selectedFilter) { mutableStateOf<Long?>(null) }
    LaunchedEffect(visibleMessages) {
        if (visibleMessages.isEmpty()) return@LaunchedEffect
        val firstId = visibleMessages.first().id
        val lastId = visibleMessages.last().id
        val anchorKey = listState.layoutInfo.visibleItemsInfo.firstOrNull()?.key as? Long
        val anchorOffset = listState.firstVisibleItemScrollOffset
        val lastFirstId = prevFirstId
        val lastLastId = prevLastId
        when {
            !didInitialScroll -> {
                listState.scrollToItem(visibleMessages.lastIndex)
                didInitialScroll = true
            }
            lastFirstId != null && firstId < lastFirstId -> {
                // Older messages were prepended: lock onto the exact anchor message
                // by ID so scrolling up never jumps back (even when albums regroup).
                val anchorIndex = if (anchorKey != null) {
                    visibleMessages.indexOfFirst { it.id == anchorKey }
                } else {
                    -1
                }
                if (anchorIndex >= 0) {
                    listState.scrollToItem(anchorIndex, anchorOffset)
                }
            }
            lastLastId != null && lastId > lastLastId &&
                !listState.canScrollForward && !listState.isScrollInProgress -> {
                // Follow only genuinely new messages when already resting at bottom.
                listState.scrollToItem(visibleMessages.lastIndex)
            }
        }
        prevFirstId = firstId
        prevLastId = lastId
    }

    // Prefetch older history while a few messages are still above the fold.
    // Keyed on the count too: if a page was short and the list is still near
    // the top, the next page is requested instead of stalling.
    val nearTop by remember {
        derivedStateOf { listState.firstVisibleItemIndex <= LOAD_OLDER_THRESHOLD }
    }
    LaunchedEffect(nearTop, messages.size) {
        if (nearTop && messages.isNotEmpty()) viewModel.loadOlder()
    }
    val topBarElevated by remember {
        derivedStateOf { listState.canScrollBackward }
    }
    val showScrollToBottom by remember {
        derivedStateOf { listState.canScrollForward }
    }
    val coroutineScope = rememberCoroutineScope()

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
        ) {
            ChatTopBar(
                title = title,
                onBack = onBack,
                hideTextMessages = hideTextMessages,
                elevated = topBarElevated,
                mediaCounts = mediaCounts,
            )

            if (messages.isNotEmpty()) {
                MediaFilterStrip(
                    selected = selectedFilter,
                    onSelect = { selectedFilter = it },
                    mediaCounts = mediaCounts,
                )
                ZipExportBar(
                    selectedFilter = selectedFilter,
                    mediaCount = mediaCounts?.countFor(selectedFilter),
                    zipState = zipState,
                    onStart = {
                        onStartZipExport(
                            selectedFilter,
                            File(context.cacheDir, "zip_export"),
                            mediaSaver,
                        )
                    },
                    onStop = onCancelZipExport,
                    onDismiss = onDismissZipState,
                )
            }

            if (error != null && messages.isNotEmpty()) {
                MovraErrorBanner(
                    message = error.orEmpty(),
                    onRetry = { viewModel.reload() },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                when {
                    messages.isEmpty() && error != null -> {
                        MovraEmptyState(
                            icon = MovraIcon.Alert,
                            title = "Couldn't load messages",
                            body = error.orEmpty(),
                            actionLabel = "Try again",
                            onAction = { viewModel.reload() },
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                    messages.isEmpty() -> ChatSkeleton()
                    visibleMessages.isEmpty() -> {
                        if (selectedFilter != MediaFilter.ALL) {
                            MovraEmptyState(
                                icon = MovraIcon.File,
                                title = "No ${selectedFilter.label.lowercase()} in this chat",
                                body = "Try another filter or view all messages in this chat.",
                                actionLabel = "Show all",
                                onAction = { selectedFilter = MediaFilter.ALL },
                                modifier = Modifier.align(Alignment.Center),
                            )
                        } else {
                            MovraEmptyState(
                                icon = MovraIcon.File,
                                title = "No media in this chat",
                                body = "Text messages are hidden. Turn off Hide text messages in Settings to see them.",
                                modifier = Modifier.align(Alignment.Center),
                            )
                        }
                    }
                    else -> {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(24.dp),
                        ) {
                            items(visibleMessages, key = { it.id }) { message ->
                                MediaMessage(
                                    message = message,
                                    thumbnailLoader = viewModel.thumbnailLoader,
                                    downloadManager = viewModel.downloadManager,
                                    chatId = viewModel.chatId
                                )
                            }
                        }
                        androidx.compose.animation.AnimatedVisibility(
                            visible = showScrollToBottom,
                            enter = fadeIn(animationSpec = tween(180)) + scaleIn(initialScale = 0.88f, animationSpec = tween(180)),
                            exit = fadeOut(animationSpec = tween(150)) + scaleOut(targetScale = 0.88f, animationSpec = tween(150)),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 16.dp, bottom = 16.dp),
                        ) {
                            ScrollToBottomDisc(
                                onClick = {
                                    if (visibleMessages.isNotEmpty()) {
                                        coroutineScope.launch {
                                            listState.animateScrollToItem(visibleMessages.lastIndex)
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ChatTopBar(
    title: String,
    onBack: () -> Unit,
    hideTextMessages: Boolean = false,
    elevated: Boolean = false,
    mediaCounts: ChatMediaCounts? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(XBackground)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = "Back",
                        onClick = onBack,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                MovraIcon(
                    icon = MovraIcon.Back,
                    contentDescription = "Back",
                    tint = XTextPrimary,
                    size = 22.dp,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title.ifBlank { "Chat" },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = XTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (mediaCounts != null) {
                    val total = mediaCounts.total
                    val subtitle = when (total) {
                        0 -> "No media files"
                        1 -> "1 media file"
                        else -> "${formatCount(total)} media files"
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.sp,
                            fontFeatureSettings = "tnum",
                        ),
                        color = XTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (hideTextMessages) {
                Box(
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .heightIn(min = 24.dp)
                        .clip(CircleShape)
                        .background(XFill)
                        .border(0.5.dp, XDivider, CircleShape)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Media only",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = XTextPrimary,
                        maxLines = 1,
                    )
                }
            }
        }
        HorizontalDivider(
            thickness = 0.5.dp,
            color = XDivider,
        )
    }
}

@Composable
private fun MediaFilterStrip(
    selected: MediaFilter,
    onSelect: (MediaFilter) -> Unit,
    mediaCounts: ChatMediaCounts? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(XBackground),
    ) {
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(MediaFilter.entries, key = { it.name }) { filter ->
                val isSelected = filter == selected
                val labelColor by animateColorAsState(
                    targetValue = if (isSelected) XTextPrimary else XTextSecondary,
                    animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
                    label = "filterTabText",
                )
                val indicatorAlpha by animateFloatAsState(
                    targetValue = if (isSelected) 1f else 0f,
                    animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
                    label = "filterTabIndicator",
                )
                val count = if (filter != MediaFilter.ALL) mediaCounts?.countFor(filter) else null
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .widthIn(min = 56.dp)
                        .clickable(
                            role = Role.Tab,
                            onClick = { onSelect(filter) },
                        )
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = filter.label,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = labelColor,
                            maxLines = 1,
                        )
                        if (count != null) {
                            Text(
                                text = formatCount(count),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFeatureSettings = "tnum",
                                ),
                                color = XTextSecondary,
                                maxLines = 1,
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .width(40.dp)
                            .height(3.dp)
                            .graphicsLayer { alpha = indicatorAlpha }
                            .clip(CircleShape)
                            .background(XBlue),
                    )
                }
            }
        }
        HorizontalDivider(
            thickness = 0.5.dp,
            color = XDivider,
        )
    }
}

private fun formatCount(count: Int): String = NumberFormat.getIntegerInstance().format(count)

@Composable
private fun ZipExportBar(
    selectedFilter: MediaFilter,
    mediaCount: Int?,
    zipState: ZipExportState,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onDismiss: () -> Unit,
) {
    val activeCount = mediaCount ?: 0
    val showIdle = zipState is ZipExportState.Idle || zipState is ZipExportState.Cancelled
    if (showIdle && mediaCount != null && activeCount == 0) return

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(XSurface),
    ) {
        when (zipState) {
            is ZipExportState.Idle, is ZipExportState.Cancelled -> {
                val noun = MediaZipExporter.filterLabel(selectedFilter)
                val label = if (activeCount > 0) {
                    "Download ${formatCount(activeCount)} $noun as ZIP"
                } else {
                    "Download all $noun as ZIP"
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable(role = Role.Button, onClick = onStart)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MovraIcon(
                        icon = MovraIcon.Download,
                        contentDescription = null,
                        size = 18.dp,
                        tint = XBlue,
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFeatureSettings = "tnum",
                        ),
                        fontWeight = FontWeight.SemiBold,
                        color = XTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "ZIP",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = XBlue,
                    )
                }
            }
            is ZipExportState.Scanning -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MovraSpinner(size = 18.dp, color = XBlue)
                    Text(
                        text = "Scanning ${MediaZipExporter.filterLabel(zipState.filter)}…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = XTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = onStop,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = "Stop",
                            style = MaterialTheme.typography.labelLarge,
                            color = XRed,
                        )
                    }
                }
            }
            is ZipExportState.Running -> {
                val progress = zipState.overallProgress
                val percent = (progress * 100f).toInt().coerceIn(0, 100)
                val fileBytesLabel = when {
                    zipState.fileTotalBytes > 0L ->
                        "${MediaMapper.formatBytes(zipState.fileDownloadedBytes)} / ${MediaMapper.formatBytes(zipState.fileTotalBytes)}"
                    zipState.fileDownloadedBytes > 0L ->
                        MediaMapper.formatBytes(zipState.fileDownloadedBytes)
                    else -> null
                }
                val detailLine = listOfNotNull(
                    zipState.currentFileName.takeIf { it.isNotBlank() },
                    fileBytesLabel,
                ).joinToString(" · ")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 64.dp)
                        .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Zipping ${MediaZipExporter.filterLabel(zipState.filter)} · " +
                                    "${formatCount(zipState.done)} / ${formatCount(zipState.total)}",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFeatureSettings = "tnum",
                                ),
                                fontWeight = FontWeight.SemiBold,
                                color = XTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "$percent%",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFeatureSettings = "tnum",
                                ),
                                fontWeight = FontWeight.Bold,
                                color = XBlue,
                            )
                        }
                        if (detailLine.isNotBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = detailLine,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFeatureSettings = "tnum",
                                ),
                                color = XTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp)),
                            color = XBlue,
                            trackColor = XDivider,
                            strokeCap = StrokeCap.Round,
                        )
                    }
                    TextButton(
                        onClick = onStop,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = "Stop",
                            style = MaterialTheme.typography.labelLarge,
                            color = XRed,
                        )
                    }
                }
            }
            is ZipExportState.Completed -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MovraIcon(
                        icon = MovraIcon.Check,
                        contentDescription = null,
                        size = 18.dp,
                        tint = XGreen,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Saved ${zipState.fileName}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = XTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${formatCount(zipState.savedCount)} files in Download/MOVRA",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFeatureSettings = "tnum",
                            ),
                            color = XTextSecondary,
                            maxLines = 1,
                        )
                    }
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = "Done",
                            style = MaterialTheme.typography.labelLarge,
                            color = XBlue,
                        )
                    }
                }
            }
            is ZipExportState.Failed -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MovraIcon(
                        icon = MovraIcon.Alert,
                        contentDescription = null,
                        size = 18.dp,
                        tint = XRed,
                    )
                    Text(
                        text = zipState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = XRed,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = "Close",
                            style = MaterialTheme.typography.labelLarge,
                            color = XTextSecondary,
                        )
                    }
                }
            }
        }
        HorizontalDivider(
            thickness = 0.5.dp,
            color = XDivider,
        )
    }
}

@Composable
private fun ScrollToBottomDisc(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(XSurface)
            .border(1.dp, XDivider, CircleShape)
            .clickable(
                role = Role.Button,
                onClickLabel = "Scroll to bottom",
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        MovraIcon(
            icon = MovraIcon.ChevronRight,
            contentDescription = "Scroll to bottom",
            tint = XTextPrimary,
            size = 20.dp,
            modifier = Modifier.rotate(90f),
        )
    }
}

@Composable
private fun ChatSkeleton() {
    val transition = rememberInfiniteTransition(label = "chatSkeletonPulse")
    val alpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "chatSkeletonAlpha",
    )
    val plateShape = RoundedCornerShape(16.dp)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        repeat(2) { index ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { this.alpha = alpha },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(if (index == 0) 0.86f else 0.7f)
                        .aspectRatio(4f / 3f)
                        .clip(plateShape)
                        .background(XSurface)
                        .border(0.5.dp, XDivider, plateShape),
                )
                Spacer(modifier = Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.66f)
                        .height(10.dp)
                        .clip(CircleShape)
                        .background(XSurface),
                )
            }
        }
    }
}

private val XBackground = Color(0xFF000000)
private val XSurface = Color(0xFF16181C)
private val XFill = Color(0xFF202327)
private val XDivider = Color(0xFF2F3336)
private val XTextPrimary = Color(0xFFE7E9EA)
private val XTextSecondary = Color(0xFF71767B)
private val XBlue = Color(0xFF1D9BF0)
private val XGreen = Color(0xFF00BA7C)
private val XRed = Color(0xFFF4212E)

private const val LOAD_OLDER_THRESHOLD = 5
