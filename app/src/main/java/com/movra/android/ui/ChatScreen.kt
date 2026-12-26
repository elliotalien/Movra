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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.movra.android.domain.ChatViewModel
import com.movra.android.domain.MediaFilter
import com.movra.android.domain.matchesFilter
import com.movra.android.ui.components.MediaMessage
import com.movra.android.ui.components.MovraEmptyState
import com.movra.android.ui.components.MovraErrorBanner
import com.movra.android.ui.components.MovraIcon
import kotlinx.coroutines.launch

@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    title: String = "",
    onBack: () -> Unit,
    hideTextMessages: Boolean = false,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }
    val messages by viewModel.messages.collectAsState()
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
            )

            if (messages.isNotEmpty()) {
                MediaFilterStrip(
                    selected = selectedFilter,
                    onSelect = { selectedFilter = it },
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
            Text(
                text = title.ifBlank { "Chat" },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = XTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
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
                    Text(
                        text = filter.label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = labelColor,
                        maxLines = 1,
                    )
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

private const val LOAD_OLDER_THRESHOLD = 5
