package com.movra.android.ui

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.imageLoader
import com.movra.android.domain.ChatListItem
import com.movra.android.domain.ChatListViewModel
import com.movra.android.domain.TdImage
import com.movra.android.ui.components.LiquidGlassBackdrop
import com.movra.android.ui.components.LiquidGlassOrb
import com.movra.android.ui.components.LiquidGlassPill
import com.movra.android.ui.components.LiquidGlassSurface
import com.movra.android.ui.components.MovraEmptyState
import com.movra.android.ui.components.MovraErrorBanner
import com.movra.android.ui.components.MovraFloatingButton
import com.movra.android.ui.components.MovraIcon
import com.movra.android.ui.components.MovraWordmark
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun ChatListScreen(
    viewModel: ChatListViewModel,
    onChatSelected: (Long) -> Unit,
    onOpenDownloads: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val chats by viewModel.chats.collectAsState()
    val archivedChats by viewModel.archivedChats.collectAsState()
    val error by viewModel.error.collectAsState()
    val loadingMore by viewModel.loadingMore.collectAsState()

    ChatListContent(
        chats = chats,
        archivedChats = archivedChats,
        error = error,
        loadingMore = loadingMore,
        onChatSelected = onChatSelected,
        onOpenDownloads = onOpenDownloads,
        onOpenSettings = onOpenSettings,
        onRetry = { viewModel.load() },
        onLoadMore = { viewModel.loadMore() },
        modifier = modifier,
    )
}

