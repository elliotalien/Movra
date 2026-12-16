package com.movra.android.domain

import org.drinkless.tdlib.TdApi
import org.junit.Assert.assertEquals
import org.junit.Test

class MessagePreviewTest {

    private fun message(content: TdApi.MessageContent): TdApi.Message =
        TdApi.Message().apply { this.content = content }

    @Test
    fun textMessageShowsItsText() {
        val content = TdApi.MessageText().apply {
            text = TdApi.FormattedText().apply { this.text = "hello there" }
        }
        assertEquals("hello there", MessagePreview.of(message(content)))
    }

    @Test
    fun photoMessageShowsPhoto() {
        assertEquals("Photo", MessagePreview.of(message(TdApi.MessagePhoto())))
    }

    @Test
    fun videoMessageShowsVideo() {
        assertEquals("Video", MessagePreview.of(message(TdApi.MessageVideo())))
    }

    @Test
    fun voiceMessageShowsVoiceMessage() {
        assertEquals("Voice message", MessagePreview.of(message(TdApi.MessageVoiceNote())))
    }

    @Test
    fun nullMessageShowsEmpty() {
        assertEquals("", MessagePreview.of(null))
    }

    @Test
    fun messageWithoutContentShowsEmpty() {
        assertEquals("", MessagePreview.of(TdApi.Message()))
    }
}
