package com.movra.android.td

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.Assert
import java.io.File

class TdConfigTest {

    @Test
    fun missingApiIdThrows() {
        Assert.assertThrows(MissingApiCredentialsException::class.java) {
            TdConfigFactory.fromValues(0, "hash", File("/tmp/db"), File("/tmp/files"), ByteArray(32), "en")
        }
    }

    @Test
    fun blankApiHashThrows() {
        Assert.assertThrows(MissingApiCredentialsException::class.java) {
            TdConfigFactory.fromValues(123, "  ", File("/tmp/db"), File("/tmp/files"), ByteArray(32), "en")
        }
    }

    @Test
    fun validValuesBuildConfig() {
        val config = TdConfigFactory.fromValues(
            apiId = 1234567,
            apiHash = "abc123",
            dbDir = File("/tmp/db"),
            filesDir = File("/tmp/files"),
            key = ByteArray(32) { it.toByte() },
            lang = "en"
        )
        assertEquals(1234567, config.apiId)
        assertEquals("abc123", config.apiHash)
        assertEquals("/tmp/db", config.databaseDirectory.path)
        assertEquals("/tmp/files", config.filesDirectory.path)
        assertEquals(32, config.databaseEncryptionKey.size)
        assertEquals("en", config.systemLanguageCode)

        val params = config.toTdApiParameters()
        assertEquals(1234567, params.apiId)
        assertEquals("abc123", params.apiHash)
        assertTrue(params.useFileDatabase)
        assertTrue(params.useChatInfoDatabase)
        assertTrue(params.useMessageDatabase)
        assertTrue(!params.useSecretChats)
    }
}
