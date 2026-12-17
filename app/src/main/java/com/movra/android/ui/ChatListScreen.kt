package com.movra.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.movra.android.domain.ChatListItem
import com.movra.android.domain.ChatListViewModel
import com.movra.android.ui.components.MovraEmptyState
import com.movra.android.ui.components.MovraErrorBanner
import com.movra.android.ui.components.MovraIcon
import com.movra.android.ui.components.MovraWordmark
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
    val error by viewModel.error.collectAsState()
    val loadingMore by viewModel.loadingMore.collectAsState()

    ChatListContent(
        chats = chats,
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
    // Ask for the next page while a few rows are still below the fold.
    val nearEnd by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            info.totalItemsCount > 0 && last >= info.totalItemsCount - LOAD_MORE_THRESHOLD
        }
    }
    LaunchedEffect(nearEnd, chats.size) {
        if (nearEnd) onLoadMore()
    }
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
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            ChatListTopBar(
                onOpenDownloads = onOpenDownloads,
                onOpenSettings = onOpenSettings,
            )
            ChatListHeader(
                chatCount = chats.size,
                hasLoaded = chats.isNotEmpty(),
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when {
                    chats.isEmpty() && error != null -> {
                        MovraEmptyState(
                            icon = MovraIcon.Alert,
                            title = "Couldn't load chats",
                            body = error.orEmpty(),
                            actionLabel = "Try again",
                            onAction = onRetry,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                    chats.isEmpty() -> ChatListSkeleton()
                    else -> {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 24.dp),
                        ) {
                            if (error != null) {
                                item(key = "chat-list-error") {
                                    MovraErrorBanner(
                                        message = error.orEmpty(),
                                        onRetry = onRetry,
                                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                                    )
                                }
                            }
                            itemsIndexed(chats, key = { _, chat -> chat.chatId }) { index, chat ->
                                ChatRow(chat = chat, onClick = { onChatSelected(chat.chatId) })
                                if (index < chats.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(start = 76.dp, end = 20.dp),
                                        thickness = Dp.Hairline,
                                        color = MaterialTheme.colorScheme.outlineVariant,
                                    )
                                }
                            }
                            if (loadingMore) {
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
private fun ChatListTopBar(
    onOpenDownloads: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 8.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MovraWordmark()
        Spacer(modifier = Modifier.weight(1f))
        TextButton(
            onClick = onOpenDownloads,
            shape = MaterialTheme.shapes.small,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
            colors = ButtonDefaults.textButtonColors(
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            MovraIcon(MovraIcon.Download, contentDescription = null, size = 18.dp)
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = "Downloads", style = MaterialTheme.typography.labelLarge)
        }
        IconButton(
            onClick = onOpenSettings,
            modifier = Modifier.size(48.dp),
        ) {
            MovraIcon(
                icon = MovraIcon.Settings,
                contentDescription = "Settings",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                size = 22.dp,
            )
        }
    }
}

@Composable
private fun ChatListHeader(chatCount: Int, hasLoaded: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 12.dp),
    ) {
        Text(
            text = "Chats",
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (hasLoaded) {
                val noun = if (chatCount == 1) "chat" else "chats"
                "$chatCount $noun. Pick one to browse and save its media."
            } else {
                "Pick a chat to browse and save its media."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ChatRow(chat: ChatListItem, onClick: () -> Unit) {
    Box(modifier = Modifier.padding(horizontal = 8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .clip(MaterialTheme.shapes.medium)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = chat.title.trim().firstOrNull()?.uppercase() ?: "?",
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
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
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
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
}

@Composable
private fun ChatListSkeleton() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
    ) {
        repeat(7) {
            Box(modifier = Modifier.padding(horizontal = 8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.42f)
                                .height(11.dp)
                                .clip(MaterialTheme.shapes.extraSmall)
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.74f)
                                .height(9.dp)
                                .clip(MaterialTheme.shapes.extraSmall)
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)),
                        )
                    }
                }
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
