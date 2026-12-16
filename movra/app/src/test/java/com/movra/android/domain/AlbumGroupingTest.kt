package com.movra.android.domain

import org.drinkless.tdlib.TdApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AlbumGroupingTest {

    private fun photoMessage(id: Long, albumId: Long, sizeFileId: Int): TdApi.Message =
        TdApi.Message().apply {
            this.id = id
            mediaAlbumId = albumId
            date = (1000 + id).toInt()
            content = TdApi.MessagePhoto().apply {
                photo = TdApi.Photo().apply {
                    sizes = arrayOf(
                        TdApi.PhotoSize().apply {
                            photo = TdApi.File().apply { this.id = sizeFileId }
                            width = 800
                            height = 600
                        }
                    )
                }
            }
        }

    @Test
    fun sameAlbumGroupsIntoOneEntry() {
        val grouped = groupAlbumMessages(
            listOf(photoMessage(2, 99, 20), photoMessage(1, 99, 10))
        )
        assertEquals(1, grouped.size)
        val media = grouped[0].media
        assertTrue(media is MediaUi.Album)
        assertEquals(listOf(10, 20), (media as MediaUi.Album).items.map { it.fileId })
    }

    @Test
    fun differentAlbumsStaySeparate() {
        val grouped = groupAlbumMessages(
            listOf(photoMessage(1, 99, 10), photoMessage(2, 100, 20), photoMessage(3, 0, 30))
        )
        assertEquals(3, grouped.size)
        assertTrue(grouped.all { it.media is MediaUi.Photo })
    }

    @Test
    fun duplicateIdsCollapse() {
        val grouped = groupAlbumMessages(
            listOf(photoMessage(1, 0, 10), photoMessage(1, 0, 10), photoMessage(2, 0, 20))
        )
        assertEquals(2, grouped.size)
    }

    @Test
    fun singleAlbumMessageStaysPhoto() {
        val grouped = groupAlbumMessages(listOf(photoMessage(1, 99, 10)))
        assertEquals(1, grouped.size)
        assertTrue(grouped[0].media is MediaUi.Photo)
    }
}
