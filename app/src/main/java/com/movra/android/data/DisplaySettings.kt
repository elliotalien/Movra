package com.movra.android.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

private val Context.displaySettingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "movra_display_settings")

val PLAYBACK_SPEED_OPTIONS: List<Float> = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

fun formatPlaybackSpeed(speed: Float): String = when (speed) {
    0.5f -> "0.5×"
    0.75f -> "0.75×"
    1.0f -> "1×"
    1.25f -> "1.25×"
    1.5f -> "1.5×"
    2.0f -> "2×"
    else -> "${speed}×"
}

/** Persisted display and playback preferences shared across the app. */
class DisplaySettingsStore(
    context: Context,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    private val dataStore = context.applicationContext.displaySettingsDataStore

    val hideTextMessages: StateFlow<Boolean> = dataStore.data
        .map { prefs -> prefs[HIDE_TEXT] ?: false }
        .stateIn(scope, SharingStarted.Eagerly, false)

    val playbackSpeed: StateFlow<Float> = dataStore.data
        .map { prefs ->
            val saved = prefs[PLAYBACK_SPEED] ?: 1.0f
            if (saved in PLAYBACK_SPEED_OPTIONS) saved else 1.0f
        }
        .stateIn(scope, SharingStarted.Eagerly, 1.0f)

    val autoDownloadChatIds: StateFlow<Set<Long>> = dataStore.data
        .map { prefs ->
            prefs[AUTO_DOWNLOAD_CHAT_IDS]
                ?.mapNotNull { it.toLongOrNull() }
                ?.toSet()
                ?: emptySet()
        }
        .stateIn(scope, SharingStarted.Eagerly, emptySet())

    suspend fun setHideTextMessages(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[HIDE_TEXT] = enabled }
    }

    suspend fun setPlaybackSpeed(speed: Float) {
        dataStore.edit { prefs -> prefs[PLAYBACK_SPEED] = speed }
    }

    suspend fun toggleAutoDownloadChat(chatId: Long) {
        dataStore.edit { prefs ->
            val current = prefs[AUTO_DOWNLOAD_CHAT_IDS]?.toMutableSet() ?: mutableSetOf()
            val key = chatId.toString()
            if (!current.add(key)) {
                current.remove(key)
            }
            prefs[AUTO_DOWNLOAD_CHAT_IDS] = current
        }
    }

    suspend fun clearAutoDownloadChats() {
        dataStore.edit { prefs -> prefs.remove(AUTO_DOWNLOAD_CHAT_IDS) }
    }

    private companion object {
        val HIDE_TEXT = booleanPreferencesKey("hide_text_messages")
        val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
        val AUTO_DOWNLOAD_CHAT_IDS = stringSetPreferencesKey("auto_download_chat_ids")
    }
}
