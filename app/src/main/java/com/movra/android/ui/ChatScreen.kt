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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.movra.android.domain.ChatViewModel
import com.movra.android.domain.MediaFilter
import com.movra.android.domain.matchesFilter
import com.movra.android.ui.components.LiquidGlassBackdrop
import com.movra.android.ui.components.LiquidGlassOrb
import com.movra.android.ui.components.LiquidGlassPill
import com.movra.android.ui.components.LiquidGlassSurface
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

    var didInitialScroll by remember(viewModel.chatId) { mutableStateOf(false) }
    var prevSize by remember(viewModel.chatId) { mutableStateOf(0) }
    var prevFirstId by remember(viewModel.chatId) { mutableStateOf<Long?>(null) }
    LaunchedEffect(visibleMessages) {
        if (visibleMessages.isEmpty()) return@LaunchedEffect
        val firstId = visibleMessages.first().id
        when {
            !didInitialScroll -> {
                listState.scrollToItem(visibleMessages.lastIndex)
                didInitialScroll = true
            }
            prevFirstId != null && firstId != prevFirstId && visibleMessages.size > prevSize -> {
                // Older messages were prepended: keep the same anchor item in view.
                val added = visibleMessages.size - prevSize
                listState.scrollToItem(
                    listState.firstVisibleItemIndex + added,
                    listState.firstVisibleItemScrollOffset
                )
            }
            !listState.canScrollForward -> {
                // Already at the bottom: follow new arrivals.
                listState.scrollToItem(visibleMessages.lastIndex)
            }
        }
        prevSize = visibleMessages.size
        prevFirstId = firstId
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

    LiquidGlassBackdrop(
        modifier = modifier.fillMaxSize()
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
    val colors = MaterialTheme.colorScheme
    val capsuleTint by animateColorAsState(
        targetValue = if (elevated) {
            Color(0xFF231319).copy(alpha = 0.78f)
        } else {
            Color(0xFF18181E).copy(alpha = 0.60f)
        },
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "chatTopBarCapsuleTint",
    )
    val borderAlpha by animateFloatAsState(
        targetValue = if (elevated) 0.30f else 0.22f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "chatTopBarBorderAlpha",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        LiquidGlassOrb(
            onClick = onBack,
            contentDescription = "Back",
            size = 48.dp,
            tintColor = capsuleTint,
            borderAlpha = borderAlpha,
        ) {
            MovraIcon(
                icon = MovraIcon.Back,
                contentDescription = null,
                tint = colors.onBackground,
            )
        }
        LiquidGlassSurface(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp),
            shape = CircleShape,
            tintColor = capsuleTint,
            highlightAlpha = if (elevated) 0.22f else 0.16f,
            borderAlpha = borderAlpha,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = title.ifBlank { "Chat" },
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (hideTextMessages) {
                    LiquidGlassPill(
                        selected = true,
                        modifier = Modifier.heightIn(min = 24.dp),
                    ) {
                        Text(
                            text = "Media only",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onTertiaryContainer,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaFilterStrip(
    selected: MediaFilter,
    onSelect: (MediaFilter) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(MediaFilter.entries, key = { it.name }) { filter ->
            val isSelected = filter == selected
            val labelColor by animateColorAsState(
                targetValue = if (isSelected) colors.onTertiaryContainer else colors.onSurfaceVariant,
                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                label = "filterPillText",
            )
            LiquidGlassPill(
                selected = isSelected,
                onClick = { onSelect(filter) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .widthIn(min = 56.dp),
            ) {
                Text(
                    text = filter.label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    color = labelColor,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }
    }
}

@Composable
private fun ScrollToBottomDisc(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LiquidGlassOrb(
        onClick = onClick,
        contentDescription = "Scroll to bottom",
        size = 48.dp,
        tintColor = Color(0xFF1C1C23).copy(alpha = 0.86f),
        modifier = modifier,
    ) {
        MovraIcon(
            icon = MovraIcon.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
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
    val plateShape = RoundedCornerShape(18.dp)
    val plateTint = Color(0xFF18181E).copy(alpha = 0.56f)
    val plateRim = Color.White.copy(alpha = 0.12f)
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
                        .background(plateTint)
                        .border(0.75.dp, plateRim, plateShape),
                )
                Spacer(modifier = Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.66f)
                        .height(10.dp)
                        .clip(CircleShape)
                        .background(plateTint),
                )
            }
        }
    }
}

private const val LOAD_OLDER_THRESHOLD = 5