@Composable
internal fun ChatListContent(
    chats: List<ChatListItem>,
    archivedChats: List<ChatListItem> = emptyList(),
    error: String?,
    onChatSelected: (Long) -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onRetry: () -> Unit,
    loadingMore: Boolean = false,
    onLoadMore: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    var showArchived by remember { mutableStateOf(false) }
    var archiveRevealed by remember { mutableStateOf(false) }
    var archivePullPx by remember { mutableFloatStateOf(0f) }
    var archivePullStartedAt by remember { mutableLongStateOf(0L) }
    var archiveHoldReady by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    BackHandler(enabled = showArchived) { showArchived = false }
    LaunchedEffect(archivedChats.isEmpty()) {
        if (archivedChats.isEmpty()) {
            archiveRevealed = false
            if (showArchived) showArchived = false
        }
    }
    val visibleChats = if (showArchived) archivedChats else chats
    // Telegram-style hidden archive: pull down at the top to show the
    // "Swipe for Archive" hint, hold/release armed to slide in the row.
    val density = LocalDensity.current
    val archivePullMaxPx = remember(density) { with(density) { 96.dp.toPx() } }
    val archiveArmPx = archivePullMaxPx * 0.85f
    val archiveRowHeight = 76.dp
    val archiveRowHeightPx = remember(density) { with(density) { archiveRowHeight.toPx() } }
    val archiveHintHeight = 60.dp
    val archiveHintHeightPx = remember(density) { with(density) { archiveHintHeight.toPx() } }
    val archivePullEnabled = !showArchived && archivedChats.isNotEmpty()

    fun resetArchivePull() {
        archivePullPx = 0f
        archivePullStartedAt = 0L
        archiveHoldReady = false
    }
    val finishArchivePull: () -> Unit = {
        if (archivePullEnabled && archivePullPx >= archiveArmPx && archivePullStartedAt != 0L &&
            SystemClock.uptimeMillis() - archivePullStartedAt >= MIN_ARCHIVE_PULL_MS
        ) {
            archiveRevealed = true
        }
        resetArchivePull()
    }
    val currentFinishArchivePull = rememberUpdatedState(finishArchivePull)

    LaunchedEffect(archivePullPx, archivePullEnabled, archivePullStartedAt, archiveArmPx) {
        if (!archivePullEnabled || archivePullPx < archiveArmPx || archivePullStartedAt == 0L) {
            archiveHoldReady = false
            return@LaunchedEffect
        }
        val remaining = MIN_ARCHIVE_PULL_MS - (SystemClock.uptimeMillis() - archivePullStartedAt)
        if (remaining > 0L) delay(remaining)
        if (archivePullEnabled && archivePullPx >= archiveArmPx && !archiveHoldReady) {
            archiveHoldReady = true
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }
    val archiveArmed = archivePullEnabled && archiveHoldReady && archivePullPx >= archiveArmPx

    val archivePull = remember(archivePullEnabled, archivePullMaxPx, archiveArmPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!archivePullEnabled) return Offset.Zero
                if (available.y < 0f) {
                    if (archiveRevealed) archiveRevealed = false
                    if (archivePullPx > 0f) resetArchivePull()
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (!archivePullEnabled || archiveRevealed) return Offset.Zero
                if (available.y > 0f || archivePullPx > 0f) {
                    if (archivePullStartedAt == 0L && available.y > 0f) {
                        archivePullStartedAt = SystemClock.uptimeMillis()
                    }
                    archivePullPx = (archivePullPx + available.y).coerceIn(0f, archivePullMaxPx)
                    if (archivePullPx <= 0f) archivePullStartedAt = 0L
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                currentFinishArchivePull.value()
                return Velocity.Zero
            }
        }
    }
    val archivePullFraction by animateFloatAsState(
        targetValue = if (archivePullEnabled) (archivePullPx / archivePullMaxPx).coerceIn(0f, 1f) else 0f,
        animationSpec = tween(durationMillis = 90),
        label = "archivePull",
    )
    val archiveRevealFraction by animateFloatAsState(
        targetValue = if (archivePullEnabled && archiveRevealed) 1f else 0f,
        animationSpec = tween(durationMillis = 200),
        label = "archiveReveal",
    )
    val isScrolled by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0
        }
    }
    val headerDividerAlpha by animateFloatAsState(
        targetValue = if (isScrolled) 1f else 0f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "headerDividerAlpha",
    )
    // Ask for the next page while a few rows are still below the fold.
    val nearEnd by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            info.totalItemsCount > 0 && last >= info.totalItemsCount - LOAD_MORE_THRESHOLD
        }
    }
    LaunchedEffect(nearEnd, visibleChats.size, showArchived) {
        if (nearEnd && !showArchived) onLoadMore()
    }
    LiquidGlassBackdrop(
        modifier = modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .widthIn(max = 720.dp)
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            ChatListTopBar(onOpenSettings = onOpenSettings)
            if (showArchived) {
                ArchivedHeader(onBack = { showArchived = false })
            } else {
                ChatListHeader()
            }
            HorizontalDivider(
                thickness = Dp.Hairline,
                color = Color.White.copy(alpha = 0.08f * headerDividerAlpha),
            )

            if (archivePullEnabled && archivePullFraction > 0.001f) {
                val pullContentColor by animateColorAsState(
                    targetValue = if (archiveArmed) MaterialTheme.colorScheme.onTertiaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                    label = "archivePullContent",
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(with(density) { (archiveHintHeightPx * archivePullFraction).toDp() })
                        .clipToBounds(),
                    contentAlignment = Alignment.Center,
                ) {
                    LiquidGlassPill(
                        selected = archiveArmed,
                        modifier = Modifier
                            .padding(horizontal = 20.dp, vertical = 8.dp)
                            .graphicsLayer {
                                alpha = archivePullFraction.coerceIn(0f, 1f)
                                translationY = -(1f - archivePullFraction) * archiveHintHeightPx * 0.5f
                            },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MovraIcon(
                                icon = MovraIcon.Archive,
                                contentDescription = null,
                                size = 18.dp,
                                tint = pullContentColor,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (archiveArmed) "Release for Archive" else "Swipe for Archive",
                                style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 0.2.sp),
                                color = pullContentColor,
                            )
                        }
                    }
                }
            }

            if (archivePullEnabled && archiveRevealFraction > 0.001f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(with(density) { (archiveRowHeightPx * archiveRevealFraction).toDp() })
                        .clipToBounds(),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(archiveRowHeight)
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 10.dp)
                            .graphicsLayer {
                                alpha = archiveRevealFraction.coerceIn(0f, 1f)
                                translationY = -(1f - archiveRevealFraction) * archiveRowHeightPx
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        ArchivedRow(
                            count = archivedChats.size,
                            onClick = {
                                archiveRevealed = false
                                resetArchivePull()
                                showArchived = true
                            },
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when {
                    !showArchived && chats.isEmpty() && error != null -> {
                        MovraEmptyState(
                            icon = MovraIcon.Alert,
                            title = "Couldn't load chats",
                            body = error.orEmpty(),
                            actionLabel = "Try again",
                            onAction = onRetry,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                    visibleChats.isEmpty() -> {
                        LiquidGlassSurface(
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp)
                                .padding(bottom = 16.dp),
                        ) {
                            ChatListSkeleton()
                        }
                    }
                    else -> {
                        LiquidGlassSurface(
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp)
                                .padding(bottom = 16.dp),
                        ) {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .nestedScroll(archivePull),
                                contentPadding = PaddingValues(top = 4.dp, bottom = 112.dp),
                            ) {
                                if (!showArchived && error != null) {
                                    item(key = "chat-list-error") {
                                        MovraErrorBanner(
                                            message = error.orEmpty(),
                                            onRetry = onRetry,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        )
                                    }
                                }
                                itemsIndexed(visibleChats, key = { _, chat -> chat.chatId }) { index, chat ->
                                    ChatRow(chat = chat, onClick = { onChatSelected(chat.chatId) })
                                    if (index < visibleChats.lastIndex) {
                                        HorizontalDivider(
                                            modifier = Modifier.padding(start = 74.dp, end = 16.dp),
                                            thickness = Dp.Hairline,
                                            color = Color.White.copy(alpha = 0.08f),
                                        )
                                    }
                                }
                                if (loadingMore && !showArchived) {
                                    item(key = "chat-list-loading-more") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 16.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(22.dp),
                                                strokeWidth = 2.dp,
                                                color = MaterialTheme.colorScheme.tertiary,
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

        MovraFloatingButton(
            icon = MovraIcon.Download,
            contentDescription = "Downloads",
            onClick = onOpenDownloads,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(end = 20.dp, bottom = 20.dp),
        )
    }
}

@Composable
private fun ChatListTopBar(
    onOpenSettings: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 16.dp, top = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MovraWordmark()
        Spacer(modifier = Modifier.weight(1f))
        LiquidGlassOrb(
            onClick = onOpenSettings,
            contentDescription = "Settings",
            size = 48.dp,
        ) {
            MovraIcon(
                icon = MovraIcon.Settings,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                size = 20.dp,
            )
        }
    }
}

@Composable
private fun ChatListHeader() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 14.dp),
    ) {
        Text(
            text = "Chats",
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}

@Composable
private fun ArchivedRow(count: Int, onClick: () -> Unit) {
    val tileShape = RoundedCornerShape(14.dp)
    LiquidGlassSurface(
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 66.dp)
                .clickable(role = Role.Button, onClickLabel = "Open archived chats", onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(tileShape)
                    .background(MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f))
                    .border(
                        width = 0.75.dp,
                        color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.28f),
                        shape = tileShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                MovraIcon(
                    icon = MovraIcon.Archive,
                    contentDescription = null,
                    size = 20.dp,
                    tint = MaterialTheme.colorScheme.tertiary,
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Archived",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Hidden from main list",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            LiquidGlassPill(selected = false) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            MovraIcon(
                icon = MovraIcon.ChevronRight,
                contentDescription = null,
                size = 20.dp,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ArchivedHeader(onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 20.dp, top = 12.dp, bottom = 14.dp),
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
                size = 20.dp,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = "Archived",
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}

@Composable
private fun ChatRow(chat: ChatListItem, onClick: () -> Unit) {
    val context = LocalContext.current
    val photoModel = remember(chat.photoFileId, chat.photoCacheKey) {
        chat.photoFileId?.takeIf { it > 0 }?.let { fileId ->
            TdImage(
                fileId = fileId,
                cacheKey = chat.photoCacheKey ?: "chat-photo-${chat.chatId}-$fileId",
            )
        }
    }
    val painter = rememberAsyncImagePainter(
        model = photoModel,
        imageLoader = context.imageLoader,
    )
    val showPhoto = photoModel != null && painter.state is AsyncImagePainter.State.Success
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val avatarFill = remember(chat.chatId, isDark) { editorialAvatarFill(chat.chatId, isDark) }
    val avatarShape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(avatarShape)
                .background(avatarFill),
            contentAlignment = Alignment.Center,
        ) {
            if (photoModel != null) {
                Image(
                    painter = painter,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (!showPhoto) {
                Text(
                    text = chat.title.trim().firstOrNull()?.uppercase() ?: "?",
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .border(0.75.dp, Color.White.copy(alpha = 0.16f), avatarShape),
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = chat.title.ifBlank { "Chat" },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (chat.dateSec > 0) {
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = formatListDate(chat.dateSec),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = chat.preview.ifBlank { "No messages yet" },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private val DarkAvatarTones = listOf(
    Color(0xFF1E1E24), // deep obsidian
    Color(0xFF22242C), // cool graphite
    Color(0xFF202226), // slate charcoal
    Color(0xFF1D2126), // dark steel
    Color(0xFF24242B), // muted zinc
    Color(0xFF1C1E24), // midnight gray
)

private fun editorialAvatarFill(chatId: Long, @Suppress("UNUSED_PARAMETER") isDark: Boolean): Color {
    val index = (((chatId % DarkAvatarTones.size) + DarkAvatarTones.size) % DarkAvatarTones.size).toInt()
    return DarkAvatarTones[index]
}

@Composable
private fun ChatListSkeleton() {
    val infiniteTransition = rememberInfiniteTransition(label = "chatListSkeleton")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "chatListSkeletonAlpha",
    )
    val skeletonPrimary = Color.White.copy(alpha = 0.08f)
    val skeletonSecondary = Color.White.copy(alpha = 0.05f)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .graphicsLayer { alpha = pulseAlpha },
    ) {
        repeat(7) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(skeletonPrimary),
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.42f)
                            .height(11.dp)
                            .clip(MaterialTheme.shapes.extraSmall)
                            .background(skeletonPrimary),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.74f)
                            .height(9.dp)
                            .clip(MaterialTheme.shapes.extraSmall)
                            .background(skeletonSecondary),
                    )
                }
            }
            if (it < 6) {
                HorizontalDivider(
                    modifier = Modifier.padding(start = 74.dp, end = 16.dp),
                    thickness = Dp.Hairline,
                    color = Color.White.copy(alpha = 0.06f),
                )
            }
        }
    }
}

private fun formatListDate(dateSec: Long): String {
    val date = Date(dateSec * 1000)
    val now = Calendar.getInstance()
    val then = Calendar.getInstance().apply { time = date }
    val sameDay = now.get(Calendar.YEAR) == then.get(Calendar.YEAR) &&
        now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)
    val pattern = if (sameDay) "HH:mm" else "dd.MM.yyyy"
    return SimpleDateFormat(pattern, Locale.getDefault()).format(date)
}

private const val LOAD_MORE_THRESHOLD = 8
private const val MIN_ARCHIVE_PULL_MS = 220L
