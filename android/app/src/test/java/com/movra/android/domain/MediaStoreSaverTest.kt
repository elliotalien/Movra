package com.movra.android.domain

import android.net.Uri
import android.provider.MediaStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.time.Instant

class MediaStoreSaverTest {

    private class FakeGateway : MediaGateway {
        var failOnOpen: Boolean = false
        var failMidWrite: Boolean = false
        var lastInsertValues: Map<String, Any?>? = null
        var lastUpdateValues: Map<String, Any?>? = null
        var deletedUri: String? = null
        val written = ByteArrayOutputStream()

        override fun insert(kind: SaveKind, values: Map<String, Any?>): String? {
            lastInsertValues = values.toMap()
            return "content://media/fake/42"
        }

        override fun openOutput(uri: String): OutputStream? {
            if (failOnOpen) throw java.io.IOException("No space left on device")
            if (failMidWrite) {
                return object : OutputStream() {
                    override fun write(b: Int) {
                        throw java.io.IOException("mid-copy failure")
                    }
                }
            }
            return written
        }

        override fun update(uri: String, values: Map<String, Any?>): Int {
            lastUpdateValues = values.toMap()
            return 1
        }

        override fun delete(uri: String): Int {
            deletedUri = uri
            return 1
        }
    }

    @Test
    fun saveCopiesBytesAndClearsPending() = runBlocking {
        val gateway = FakeGateway()
        val saver = MediaStoreSaver(gateway)
        val source = File.createTempFile("movra-save", ".jpg").apply { writeBytes(byteArrayOf(4, 5, 6)) }

        val uri = saver.save(source, "photo.jpg", "image/jpeg", SaveKind.IMAGE)

        assertEquals("content://media/fake/42", uri)
        assertTrue(gateway.written.toByteArray().contentEquals(byteArrayOf(4, 5, 6)))
        assertEquals(1, gateway.lastInsertValues?.get(MediaStore.MediaColumns.IS_PENDING))
        assertEquals(0, gateway.lastUpdateValues?.get(MediaStore.MediaColumns.IS_PENDING))
        assertEquals(
            "DCIM/MOVRA",
            gateway.lastInsertValues?.get(MediaStore.MediaColumns.RELATIVE_PATH)
        )
        assertNull(gateway.deletedUri)
    }

    @Test
    fun failedCopyDeletesPendingEntry() = runBlocking {
        val gateway = FakeGateway().apply { failOnOpen = true }
        val saver = MediaStoreSaver(gateway)
        val source = File.createTempFile("movra-save", ".mp4").apply { writeBytes(byteArrayOf(1)) }

        assertThrows(java.io.IOException::class.java) {
            runBlocking { saver.save(source, "v.mp4", "video/mp4", SaveKind.VIDEO) }
        }
        assertEquals("content://media/fake/42", gateway.deletedUri)
        assertNull(gateway.lastUpdateValues)
    }

    @Test
    fun midCopyFailureDeletesPendingEntry() = runBlocking {
        val gateway = FakeGateway().apply { failMidWrite = true }
        val saver = MediaStoreSaver(gateway)
        val source = File.createTempFile("movra-mid", ".mp4").apply { writeBytes(byteArrayOf(1, 2, 3)) }

        assertThrows(java.io.IOException::class.java) {
            runBlocking { saver.save(source, "v.mp4", "video/mp4", SaveKind.VIDEO) }
        }
        assertEquals("content://media/fake/42", gateway.deletedUri)
        assertNull(gateway.lastUpdateValues)
    }

    @Test
    fun documentUsesDownloadsCollection() = runBlocking {
        val gateway = FakeGateway()
        val saver = MediaStoreSaver(gateway)
        val source = File.createTempFile("movra-doc", ".pdf").apply { writeBytes(byteArrayOf(2)) }

        saver.save(source, "a.pdf", "application/pdf", SaveKind.DOCUMENT)

        assertEquals(
            "Download/MOVRA",
            gateway.lastInsertValues?.get(MediaStore.MediaColumns.RELATIVE_PATH)
        )
    }
}

class FileNamesTest {

    private val fixed: Instant = Instant.parse("2026-01-02T03:04:05Z")

    @Test
    fun stripsPathTraversalAndAddsExtension() {
        val name = FileNames.sanitize("../../etc/passwd", "video/mp4", fixed)
        assertTrue(!name.contains('/'))
        assertTrue(name.endsWith(".mp4"))
    }

    @Test
    fun fallbackNameForMissingRaw() {
        assertEquals("MOVRA_20260102_030405.bin", FileNames.sanitize(null, "application/octet-stream", fixed))
    }

    @Test
    fun fallbackNameUsesMimeExtension() {
        assertEquals("MOVRA_20260102_030405.jpg", FileNames.sanitize("", "image/jpeg", fixed))
    }

    @Test
    fun keepsExistingNameAndExtension() {
        assertEquals("my photo.jpg", FileNames.sanitize("my photo.jpg", "image/jpeg", fixed))
    }

    @Test
    fun stripsIllegalCharacters() {
        val name = FileNames.sanitize("what?.pdf", "application/pdf", fixed)
        assertNotNull(name)
        assertTrue(!name.contains('?'))
        assertTrue(name.endsWith(".pdf"))
    }
}
