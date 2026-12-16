package com.movra.android.domain

import org.drinkless.tdlib.TdApi

/** One-line preview text for a chat's last message. */
object MessagePreview {

    fun of(message: TdApi.Message?): String {
        val content = message?.content ?: return ""
        return when (content) {
            is TdApi.MessageText -> content.text?.text ?: ""
            is TdApi.MessagePhoto -> "Photo"
            is TdApi.MessageVideo -> "Video"
            is TdApi.MessageVideoNote -> "Video message"
            is TdApi.MessageVoiceNote -> "Voice message"
            is TdApi.MessageAudio -> "Audio"
            is TdApi.MessageDocument -> "Document"
            is TdApi.MessageAnimation -> "GIF"
            is TdApi.MessageSticker -> "Sticker"
            is TdApi.MessageStory -> "Story"
            else -> ""
        }
    }
}
