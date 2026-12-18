package com.movra.android.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.movra.android.domain.DownloadRecord
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * Line-based encoding for download history (one record per line, tab
 * separated, string fields escaped). Hand-rolled because `org.json` is not
 * usable in JVM unit tests; the format is private to this app version.
 */
object DownloadHistoryCodec {

    fun encode(records: List<DownloadRecord>): String =
        records.sortedByDescending { it.finishedAtEpochMs }.joinToString("\n") { r ->
            listOf(
                r.fileId.toString(),
                escape(r.name),
                r.sizeBytes.toString(),
                escape(r.savedUri),
                r.finishedAtEpochMs.toString(),
                r.chatId.toString(),
                r.messageId.toString()
            ).joinToString("\t")
        }

    fun decode(text: String): List<DownloadRecord> =
        text.lines().mapNotNull { line ->
            if (line.isBlank()) return@mapNotNull null
            val parts = line.split('\t')
            // v1 lines had 5 fields; v2 appends chatId/messageId (0 when absent).
            if (parts.size != 5 && parts.size != 7) return@mapNotNull null
            val fileId = parts[0].toIntOrNull() ?: return@mapNotNull null
            val size = parts[2].toLongOrNull() ?: return@mapNotNull null
            val finishedAt = parts[4].toLongOrNull() ?: return@mapNotNull null
            DownloadRecord(
                fileId = fileId,
                name = unescape(parts[1]),
                sizeBytes = size,
                savedUri = unescape(parts[3]),
                finishedAtEpochMs = finishedAt,
                chatId = parts.getOrNull(5)?.toLongOrNull() ?: 0L,
                messageId = parts.getOrNull(6)?.toLongOrNull() ?: 0L
            )
        }

    private fun escape(value: String): String {
        val out = StringBuilder(value.length)
        for (c in value) {
            when (c) {
                '\\' -> out.append("\\\\")
                '\t' -> out.append("\\t")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                else -> out.append(c)
            }
        }
        return out.toString()
    }

    private fun unescape(value: String): String {
        val out = StringBuilder(value.length)
        var i = 0
        while (i < value.length) {
            val c = value[i]
            if (c == '\\' && i + 1 < value.length) {
                when (value[i + 1]) {
                    't' -> { out.append('\t'); i += 2 }
                    'n' -> { out.append('\n'); i += 2 }
                    'r' -> { out.append('\r'); i += 2 }
                    '\\' -> { out.append('\\'); i += 2 }
                    else -> { out.append(c); i += 1 }
                }
            } else {
                out.append(c)
                i += 1
            }
        }
        return out.toString()
    }
}

private val Context.downloadsDataStore: DataStore<Preferences> by preferencesDataStore(name = "movra_downloads")

/** Persists completed downloads; duplicates (by saved URI) are ignored. */
class DownloadHistoryStore(
    context: Context,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) {
    private val dataStore = context.applicationContext.downloadsDataStore

    val records: StateFlow<List<DownloadRecord>> = dataStore.data
        .map { prefs -> DownloadHistoryCodec.decode(prefs[KEY] ?: "") }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** Returns true when the record was newly added. */
    suspend fun add(record: DownloadRecord): Boolean {
        var added = false
        dataStore.edit { prefs ->
            val current = DownloadHistoryCodec.decode(prefs[KEY] ?: "")
            val duplicate = current.any { existing ->
                existing.savedUri == record.savedUri ||
                    // Key the message by chat + message id: TDLib file ids
                    // can be reassigned, which previously made every open
                    // look like a brand-new download.
                    (record.chatId != 0L && record.messageId != 0L &&
                        existing.chatId == record.chatId &&
                        existing.messageId == record.messageId) ||
                    (existing.chatId == 0L && existing.messageId == 0L &&
                        existing.fileId == record.fileId)
            }
            if (!duplicate) {
                prefs[KEY] = DownloadHistoryCodec.encode(current + record)
                added = true
            }
        }
        return added
    }

    /** Removes every history entry; downloaded files on the device are untouched. */
    suspend fun clear() {
        dataStore.edit { prefs -> prefs.remove(KEY) }
    }

    private companion object {
        val KEY = stringPreferencesKey("records_v1")
    }
}
