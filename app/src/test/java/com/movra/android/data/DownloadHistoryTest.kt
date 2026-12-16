package com.movra.android.data

import com.movra.android.domain.DownloadRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadHistoryTest {

    private fun record(name: String, finishedAt: Long, uri: String = "content://media/$finishedAt") =
        DownloadRecord(fileId = finishedAt.toInt(), name = name, sizeBytes = 100L, savedUri = uri, finishedAtEpochMs = finishedAt)

    @Test
    fun roundTripPreservesRecords() {
        val records = listOf(record("photo.jpg", 3000), record("video.mp4", 1000))
        val decoded = DownloadHistoryCodec.decode(DownloadHistoryCodec.encode(records))
        assertEquals(records, decoded)
    }

    @Test
    fun encodeSortsNewestFirst() {
        val encoded = DownloadHistoryCodec.encode(listOf(record("old", 1000), record("new", 9000)))
        val decoded = DownloadHistoryCodec.decode(encoded)
        assertEquals(listOf("new", "old"), decoded.map { it.name })
    }

    @Test
    fun escapableCharactersSurviveRoundTrip() {
        val tricky = record("my \"quoted\"\tfile\\name\nline.mp4", 5000)
        val decoded = DownloadHistoryCodec.decode(DownloadHistoryCodec.encode(listOf(tricky)))
        assertEquals(1, decoded.size)
        assertEquals(tricky.name, decoded[0].name)
        assertEquals(tricky.savedUri, decoded[0].savedUri)
    }

    @Test
    fun garbageDecodesToEmpty() {
        assertTrue(DownloadHistoryCodec.decode("not-a-record\n%%%\n").isEmpty())
        assertTrue(DownloadHistoryCodec.decode("").isEmpty())
    }

    @Test
    fun legacyFiveFieldLineDecodesWithZeroChatIds() {
        val decoded = DownloadHistoryCodec.decode("7\told.mp4\t2048\tcontent://media/7\t1000")
        assertEquals(1, decoded.size)
        assertEquals(0L, decoded[0].chatId)
        assertEquals("old.mp4", decoded[0].name)
    }
}

class PendingJobCodecTest {

    @Test
    fun roundTripPreservesJobs() {
        val jobs = listOf(
            com.movra.android.data.PendingJobRecord(
                chatId = -1001L,
                messageId = 42L,
                fileId = 7,
                displayName = "my \"video\"\tfile.mp4",
                mimeType = "video/mp4",
                kind = com.movra.android.domain.SaveKind.VIDEO
            ),
            com.movra.android.data.PendingJobRecord(
                5L, 6L, 8, "voice.ogg", "audio/ogg", com.movra.android.domain.SaveKind.AUDIO
            )
        )
        assertEquals(jobs, com.movra.android.data.PendingJobCodec.decode(com.movra.android.data.PendingJobCodec.encode(jobs)))
    }

    @Test
    fun garbageDecodesToEmptyJobs() {
        assertTrue(com.movra.android.data.PendingJobCodec.decode("junk").isEmpty())
    }
}
