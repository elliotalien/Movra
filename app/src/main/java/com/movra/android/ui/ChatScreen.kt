package com.movra.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.movra.android.domain.ChatViewModel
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
    val visibleMessages = remember(messages, hideTextMessages) {
        if (hideTextMessages) {
            messages
                .filter { it.media != null }
                .map { it.copy(text = null) }
        } else {
            messages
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

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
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
                        MovraEmptyState(
                            icon = MovraIcon.File,
                            title = "No media in this chat",
                            body = "Text messages are hidden. Turn off Hide text messages in Settings to see them.",
                            modifier = Modifier.align(Alignment.Center),
                        )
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
                        AnimatedVisibility(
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
    val barContainerColor by animateColorAsState(
        targetValue = if (elevated) colors.surface else colors.background,
        animationSpec = tween(durationMillis = 180),
        label = "chatTopBarColor",
    )
    val dividerColor by animateColorAsState(
        targetValue = if (elevated) colors.outlineVariant else colors.outlineVariant.copy(alpha = 0.45f),
        animationSpec = tween(durationMillis = 180),
        label = "chatTopBarDivider",
    )

    Column(
        modifier = Modifier
            .background(barContainerColor)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(start = 4.dp, end = 16.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(48.dp),
            ) {
                MovraIcon(
                    icon = MovraIcon.Back,
                    contentDescription = "Back",
                    tint = colors.onBackground,
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = title.ifBlank { "Chat" },
                style = MaterialTheme.typography.titleLarge,
                color = colors.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (hideTextMessages) {
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = CircleShape,
                    color = colors.surfaceVariant,
                    contentColor = colors.onSurfaceVariant,
                    border = BorderStroke(Dp.Hairline, colors.outlineVariant),
                ) {
                    Text(
                        text = "Media only",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    )
                }
            }
        }
        HorizontalDivider(
            thickness = Dp.Hairline,
            color = dividerColor,
        )
    }
}

@Composable
private fun ScrollToBottomDisc(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = colors.surface,
        contentColor = colors.onSurface,
        border = BorderStroke(Dp.Hairline, colors.outlineVariant),
        modifier = modifier
            .size(48.dp)
            .semantics { contentDescription = "Scroll to bottom" },
    ) {
        Box(contentAlignment = Alignment.Center) {
            MovraIcon(
                icon = MovraIcon.ChevronRight,
                contentDescription = null,
                tint = colors.onSurface,
                size = 20.dp,
                modifier = Modifier.rotate(90f),
            )
        }
    }
}

@Composable
private fun ChatSkeleton() {
    val transition = rememberInfiniteTransition(label = "chatSkeletonPulse")
    val alpha by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "chatSkeletonAlpha",
    )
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
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                )
                Spacer(modifier = Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.66f)
                        .height(10.dp)
                        .clip(MaterialTheme.shapes.extraSmall)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f)),
                )
            }
        }
    }
}

private const val LOAD_OLDER_THRESHOLD = 5
