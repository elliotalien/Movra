package com.movra.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.movra.android.domain.ChatViewModel
import com.movra.android.ui.components.MediaMessage

@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    title: String = "",
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }
    val messages by viewModel.messages.collectAsState()
    val error by viewModel.error.collectAsState()
    val listState = rememberLazyListState()

    var didInitialScroll by remember(viewModel.chatId) { mutableStateOf(false) }
    var prevSize by remember(viewModel.chatId) { mutableStateOf(0) }
    var prevFirstId by remember(viewModel.chatId) { mutableStateOf<Long?>(null) }
    LaunchedEffect(messages) {
        if (messages.isEmpty()) return@LaunchedEffect
        val firstId = messages.first().id
        when {
            !didInitialScroll -> {
                listState.scrollToItem(messages.lastIndex)
                didInitialScroll = true
            }
            prevFirstId != null && firstId != prevFirstId && messages.size > prevSize -> {
                // Older messages were prepended: keep the same anchor item in view.
                val added = messages.size - prevSize
                listState.scrollToItem(
                    listState.firstVisibleItemIndex + added,
                    listState.firstVisibleItemScrollOffset
                )
            }
            !listState.canScrollForward -> {
                // Already at the bottom: follow new arrivals.
                listState.scrollToItem(messages.lastIndex)
            }
        }
        prevSize = messages.size
        prevFirstId = firstId
    }

    val reachedTop by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 } }
    LaunchedEffect(reachedTop) {
        if (reachedTop && messages.isNotEmpty()) viewModel.loadOlder()
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) { Text("Back") }
            Text(
                title.ifBlank { "Chat" },
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
        }

        error?.let { message ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { viewModel.reload() }) { Text("Retry") }
            }
        }

        if (messages.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Loading messages…", style = MaterialTheme.typography.bodyLarge)
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
            ) {
                items(messages, key = { it.id }) { message ->
                    MediaMessage(
                        message = message,
                        thumbnailLoader = viewModel.thumbnailLoader,
                        downloadManager = viewModel.downloadManager,
                        chatId = viewModel.chatId
                    )
                }
            }
        }
    }
}
