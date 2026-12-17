package com.movra.android.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.movra.android.domain.SaveKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** A download that was queued or in flight when the process died. */
data class PendingJobRecord(
    val chatId: Long,
    val messageId: Long,
    val fileId: Int,
    val displayName: String,
    val mimeType: String,
    val kind: SaveKind
)

/** Line codec for pending jobs (tab-separated, escaped strings, like history). */
object PendingJobCodec {

    fun encode(jobs: List<PendingJobRecord>): String =
        jobs.joinToString("\n") { job ->
            listOf(
                job.chatId.toString(),
                job.messageId.toString(),
                job.fileId.toString(),
                escape(job.displayName),
                escape(job.mimeType),
                job.kind.name
            ).joinToString("\t")
        }

    fun decode(text: String): List<PendingJobRecord> =
        text.lines().mapNotNull { line ->
            if (line.isBlank()) return@mapNotNull null
            val parts = line.split('\t')
            if (parts.size != 6) return@mapNotNull null
            val chatId = parts[0].toLongOrNull() ?: return@mapNotNull null
            val messageId = parts[1].toLongOrNull() ?: return@mapNotNull null
            val fileId = parts[2].toIntOrNull() ?: return@mapNotNull null
            val kind = runCatching { SaveKind.valueOf(parts[5]) }.getOrNull() ?: return@mapNotNull null
            PendingJobRecord(
                chatId = chatId,
                messageId = messageId,
                fileId = fileId,
                displayName = unescape(parts[3]),
                mimeType = unescape(parts[4]),
                kind = kind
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

private val Context.pendingDataStore: DataStore<Preferences> by preferencesDataStore(name = "movra_pending")

/** Storage for queued/in-flight download jobs; a seam so unit tests can fake it. */
interface PendingJobs {
    suspend fun saveAll(jobs: List<PendingJobRecord>)
    suspend fun load(): List<PendingJobRecord>
}

/** Persists queued/in-flight download jobs so they can resume after process death. */
class PendingJobsStore(
    context: Context,
    @Suppress("unused") private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) : PendingJobs {
    private val dataStore = context.applicationContext.pendingDataStore

    override suspend fun saveAll(jobs: List<PendingJobRecord>) {
        dataStore.edit { prefs ->
            if (jobs.isEmpty()) prefs.remove(KEY) else prefs[KEY] = PendingJobCodec.encode(jobs)
        }
    }

    override suspend fun load(): List<PendingJobRecord> {
        var result: List<PendingJobRecord> = emptyList()
        dataStore.edit { prefs -> result = PendingJobCodec.decode(prefs[KEY] ?: "") }
        return result
    }

    private companion object {
        val KEY = stringPreferencesKey("pending_v1")
    }
}
