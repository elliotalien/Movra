package com.movra.android.domain

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.movra.android.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** A published GitHub release with a downloadable APK asset. */
data class AppRelease(
    val versionName: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val notes: String,
)

sealed interface AppUpdateState {
    data object Idle : AppUpdateState
    data object Checking : AppUpdateState
    data object UpToDate : AppUpdateState
    data class Available(val release: AppRelease) : AppUpdateState
    data class Downloading(
        val release: AppRelease,
        val downloadedBytes: Long,
        val totalBytes: Long,
    ) : AppUpdateState
    data class Ready(val release: AppRelease, val apkPath: String) : AppUpdateState
    data class Failed(val message: String, val release: AppRelease?) : AppUpdateState
}

object AppUpdateParser {

    /** Finds the latest APK asset in a GitHub "latest release" JSON payload. */
    fun parseRelease(json: String): AppRelease? {
        val root = JSONObject(json)
        val tag = root.optString("tag_name").trim()
        val version = tag.removePrefix("v").removePrefix("V")
        val assets = root.optJSONArray("assets") ?: return null
        var apkUrl: String? = null
        var apkSize = 0L
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name")
            if (name.endsWith(".apk", ignoreCase = true)) {
                val candidate = asset.optString("browser_download_url").trim()
                if (candidate.startsWith("https://", ignoreCase = true)) {
                    apkUrl = candidate
                    apkSize = asset.optLong("size")
                    break
                }
            }
        }
        if (version.isBlank() || apkUrl.isNullOrBlank()) return null
        return AppRelease(
            versionName = version,
            downloadUrl = apkUrl,
            sizeBytes = apkSize,
            notes = root.optString("body"),
        )
    }

    /** True when [latest] is a higher version than [current] (numeric compare). */
    fun isNewer(latest: String, current: String): Boolean {
        val a = versionParts(latest)
        val b = versionParts(current)
        val size = maxOf(a.size, b.size)
        for (i in 0 until size) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    private fun versionParts(version: String): List<Int> =
        Regex("\\d+").findAll(version).map { it.value.toIntOrNull() ?: 0 }.toList()
}

/** Fetches the latest release from GitHub. */
open class ReleaseFetcher(
    private val url: String = DEFAULT_RELEASE_URL,
) {
    open suspend fun fetch(): AppRelease? = withContext(Dispatchers.IO) {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "MOVRA-Android")
        }
        try {
            val code = connection.responseCode
            if (code == 404) {
                // Either the repo is not public or no release is published yet.
                // This must not be reported as "up to date".
                throw IOException("No update feed found (404). Publish a public release with an APK.")
            }
            if (code !in 200..299) {
                throw IOException("Update check failed ($code)")
            }
            val body = connection.inputStream.use { input ->
                val out = ByteArray(MAX_JSON_BYTES + 1)
                var total = 0
                while (total < out.size) {
                    val read = input.read(out, total, out.size - total)
                    if (read < 0) break
                    total += read
                }
                if (total > MAX_JSON_BYTES) throw IOException("Update response too large.")
                String(out, 0, total, Charsets.UTF_8)
            }
            AppUpdateParser.parseRelease(body)
                ?: throw IOException("Latest release has no APK attached.")
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        const val DEFAULT_RELEASE_URL =
            "https://api.github.com/repos/elliotalien/updates/releases/latest"
        private const val MAX_JSON_BYTES = 1024 * 1024
    }
}

/** Downloads an APK to app cache, with progress. */
open class ApkDownloader {

    open suspend fun download(
        url: String,
        destination: File,
        onProgress: (downloaded: Long, total: Long) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        destination.parentFile?.mkdirs()
        val temp = File(destination.parentFile, destination.name + ".part")
        val connection = openFollowRedirects(url)
        var succeeded = false
        try {
            if (connection.responseCode !in 200..299) {
                throw IOException("Download failed (${connection.responseCode})")
            }
            val total = connection.contentLengthLong.takeIf { it > 0 } ?: 0L
            var downloaded = 0L
            var lastReported = 0L
            connection.inputStream.use { input ->
                temp.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (downloaded - lastReported >= 128 * 1024) {
                            lastReported = downloaded
                            onProgress(downloaded, total)
                        }
                    }
                    output.flush()
                }
            }
            onProgress(downloaded, if (total > 0) total else downloaded)
            if (destination.exists()) destination.delete()
            if (!temp.renameTo(destination)) {
                temp.copyTo(destination, overwrite = true)
                temp.delete()
            }
            succeeded = true
            destination
        } finally {
            connection.disconnect()
            if (!succeeded) temp.delete()
        }
    }

    private fun openFollowRedirects(url: String): HttpURLConnection {
        var current = url
        repeat(MAX_REDIRECTS) {
            if (!current.startsWith("https://", ignoreCase = true)) {
                throw IOException("Refusing insecure update URL.")
            }
            val connection = (URL(current).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "MOVRA-Android")
            }
            val code = connection.responseCode
            if (code in 300..399) {
                val location = connection.getHeaderField("Location")
                connection.disconnect()
                if (location.isNullOrBlank()) throw IOException("Broken redirect")
                current = if (location.startsWith("https://", ignoreCase = true) ||
                    location.startsWith("http://", ignoreCase = true)
                ) {
                    location
                } else {
                    URL(URL(current), location).toString()
                }
                if (!current.startsWith("https://", ignoreCase = true)) {
                    throw IOException("Refusing insecure redirect.")
                }
            } else {
                return connection
            }
        }
        throw IOException("Too many redirects")
    }

    private companion object {
        const val MAX_REDIRECTS = 5
    }
}

