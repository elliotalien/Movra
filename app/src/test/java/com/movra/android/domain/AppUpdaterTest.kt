package com.movra.android.domain

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.net.ServerSocket
import kotlin.concurrent.thread

class AppUpdaterTest {

    private val releaseJson = """
        {
          "tag_name": "v2.3.0",
          "body": "Bug fixes",
          "assets": [
            { "name": "movra-2.3.0.apk", "browser_download_url": "https://example.com/movra-2.3.0.apk", "size": 12345 }
          ]
        }
    """.trimIndent()

    @Test
    fun parsesLatestApkAsset() {
        val release = AppUpdateParser.parseRelease(releaseJson)
        assertTrue(release != null)
        release!!
        assertEquals("2.3.0", release.versionName)
        assertEquals("https://example.com/movra-2.3.0.apk", release.downloadUrl)
        assertEquals(12345L, release.sizeBytes)
        assertEquals("Bug fixes", release.notes)
    }

    @Test
    fun nullWhenNoApkAsset() {
        val json = """{ "tag_name": "v2.3.0", "assets": [ { "name": "source.zip" } ] }"""
        assertNull(AppUpdateParser.parseRelease(json))
    }

    @Test
    fun comparesVersionsNumerically() {
        assertTrue(AppUpdateParser.isNewer("2.3.0", "2.2.3"))
        assertTrue(AppUpdateParser.isNewer("2.10.0", "2.9.9"))
        assertFalse(AppUpdateParser.isNewer("2.2.3", "2.2.3"))
        assertFalse(AppUpdateParser.isNewer("2.2.2", "2.2.3"))
        assertFalse(AppUpdateParser.isNewer("v2.2.3", "2.2.3"))
    }

    @Test
    fun fetchThrowsOn404InsteadOfReturningNull() = runTest {
        val server = ServerSocket(0)
        val responder = thread(start = true) {
            try {
                server.accept().use { socket ->
                    socket.getInputStream().read(ByteArray(1024))
                    socket.getOutputStream().apply {
                        write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\n\r\n".toByteArray())
                        flush()
                    }
                }
            } catch (_: Exception) {
            }
        }
        try {
            val url = "http://127.0.0.1:${server.localPort}/releases/latest"
            try {
                ReleaseFetcher(url).fetch()
                fail("Expected IOException for 404")
            } catch (e: IOException) {
                assertTrue(e.message!!.contains("404"))
            }
        } finally {
            server.close()
            responder.join(2_000)
        }
    }
}
