package com.movra.android.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

private val Context.autoDownloadDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "movra_auto_download_settings",
)

data class AutoDownloadPrefs(
    val enabledChatIds: Set<Long> = emptySet(),
    val disabledChatIds: Set<Long> = emptySet(),
    val autoDownloadDms: Boolean = true,
    val photos: Boolean = true,
    val videos: Boolean = true,
    val audio: Boolean = true,
    val files: Boolean = true,
) {
    /**
     * In TDLib, direct messages (private user chats) have positive chat IDs,
     * while groups and channels are negative. DMs auto-download by default
     * unless individually opted out or [autoDownloadDms] is turned off.
     */
    fun isChatEnabled(chatId: Long): Boolean = if (chatId > 0L) {
        autoDownloadDms && chatId !in disabledChatIds
    } else {
        chatId in enabledChatIds
    }
}

/** Persists per-chat opt-in auto-download settings and media type filters. */
class AutoDownloadSettingsStore(
    context: Context,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    private val dataStore = context.applicationContext.autoDownloadDataStore

    val prefs: StateFlow<AutoDownloadPrefs> = dataStore.data
        .map { p ->
            AutoDownloadPrefs(
                enabledChatIds = p[ENABLED_CHAT_IDS]
                    .orEmpty()
                    .mapNotNull { it.toLongOrNull() }
                    .toSet(),
                disabledChatIds = p[DISABLED_CHAT_IDS]
                    .orEmpty()
                    .mapNotNull { it.toLongOrNull() }
                    .toSet(),
                autoDownloadDms = p[AUTO_DOWNLOAD_DMS] ?: true,
                photos = p[PHOTOS] ?: true,
                videos = p[VIDEOS] ?: true,
                audio = p[AUDIO] ?: true,
                files = p[FILES] ?: true,
            )
        }
        .stateIn(scope, SharingStarted.Eagerly, AutoDownloadPrefs())

    suspend fun toggleChat(chatId: Long) {
        dataStore.edit { p ->
            val key = chatId.toString()
            val dmByDefault = p[AUTO_DOWNLOAD_DMS] ?: true
            if (chatId > 0L && dmByDefault) {
                val disabled = p[DISABLED_CHAT_IDS].orEmpty().toMutableSet()
                if (!disabled.add(key)) disabled.remove(key)
                p[DISABLED_CHAT_IDS] = disabled
            } else {
                val enabled = p[ENABLED_CHAT_IDS].orEmpty().toMutableSet()
                if (!enabled.add(key)) enabled.remove(key)
                p[ENABLED_CHAT_IDS] = enabled
            }
        }
    }

    suspend fun setAutoDownloadDms(enabled: Boolean) {
        dataStore.edit { p -> p[AUTO_DOWNLOAD_DMS] = enabled }
    }

    suspend fun clearAllChats() {
        dataStore.edit { p -> p[ENABLED_CHAT_IDS] = emptySet() }
    }

    suspend fun setPhotos(enabled: Boolean) {
        dataStore.edit { p -> p[PHOTOS] = enabled }
    }

    suspend fun setVideos(enabled: Boolean) {
        dataStore.edit { p -> p[VIDEOS] = enabled }
    }

    suspend fun setAudio(enabled: Boolean) {
        dataStore.edit { p -> p[AUDIO] = enabled }
    }

    suspend fun setFiles(enabled: Boolean) {
        dataStore.edit { p -> p[FILES] = enabled }
    }

    private companion object {
        val ENABLED_CHAT_IDS = stringSetPreferencesKey("enabled_chat_ids")
        val DISABLED_CHAT_IDS = stringSetPreferencesKey("disabled_chat_ids")
        val AUTO_DOWNLOAD_DMS = booleanPreferencesKey("auto_download_dms")
        val PHOTOS = booleanPreferencesKey("auto_download_photos")
        val VIDEOS = booleanPreferencesKey("auto_download_videos")
        val AUDIO = booleanPreferencesKey("auto_download_audio")
        val FILES = booleanPreferencesKey("auto_download_files")
    }
}
