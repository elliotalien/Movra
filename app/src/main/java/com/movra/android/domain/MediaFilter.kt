package com.movra.android.domain

enum class MediaFilter(val label: String) {
    ALL("All"),
    PHOTOS("Photos"),
    VIDEOS("Videos"),
    AUDIO("Audio"),
    FILES("Files"),
}

fun ChatMessageUi.matchesFilter(filter: MediaFilter): Boolean = when (filter) {
    MediaFilter.ALL -> true
    MediaFilter.PHOTOS ->
        media is MediaUi.Photo ||
            media is MediaUi.Gif ||
            (media is MediaUi.Album && media.items.any { it.kind == SaveKind.IMAGE })
    MediaFilter.VIDEOS ->
        media is MediaUi.Video ||
            (media is MediaUi.Album && media.items.any { it.kind == SaveKind.VIDEO })
    MediaFilter.AUDIO -> media is MediaUi.Voice || media is MediaUi.Audio
    MediaFilter.FILES -> media is MediaUi.Document
}
