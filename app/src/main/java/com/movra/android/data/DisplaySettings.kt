package com.movra.android.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

private val Context.displaySettingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "movra_display_settings")

/** Persisted display toggles shared by Settings and the chat screen. */
class DisplaySettingsStore(
    context: Context,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    private val dataStore = context.applicationContext.displaySettingsDataStore

    val hideTextMessages: StateFlow<Boolean> = dataStore.data
        .map { prefs -> prefs[HIDE_TEXT] ?: false }
        .stateIn(scope, SharingStarted.Eagerly, false)

    suspend fun setHideTextMessages(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[HIDE_TEXT] = enabled }
    }

    private companion object {
        val HIDE_TEXT = booleanPreferencesKey("hide_text_messages")
    }
}
