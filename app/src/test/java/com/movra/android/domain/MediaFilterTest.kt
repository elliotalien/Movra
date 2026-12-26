package com.movra.android.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaFilterTest {

    private fun msg(id: Long, media: MediaUi? = null, text: String? = null) = ChatMessageUi(
        id = id,
        dateSec = 1_700_000_000L + id,
        isOutgoing = false,
        text = text,
        media = media,
    )

    private val photoMsg = msg(1, MediaUi.Photo(fullFileId = 101, thumbFileId = 11, width = 800, height = 600))
    private val gifMsg = msg(2, MediaUi.Gif(fileId = 102, thumbFileId = 12, mimeType = "video/mp4", fileName = "anim.mp4", width = 320, height = 240, sizeBytes = 1000L))
    private val videoMsg = msg(3, MediaUi.Video(fileId = 103, thumbFileId = 13, fileName = "clip.mp4", mimeType = "video/mp4", sizeBytes = 5000L, durationSec = 10, width = 1280, height = 720, isRound = false))
    private val voiceMsg = msg(4, MediaUi.Voice(fileId = 104, durationSec = 5, mimeType = "audio/ogg"))
    private val audioMsg = msg(5, MediaUi.Audio(fileId = 105, durationSec = 180, title = "track.mp3", mimeType = "audio/mpeg", performer = "Artist"))
    private val docMsg = msg(6, MediaUi.Document(fileId = 106, fileName = "notes.pdf", mimeType = "application/pdf", sizeBytes = 4000L))
    private val textMsg = msg(7, media = null, text = "Hello")
    private val mixedAlbumMsg = msg(
        8,
        MediaUi.Album(
            listOf(
                AlbumItem(messageId = 80, fileId = 108, thumbFileId = 18, mimeType = "image/jpeg", kind = SaveKind.IMAGE, width = 800, height = 600),
                AlbumItem(messageId = 81, fileId = 109, thumbFileId = 19, mimeType = "video/mp4", kind = SaveKind.VIDEO, width = 800, height = 600),
            )
        )
    )

    @Test
    fun allFilterMatchesEverything() {
        val all = listOf(photoMsg, gifMsg, videoMsg, voiceMsg, audioMsg, docMsg, textMsg, mixedAlbumMsg)
        assertTrue(all.all { it.matchesFilter(MediaFilter.ALL) })
    }

    @Test
    fun photosFilterMatchesPhotosGifsAndImageAlbums() {
        assertTrue(photoMsg.matchesFilter(MediaFilter.PHOTOS))
        assertTrue(gifMsg.matchesFilter(MediaFilter.PHOTOS))
        assertTrue(mixedAlbumMsg.matchesFilter(MediaFilter.PHOTOS))
        assertFalse(videoMsg.matchesFilter(MediaFilter.PHOTOS))
        assertFalse(voiceMsg.matchesFilter(MediaFilter.PHOTOS))
        assertFalse(audioMsg.matchesFilter(MediaFilter.PHOTOS))
        assertFalse(docMsg.matchesFilter(MediaFilter.PHOTOS))
        assertFalse(textMsg.matchesFilter(MediaFilter.PHOTOS))
    }

    @Test
    fun videosFilterMatchesVideosAndVideoAlbums() {
        assertTrue(videoMsg.matchesFilter(MediaFilter.VIDEOS))
        assertTrue(mixedAlbumMsg.matchesFilter(MediaFilter.VIDEOS))
        assertFalse(photoMsg.matchesFilter(MediaFilter.VIDEOS))
        assertFalse(gifMsg.matchesFilter(MediaFilter.VIDEOS))
        assertFalse(audioMsg.matchesFilter(MediaFilter.VIDEOS))
        assertFalse(docMsg.matchesFilter(MediaFilter.VIDEOS))
        assertFalse(textMsg.matchesFilter(MediaFilter.VIDEOS))
    }

    @Test
    fun audioFilterMatchesVoiceAndAudio() {
        assertTrue(voiceMsg.matchesFilter(MediaFilter.AUDIO))
        assertTrue(audioMsg.matchesFilter(MediaFilter.AUDIO))
        assertFalse(photoMsg.matchesFilter(MediaFilter.AUDIO))
        assertFalse(videoMsg.matchesFilter(MediaFilter.AUDIO))
        assertFalse(docMsg.matchesFilter(MediaFilter.AUDIO))
    }

    @Test
    fun filesFilterMatchesDocumentsOnly() {
        assertTrue(docMsg.matchesFilter(MediaFilter.FILES))
        assertFalse(photoMsg.matchesFilter(MediaFilter.FILES))
        assertFalse(videoMsg.matchesFilter(MediaFilter.FILES))
        assertFalse(audioMsg.matchesFilter(MediaFilter.FILES))
        assertFalse(textMsg.matchesFilter(MediaFilter.FILES))
    }
}
