package com.movra.android.domain

import org.drinkless.tdlib.TdApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaMapperTest {

    private fun file(id: Int, size: Long = 0L) = TdApi.File().apply {
        this.id = id
        this.size = size
        expectedSize = size
    }

    private fun photoSize(id: Int, w: Int, h: Int) = TdApi.PhotoSize().apply {
        photo = file(id)
        width = w
        height = h
    }

    @Test
    fun photoPicksFullAndThumbnailSizes() {
        val content = TdApi.MessagePhoto().apply {
            photo = TdApi.Photo().apply {
                sizes = arrayOf(photoSize(1, 90, 90), photoSize(2, 720, 720), photoSize(3, 1280, 960))
            }
        }
        val media = MediaMapper.map(content)
        assertTrue(media is MediaUi.Photo)
        media as MediaUi.Photo
        assertEquals(3, media.fullFileId)
        assertEquals(2, media.thumbFileId)
    }

    @Test
    fun pickPhotoSizePrefersLargestWithinMax() {
        val sizes = arrayOf(photoSize(1, 90, 90), photoSize(2, 720, 720), photoSize(3, 1280, 960))
        assertEquals(2, MediaMapper.pickPhotoSize(sizes, 720)?.photo?.id)
        assertEquals(1, MediaMapper.pickPhotoSize(sizes, 100)?.photo?.id)
        assertEquals(1, MediaMapper.pickPhotoSize(sizes, 10)?.photo?.id)
        assertNull(MediaMapper.pickPhotoSize(emptyArray(), 720))
    }

    @Test
    fun videoMapsWithThumbnailAndDuration() {
        val content = TdApi.MessageVideo().apply {
            video = TdApi.Video().apply {
                duration = 61
                this.video = file(22)
                thumbnail = TdApi.Thumbnail().apply { file = file(23) }
            }
        }
        val media = MediaMapper.map(content) as MediaUi.Video
        assertEquals(22, media.fileId)
        assertEquals(23, media.thumbFileId)
        assertEquals(61, media.durationSec)
        assertTrue(!media.isRound)
    }

    @Test
    fun videoNoteMapsAsRoundVideo() {
        val content = TdApi.MessageVideoNote().apply {
            videoNote = TdApi.VideoNote().apply {
                duration = 9
                video = file(33)
            }
        }
        val media = MediaMapper.map(content) as MediaUi.Video
        assertEquals(33, media.fileId)
        assertEquals(9, media.durationSec)
        assertTrue(media.isRound)
    }

    @Test
    fun voiceMapsWithFileAndDuration() {
        val content = TdApi.MessageVoiceNote().apply {
            voiceNote = TdApi.VoiceNote().apply {
                duration = 42
                voice = file(44)
            }
        }
        val media = MediaMapper.map(content) as MediaUi.Voice
        assertEquals(44, media.fileId)
        assertEquals(42, media.durationSec)
    }

    @Test
    fun audioMapsWithTitleFallbackToFileName() {
        val content = TdApi.MessageAudio().apply {
            audio = TdApi.Audio().apply {
                duration = 180
                title = ""
                fileName = "song.mp3"
                this.audio = file(55)
            }
        }
        val media = MediaMapper.map(content) as MediaUi.Audio
        assertEquals(55, media.fileId)
        assertEquals(180, media.durationSec)
        assertEquals("song.mp3", media.title)
    }

    @Test
    fun documentMapsWithNameAndSize() {
        val content = TdApi.MessageDocument().apply {
            document = TdApi.Document().apply {
                fileName = "a.pdf"
                mimeType = "application/pdf"
                document = file(66, 2048)
            }
        }
        val media = MediaMapper.map(content) as MediaUi.Document
        assertEquals(66, media.fileId)
        assertEquals("a.pdf", media.fileName)
        assertEquals(2048L, media.sizeBytes)
    }

    private fun stickerMessage(format: TdApi.StickerFormat, w: Int = 512, h: Int = 512) =
        TdApi.MessageSticker().apply {
            sticker = TdApi.Sticker().apply {
                this.format = format
                width = w
                height = h
                emoji = "😀"
                sticker = file(77)
                thumbnail = TdApi.Thumbnail().apply { file = file(88) }
            }
        }

    @Test
    fun stickerMapsEveryFormatWithSize() {
        val webp = MediaMapper.map(stickerMessage(TdApi.StickerFormatWebp(), 512, 384)) as MediaUi.Sticker
        assertEquals(77, webp.fileId)
        assertEquals(88, webp.thumbFileId)
        assertEquals(StickerFormat.WEBP, webp.format)
        assertEquals(512, webp.width)
        assertEquals(384, webp.height)
        assertEquals("😀", webp.emoji)
        assertEquals(
            StickerFormat.TGS,
            (MediaMapper.map(stickerMessage(TdApi.StickerFormatTgs())) as MediaUi.Sticker).format
        )
        val webm = MediaMapper.map(stickerMessage(TdApi.StickerFormatWebm())) as MediaUi.Sticker
        assertEquals(StickerFormat.WEBM, webm.format)
        assertEquals(88, webm.thumbFileId)
    }

    @Test
    fun stickerWithoutThumbnailHasNoThumbFile() {
        val content = TdApi.MessageSticker().apply {
            sticker = TdApi.Sticker().apply {
                format = TdApi.StickerFormatWebm()
                width = 512
                height = 512
                sticker = file(77)
            }
        }
        val sticker = MediaMapper.map(content) as MediaUi.Sticker
        assertNull(sticker.thumbFileId)
    }

    @Test
    fun stickerWithoutFileIsUnsupported() {
        assertTrue(MediaMapper.map(TdApi.MessageSticker()) is MediaUi.Unsupported)
    }

    @Test
    fun photoAndVideoCarryOriginalDimensions() {
        val photo = MediaMapper.map(
            TdApi.MessagePhoto().apply {
                photo = TdApi.Photo().apply {
                    sizes = arrayOf(photoSize(1, 320, 568), photoSize(2, 1080, 1920))
                }
            }
        ) as MediaUi.Photo
        assertEquals(1080, photo.width)
        assertEquals(1920, photo.height)

        val video = MediaMapper.map(
            TdApi.MessageVideo().apply {
                video = TdApi.Video().apply {
                    width = 1920
                    height = 1080
                    this.video = file(5)
                }
            }
        ) as MediaUi.Video
        assertEquals(1920, video.width)
        assertEquals(1080, video.height)
    }

    @Test
    fun textMapsToNullMedia() {
        assertNull(MediaMapper.map(TdApi.MessageText()))
    }

    @Test
    fun formatDurationCases() {
        assertEquals("0:09", MediaMapper.formatDuration(9))
        assertEquals("1:05", MediaMapper.formatDuration(65))
        assertEquals("1:02:03", MediaMapper.formatDuration(3723))
    }

    @Test
    fun formatBytesCases() {
        assertEquals("512 B", MediaMapper.formatBytes(512))
        assertEquals("1.0 KB", MediaMapper.formatBytes(1024))
        assertEquals("12.4 MB", MediaMapper.formatBytes(12_400_000))
    }
}