class AppUpdateViewModel(
    private val currentVersion: String = BuildConfig.VERSION_NAME,
    private val fetcher: ReleaseFetcher = ReleaseFetcher(),
    private val downloader: ApkDownloader = ApkDownloader(),
) : ViewModel() {

    private val _state = MutableStateFlow<AppUpdateState>(AppUpdateState.Idle)
    val state: StateFlow<AppUpdateState> = _state.asStateFlow()

    private var checked = false
    private var upToDateResetJob: Job? = null

    /** Checks GitHub for a newer release. Stays Idle when none exists. */
    fun check(force: Boolean = false) {
        if (!force && checked) return
        if (_state.value is AppUpdateState.Downloading || _state.value is AppUpdateState.Ready) return
        upToDateResetJob?.cancel()
        checked = true
        val manual = force
        if (manual) _state.value = AppUpdateState.Checking
        viewModelScope.launch {
            try {
                val release = fetcher.fetch()
                if (release != null && AppUpdateParser.isNewer(release.versionName, currentVersion)) {
                    _state.value = AppUpdateState.Available(release)
                } else if (manual) {
                    _state.value = AppUpdateState.UpToDate
                    upToDateResetJob = viewModelScope.launch {
                        delay(3_000L)
                        if (_state.value is AppUpdateState.UpToDate) {
                            _state.value = AppUpdateState.Idle
                        }
                    }
                } else if (_state.value !is AppUpdateState.Available) {
                    _state.value = AppUpdateState.Idle
                }
            } catch (e: Exception) {
                if (manual) {
                    _state.value = AppUpdateState.Failed(
                        e.message?.takeIf { it.isNotBlank() }
                            ?: "Could not check for updates. Check your connection.",
                        null,
                    )
                }
                // Automatic checks stay silent; the banner only shows real updates.
            }
        }
    }

    /** Downloads the APK, then reports Ready with the local path. */
    fun download(context: Context) {
        val release = when (val current = _state.value) {
            is AppUpdateState.Available -> current.release
            is AppUpdateState.Failed -> current.release ?: return
            else -> return
        }
        val appContext = context.applicationContext
        viewModelScope.launch {
            _state.value = AppUpdateState.Downloading(release, 0L, release.sizeBytes)
            try {
                val dir = File(appContext.cacheDir, "updates")
                val safeVersion = release.versionName.replace(Regex("[^a-zA-Z0-9._-]"), "_").trim('.', '_')
                    .ifBlank { "latest" }
                val destination = File(dir, "movra-$safeVersion.apk")
                if (destination.canonicalFile.parentFile != dir.canonicalFile) {
                    throw IOException("Invalid update filename.")
                }
                val file = downloader.download(release.downloadUrl, destination) { done, total ->
                    val current = _state.value
                    if (current is AppUpdateState.Downloading) {
                        _state.value = current.copy(
                            downloadedBytes = done,
                            totalBytes = if (total > 0) total else current.totalBytes,
                        )
                    }
                }
                _state.value = AppUpdateState.Ready(release, file.absolutePath)
            } catch (e: Exception) {
                _state.value = AppUpdateState.Failed(
                    e.message ?: "Update download failed.",
                    release,
                )
            }
        }
    }

    /** Retries a failed download, or checks again when nothing was found. */
    fun retry(context: Context) {
        val failed = _state.value as? AppUpdateState.Failed
        if (failed?.release != null) {
            download(context)
        } else {
            _state.value = AppUpdateState.Idle
            checked = false
            check(force = true)
        }
    }
}
