package com.movra.android

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.movra.android.data.AutoDownloadSettingsStore
import com.movra.android.data.DisplaySettingsStore
import com.movra.android.data.DownloadHistoryStore
import com.movra.android.data.PendingJobsStore
import com.movra.android.domain.AppUpdateViewModel
import com.movra.android.domain.AuthUiState
import com.movra.android.domain.AuthViewModel
import com.movra.android.domain.AutoDownloader
import com.movra.android.domain.ChatListViewModel
import com.movra.android.domain.ChatViewModel
import com.movra.android.domain.DownloadManager
import com.movra.android.domain.DownloadNotifier
import com.movra.android.domain.DownloadStatus
import com.movra.android.domain.MediaCache
import com.movra.android.domain.MediaRuntime
import com.movra.android.domain.MediaStoreSaver
import com.movra.android.domain.ZipExportManager
import com.movra.android.domain.ZipExportState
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

private sealed interface MovraScreen {
    data object Chats : MovraScreen
    data object Downloads : MovraScreen
    data object Settings : MovraScreen
    data class Chat(val chatId: Long) : MovraScreen
}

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
            val displaySettings = remember { DisplaySettingsStore(this@MainActivity, tdScope) }
            val autoDownloadSettings = remember { AutoDownloadSettingsStore(this@MainActivity, tdScope) }
            MovraTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                    contentColor = MaterialTheme.colorScheme.onBackground
                ) {
                    // Recreated when TDLib closes after logout so sign-in starts
                    // cleanly on a fresh client instead of hitting AuthorizationStateClosed.
                    var clientSession by remember { mutableIntStateOf(0) }
                    val client = remember(clientSession) { TdClient.create(tdScope) }
                    SideEffect { activeClient = client }

                    val authFactory = remember(client) {
                        object : ViewModelProvider.Factory {
                            @Suppress("UNCHECKED_CAST")
                            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                                when (modelClass) {
                                    AuthViewModel::class.java -> AuthViewModel(
                                        client = client,
                                        onSessionClosed = { clientSession++ },
                                    ) as T
                                    ChatListViewModel::class.java -> ChatListViewModel(client) as T
                                    else -> throw IllegalArgumentException("Unknown ViewModel: $modelClass")
                                }
                        }
                    }
                    val authViewModel: AuthViewModel = viewModel(
                        key = "auth-$clientSession",
                        factory = authFactory,
                    )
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
                        val chatListViewModel: ChatListViewModel = viewModel(
                            key = "chats-$clientSession",
                            factory = authFactory,
                        )
                        var selectedChatId by remember { mutableStateOf<Long?>(null) }
                        LaunchedEffect(authState) { chatListViewModel.load() }

                        val doLogout: () -> Unit = {
                            composeScope.launch { authViewModel.logout() }
                        }

                        val mediaSaver = remember { MediaStoreSaver.create(this@MainActivity) }
                        val historyStore = remember { DownloadHistoryStore(this@MainActivity, tdScope) }
                        val hideTextMessages by displaySettings.hideTextMessages.collectAsState()
                        val autoDownloadPrefs by autoDownloadSettings.prefs.collectAsState()
                        val chats by chatListViewModel.chats.collectAsState()
                        val pendingStore = remember { PendingJobsStore(this@MainActivity, tdScope) }
                        val app = application as MovraApplication
                        val mediaCache = remember { app.mediaCache }
                        val savedUriLookup: (Long, Long, Int) -> String? = remember(historyStore) {
                            { chatId, messageId, fileId ->
                                val records = historyStore.records.value
                                // TDLib file ids can change between launches, so a
                                // message's saved copy is keyed by chat + message.
                                (records.firstOrNull {
                                    it.chatId == chatId && it.messageId == messageId
                                } ?: records.firstOrNull {
                                    it.chatId == 0L && it.messageId == 0L && it.fileId == fileId
                                })?.savedUri
                            }
                        }
                        val downloadManager = remember(client) {
                            DownloadManager(
                                client = client,
                                saver = mediaSaver,
                                scope = tdScope,
                                pendingStore = pendingStore,
                                savedUriFor = savedUriLookup,
                            )
                        }
                        val zipExportManager = remember(client) {
                            ZipExportManager(
                                client = client,
                                scope = tdScope,
                            )
                        }
                        DisposableEffect(client, downloadManager, mediaCache) {
                            MediaRuntime.install(client, downloadManager, mediaCache, savedUriLookup)
                            onDispose { MediaRuntime.clear() }
                        }
                        val notifier = remember { DownloadNotifier(this@MainActivity) }
                        val updateViewModel: AppUpdateViewModel = viewModel()
                        val updateState by updateViewModel.state.collectAsState()
                        LaunchedEffect(Unit) { updateViewModel.check() }
                        var showDownloads by remember { mutableStateOf(false) }
                        var showSettings by remember { mutableStateOf(false) }
                        var askedNotifPerm by remember { mutableStateOf(false) }
                        var restoredPending by remember { mutableStateOf(false) }
                        val cacheStats by mediaCache.stats.collectAsState()
                        LaunchedEffect(authState) {
                            withContext(Dispatchers.IO) { mediaCache.refreshStats() }
                        }
                        LaunchedEffect(showSettings) {
                            if (showSettings) {
                                withContext(Dispatchers.IO) { mediaCache.refreshStats() }
                            }
                        }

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
                        LaunchedEffect(zipExportManager) {
                            zipExportManager.completions.collect { record ->
                                if (historyStore.add(record)) {
                                    notifier.notifyCompleted(record)
                                }
                            }
                        }
                        LaunchedEffect(downloadManager) {
                            downloadManager.failures.collect { failure ->
                                notifier.notifyFailed(failure.fileId, failure.name, failure.error)
                            }
                        }
                        LaunchedEffect(client, downloadManager, autoDownloadSettings) {
                            AutoDownloader(
                                client = client,
                                downloadManager = downloadManager,
                                prefs = autoDownloadSettings.prefs,
                            ).observe()
                        }
                        LaunchedEffect(authState) {
                            if (!restoredPending) {
                                restoredPending = true
                                downloadManager.restorePending()
                            }
                        }

                        val screen: MovraScreen = when {
                            showDownloads -> MovraScreen.Downloads
                            showSettings -> MovraScreen.Settings
                            selectedChatId != null -> MovraScreen.Chat(selectedChatId!!)
                            else -> MovraScreen.Chats
                        }
                        AnimatedContent(
                            targetState = screen,
                            transitionSpec = {
                                val isForward = when {
                                    targetState is MovraScreen.Chats && initialState !is MovraScreen.Chats -> false
                                    initialState is MovraScreen.Settings && targetState is MovraScreen.Downloads -> false
                                    else -> true
                                }
                                val slideSpec = tween<IntOffset>(
                                    durationMillis = 240,
                                    easing = FastOutSlowInEasing,
                                )
                                val fadeInSpec = tween<Float>(
                                    durationMillis = 240,
                                    easing = FastOutSlowInEasing,
                                )
                                val fadeOutSpec = tween<Float>(
                                    durationMillis = 160,
                                    easing = FastOutSlowInEasing,
                                )
                                if (isForward) {
                                    (slideInHorizontally(slideSpec) { it / 6 } + fadeIn(fadeInSpec)) togetherWith
                                        (slideOutHorizontally(slideSpec) { -it / 10 } + fadeOut(fadeOutSpec))
                                } else {
                                    (slideInHorizontally(slideSpec) { -it / 6 } + fadeIn(fadeInSpec)) togetherWith
                                        (slideOutHorizontally(slideSpec) { it / 10 } + fadeOut(fadeOutSpec))
                                }
                            },
                            label = "movraScreen",
                        ) { target ->
                            when (target) {
                                MovraScreen.Downloads -> {
                                    val downloadStates by downloadManager.states.collectAsState()
                                    val zipStates by zipExportManager.states.collectAsState()
                                    val zipMeta by zipExportManager.meta.collectAsState()
                                    val activeDownloads = remember(downloadStates) {
                                        downloadStates.values
                                            .filter {
                                                it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.DOWNLOADING
                                            }
                                            .sortedBy { it.startedAtEpochMs }
                                    }
                                    val activeZipExports = remember(zipStates, zipMeta) {
                                        zipStates.entries
                                            .filter { (_, state) ->
                                                state is ZipExportState.Scanning || state is ZipExportState.Running
                                            }
                                            .map { (chatId, state) -> zipMeta[chatId] to state }
                                            .sortedBy { (meta, _) -> meta?.startedAtEpochMs ?: 0L }
                                    }
                                    val activeDownloadCount = activeDownloads.size + activeZipExports.size
                                    DownloadsScreen(
                                        store = historyStore,
                                        onBack = { showDownloads = false },
                                        onOpenSettings = {
                                            showDownloads = false
                                            showSettings = true
                                        },
                                        activeDownloadCount = activeDownloadCount,
                                        activeDownloads = activeDownloads,
                                        activeZipExports = activeZipExports,
                                        onCancelDownload = { fileId -> downloadManager.cancel(fileId) },
                                        onCancelZipExport = { chatId -> zipExportManager.cancel(chatId) },
                                        onCancelAllDownloads = {
                                            downloadManager.cancelAll()
                                            zipExportManager.cancelAll()
                                        },
                                    )
                                }
                                MovraScreen.Settings -> SettingsScreen(
                                    updateState = updateState,
                                    onCheckUpdate = { updateViewModel.check(force = true) },
                                    onDownloadUpdate = { updateViewModel.download(this@MainActivity) },
                                    onRetryUpdate = { updateViewModel.retry(this@MainActivity) },
                                    onLogout = {
                                        showSettings = false
                                        doLogout()
                                    },
                                    onBack = { showSettings = false },
                                    hideTextMessages = hideTextMessages,
                                    onToggleHideTextMessages = {
                                        composeScope.launch {
                                            displaySettings.setHideTextMessages(!hideTextMessages)
                                        }
                                    },
                                    autoDownloadPrefs = autoDownloadPrefs,
                                    availableChannels = remember(chats) {
                                        chats.filter { it.chatId < 0L }
                                    },
                                    onToggleAutoDownloadChat = { chatId ->
                                        composeScope.launch {
                                            autoDownloadSettings.toggleChat(chatId)
                                        }
                                    },
                                    onToggleAutoDownloadDms = {
                                        composeScope.launch {
                                            autoDownloadSettings.setAutoDownloadDms(!autoDownloadPrefs.autoDownloadDms)
                                        }
                                    },
                                    onToggleAutoDownloadPhotos = {
                                        composeScope.launch {
                                            autoDownloadSettings.setPhotos(!autoDownloadPrefs.photos)
                                        }
                                    },
                                    onToggleAutoDownloadVideos = {
                                        composeScope.launch {
                                            autoDownloadSettings.setVideos(!autoDownloadPrefs.videos)
                                        }
                                    },
                                    onToggleAutoDownloadAudio = {
                                        composeScope.launch {
                                            autoDownloadSettings.setAudio(!autoDownloadPrefs.audio)
                                        }
                                    },
                                    onToggleAutoDownloadFiles = {
                                        composeScope.launch {
                                            autoDownloadSettings.setFiles(!autoDownloadPrefs.files)
                                        }
                                    },
                                    onClearAutoDownloadChats = {
                                        composeScope.launch {
                                            autoDownloadSettings.clearAllChats()
                                        }
                                    },
                                    cacheStats = cacheStats,
                                    onSelectCacheLimit = { newLimit ->
                                        composeScope.launch {
                                            withContext(Dispatchers.IO) {
                                                app.currentImageLoader()
                                                mediaCache.setCacheLimit(newLimit)
                                                mediaCache.refreshStats()
                                            }
                                        }
                                    },
                                    onClearCache = {
                                        composeScope.launch {
                                            withContext(Dispatchers.IO) {
                                                mediaCache.clearCache(client)
                                                mediaCache.refreshStats()
                                            }
                                        }
                                    },
                                )
                                MovraScreen.Chats -> ChatListScreen(
                                    viewModel = chatListViewModel,
                                    onChatSelected = { selectedChatId = it },
                                    onOpenDownloads = { showDownloads = true },
                                    onOpenSettings = { showSettings = true },
                                )
                                is MovraScreen.Chat -> {
                                    val selected = target.chatId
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
                                    val chatTitle = chats.firstOrNull { it.chatId == selected }?.title ?: ""
                                    val zipStates by zipExportManager.states.collectAsState()
                                    val chatZipState = zipStates[selected] ?: ZipExportState.Idle
                                    LaunchedEffect(selected) { chatViewModel.loadInitial() }
                                    ChatScreen(
                                        viewModel = chatViewModel,
                                        title = chatTitle,
                                        hideTextMessages = hideTextMessages,
                                        zipState = chatZipState,
                                        onStartZipExport = { filter, tempDir, saver ->
                                            zipExportManager.start(
                                                chatId = selected,
                                                chatTitle = chatTitle,
                                                filter = filter,
                                                tempDir = tempDir,
                                                saver = saver,
                                            )
                                        },
                                        onCancelZipExport = { zipExportManager.cancel(selected) },
                                        onDismissZipState = { zipExportManager.dismiss(selected) },
                                        onBack = { selectedChatId = null }
                                    )
                                }
                            }
                        }
                    } else {
                        AuthScreen(authViewModel)
                    }
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        (application as? MovraApplication)?.mediaCache?.flushMetadata()
    }

    override fun onDestroy() {
        activeClient?.close()
        tdJob.cancel()
        super.onDestroy()
    }
}
