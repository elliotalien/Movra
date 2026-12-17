package com.movra.android

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.movra.android.data.DownloadHistoryStore
import com.movra.android.data.PendingJobsStore
import com.movra.android.domain.AppUpdateViewModel
import com.movra.android.domain.AuthUiState
import com.movra.android.domain.AuthViewModel
import com.movra.android.domain.ChatListViewModel
import com.movra.android.domain.ChatViewModel
import com.movra.android.domain.DownloadManager
import com.movra.android.domain.DownloadNotifier
import com.movra.android.domain.MediaStoreSaver
import com.movra.android.td.MissingApiCredentialsException
import com.movra.android.td.TdClient
import com.movra.android.td.TdConfigFactory
import com.movra.android.ui.AuthScreen
import com.movra.android.ui.ChatListScreen
import com.movra.android.ui.ChatScreen
import com.movra.android.ui.DownloadsScreen
import com.movra.android.ui.SettingsScreen
import com.movra.android.ui.theme.MovraTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private val tdJob = SupervisorJob()
    private val tdScope = CoroutineScope(tdJob + Dispatchers.Main)
    private var activeClient: TdClient? = null
    private val notifPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            MovraTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                    contentColor = MaterialTheme.colorScheme.onBackground
                ) {
                    // One TDLib client for the activity's life. Logout reuses it
                    // (TDLib returns to WaitTdlibParameters; AuthViewModel restarts).
                    val client = remember { TdClient.create(tdScope) }
                    SideEffect { activeClient = client }

                    val authFactory = remember(client) {
                        object : ViewModelProvider.Factory {
                            @Suppress("UNCHECKED_CAST")
                            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                                when (modelClass) {
                                    AuthViewModel::class.java -> AuthViewModel(client) as T
                                    ChatListViewModel::class.java -> ChatListViewModel(client) as T
                                    else -> throw IllegalArgumentException("Unknown ViewModel: $modelClass")
                                }
                        }
                    }
                    val authViewModel: AuthViewModel = viewModel(factory = authFactory)
                    val authState by authViewModel.state.collectAsState()
                    val composeScope = rememberCoroutineScope()

                    LaunchedEffect(client) {
                        authViewModel.clearError()
                        try {
                            val config = withContext(Dispatchers.IO) {
                                TdConfigFactory.create(this@MainActivity)
                            }
                            authViewModel.start(config)
                        } catch (e: MissingApiCredentialsException) {
                            authViewModel.failFatal(e.message ?: "Missing Telegram API credentials.")
                        }
                    }

                    if (authState is AuthUiState.Ready) {
                        val chatListViewModel: ChatListViewModel = viewModel(factory = authFactory)
                        var selectedChatId by remember { mutableStateOf<Long?>(null) }
                        LaunchedEffect(authState) { chatListViewModel.load() }

                        val doLogout: () -> Unit = {
                            composeScope.launch { authViewModel.logout() }
                        }

                        val mediaSaver = remember { MediaStoreSaver.create(this@MainActivity) }
                        val historyStore = remember { DownloadHistoryStore(this@MainActivity, tdScope) }
                        val pendingStore = remember { PendingJobsStore(this@MainActivity, tdScope) }
                        val downloadManager = remember(client) {
                            DownloadManager(
                                client = client,
                                saver = mediaSaver,
                                scope = tdScope,
                                pendingStore = pendingStore,
                                savedUriFor = { chatId, messageId, fileId ->
                                    historyStore.records.value.firstOrNull {
                                        it.chatId == chatId && it.messageId == messageId && it.fileId == fileId
                                    }?.savedUri
                                }
                            )
                        }
                        val notifier = remember { DownloadNotifier(this@MainActivity) }
                        val updateViewModel: AppUpdateViewModel = viewModel()
                        val updateState by updateViewModel.state.collectAsState()
                        LaunchedEffect(Unit) { updateViewModel.check() }
                        var showDownloads by remember { mutableStateOf(false) }
                        var showSettings by remember { mutableStateOf(false) }
                        var askedNotifPerm by remember { mutableStateOf(false) }
                        var restoredPending by remember { mutableStateOf(false) }

                        LaunchedEffect(client) {
                            downloadManager.completions.collect { record ->
                                if (historyStore.add(record)) {
                                    if (
                                        Build.VERSION.SDK_INT >= 33 &&
                                        !askedNotifPerm &&
                                        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                                        PackageManager.PERMISSION_GRANTED
                                    ) {
                                        askedNotifPerm = true
                                        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                    notifier.notifyCompleted(record)
                                }
                            }
                        }
                        LaunchedEffect(authState) {
                            if (!restoredPending) {
                                restoredPending = true
                                downloadManager.restorePending()
                            }
                        }

                        val selected = selectedChatId
                        if (showDownloads) {
                            DownloadsScreen(
                                store = historyStore,
                                onBack = { showDownloads = false },
                                onOpenSettings = {
                                    showDownloads = false
                                    showSettings = true
                                },
                            )
                        } else if (showSettings) {
                            SettingsScreen(
                                updateState = updateState,
                                onCheckUpdate = { updateViewModel.check(force = true) },
                                onDownloadUpdate = { updateViewModel.download(this@MainActivity) },
                                onRetryUpdate = { updateViewModel.retry(this@MainActivity) },
                                onLogout = {
                                    showSettings = false
                                    doLogout()
                                },
                                onBack = { showSettings = false },
                            )
                        } else if (selected == null) {
                            ChatListScreen(
                                viewModel = chatListViewModel,
                                onChatSelected = { selectedChatId = it },
                                onOpenDownloads = { showDownloads = true },
                                onOpenSettings = { showSettings = true },
                            )
                        } else {
                            val chatFactory = remember(client, selected, downloadManager) {
                                object : ViewModelProvider.Factory {
                                    @Suppress("UNCHECKED_CAST")
                                    override fun <T : ViewModel> create(modelClass: Class<T>): T =
                                        ChatViewModel(client, selected, downloadManager) as T
                                }
                            }
                            // Scoped to this chat screen, not the activity: leaving
                            // the chat clears the view model, so closed chats stop
                            // collecting every TDLib update in the background.
                            val chatStoreOwner = remember(selected) {
                                object : ViewModelStoreOwner {
                                    override val viewModelStore = ViewModelStore()
                                }
                            }
                            DisposableEffect(chatStoreOwner) {
                                onDispose { chatStoreOwner.viewModelStore.clear() }
                            }
                            val chatViewModel: ChatViewModel = viewModel(
                                viewModelStoreOwner = chatStoreOwner,
                                key = "chat-$selected",
                                factory = chatFactory,
                            )
                            val chats by chatListViewModel.chats.collectAsState()
                            val chatTitle = chats.firstOrNull { it.chatId == selected }?.title ?: ""
                            LaunchedEffect(selected) { chatViewModel.loadInitial() }
                            ChatScreen(
                                viewModel = chatViewModel,
                                title = chatTitle,
                                onBack = { selectedChatId = null }
                            )
                        }
                    } else {
                        AuthScreen(authViewModel)
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        activeClient?.close()
        tdJob.cancel()
        super.onDestroy()
    }
}
