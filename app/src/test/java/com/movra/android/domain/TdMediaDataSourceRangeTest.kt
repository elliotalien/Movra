package com.movra.android.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TdMediaDataSourceRangeTest {

    @Test
    fun streamingRequestsAreAlwaysBoundedAndNonZero() {
        val chunk = TdMediaDataSource.CHUNK_BYTES
        val largeFile = 200L * 1024 * 1024
        assertEquals(chunk, TdMediaDataSource.boundedChunkLimit(0L, largeFile))
        assertEquals(chunk, TdMediaDataSource.boundedChunkLimit(4097L, largeFile))
        assertEquals(chunk, TdMediaDataSource.boundedChunkLimit(0L, 0L))
        assertTrue(TdMediaDataSource.boundedChunkLimit(0L, 0L) > 0L)

        val nearEnd = TdMediaDataSource.boundedChunkLimit(largeFile - 10L, largeFile)
        assertTrue(nearEnd in 1..chunk)
        assertTrue(TdMediaDataSource.boundedChunkLimit(largeFile, largeFile) in 1..chunk)
    }

    @Test
    fun corruptImageBytesFailSignatureValidation() {
        val garbage = "not an image or video".toByteArray()
        assertFalse(hasImageSignature(garbage, garbage.size))

        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        assertTrue(hasImageSignature(jpeg, jpeg.size))

        val png = byteArrayOf(
            0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(),
            0x0D, 0x0A, 0x1A, 0x0A,
        )
        assertTrue(hasImageSignature(png, png.size))

        val gif = "GIF89a".toByteArray()
        assertTrue(hasImageSignature(gif, gif.size))

        val webp = byteArrayOf(
            'R'.code.toByte(), 'I'.code.toByte(), 'F'.code.toByte(), 'F'.code.toByte(),
            0, 0, 0, 0,
            'W'.code.toByte(), 'E'.code.toByte(), 'B'.code.toByte(), 'P'.code.toByte(),
        )
        assertTrue(hasImageSignature(webp, webp.size))
    }
}
