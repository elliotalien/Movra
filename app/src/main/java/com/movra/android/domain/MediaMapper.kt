package com.movra.android.domain

import org.drinkless.tdlib.TdApi
import java.util.Locale

/** UI-ready view of a message's media content. */
sealed interface MediaUi {
    data class Photo(
        val fullFileId: Int,
        val thumbFileId: Int,
        val width: Int = 0,
        val height: Int = 0,
        /** Lower-resolution sizes ordered smallest to largest (excludes full). */
        val previewFileIds: List<Int> = emptyList()
    ) : MediaUi
    data class Video(
        val fileId: Int,
        val thumbFileId: Int?,
        val durationSec: Int,
        val isRound: Boolean,
        val mimeType: String? = null,
        val fileName: String? = null,
        val width: Int = 0,
        val height: Int = 0,
        val isAnimation: Boolean = false,
        val sizeBytes: Long = 0L
    ) : MediaUi

    data class Voice(val fileId: Int, val durationSec: Int, val mimeType: String? = null) : MediaUi
    data class Audio(
        val fileId: Int,
        val durationSec: Int,
        val title: String?,
        val mimeType: String? = null,
        val performer: String? = null
    ) : MediaUi

    data class Document(
        val fileId: Int,
        val fileName: String,
        val sizeBytes: Long,
        val mimeType: String? = null,
        val thumbFileId: Int? = null
    ) : MediaUi
    data class Gif(
        val fileId: Int,
        val thumbFileId: Int?,
        val fileName: String?,
        val sizeBytes: Long,
        val mimeType: String = "image/gif",
        val width: Int = 0,
        val height: Int = 0
    ) : MediaUi
    data class Album(val items: List<AlbumItem>) : MediaUi
    data class Sticker(
        val fileId: Int,
        val thumbFileId: Int? = null,
        val format: StickerFormat,
        val width: Int,
        val height: Int,
        val emoji: String? = null
    ) : MediaUi
    data object Unsupported : MediaUi
}

/** One downloadable member of an album (photo or video). */
data class AlbumItem(
    val messageId: Long,
    val fileId: Int,
    val thumbFileId: Int?,
    val mimeType: String,
    val kind: SaveKind,
    val width: Int = 0,
    val height: Int = 0,
    val fileName: String? = null,
    val sizeBytes: Long = 0L
)

/** Encoding of a sticker file: static/animated WebP, Lottie TGS or WebM video. */
enum class StickerFormat { WEBP, TGS, WEBM }

/** Pure mapping from `TdApi.MessageContent` to [MediaUi], plus formatting helpers. */
object MediaMapper {

    fun map(content: TdApi.MessageContent): MediaUi? = when (content) {
        is TdApi.MessagePhoto -> {
            val sizes = content.photo?.sizes?.takeIf { it.isNotEmpty() } ?: return null
            val full = sizes.maxByOrNull { it.width } ?: return null
            val thumb = pickPhotoSize(sizes, THUMB_MAX_WIDTH) ?: full
            MediaUi.Photo(
                fullFileId = full.photo.id,
                thumbFileId = thumb.photo.id,
                width = full.width,
                height = full.height,
                previewFileIds = sizes
                    .filter { it.photo.id != full.photo.id }
                    .sortedBy { it.width }
                    .map { it.photo.id }
            )
        }
        is TdApi.MessageVideo -> content.video?.let {
            MediaUi.Video(
                it.video.id, it.thumbnail?.file?.id, it.duration, isRound = false,
                mimeType = it.mimeType, fileName = it.fileName,
                width = it.width, height = it.height, sizeBytes = it.video.size
            )
        }
        is TdApi.MessageAnimation -> content.animation?.let {
            val mime = it.mimeType
            if (mime.startsWith("image/", ignoreCase = true)) {
                MediaUi.Gif(
                    fileId = it.animation.id,
                    thumbFileId = it.thumbnail?.file?.id,
                    fileName = it.fileName,
                    sizeBytes = it.animation.size,
                    mimeType = mime,
                    width = it.width,
                    height = it.height
                )
            } else {
                MediaUi.Video(
                    it.animation.id, it.thumbnail?.file?.id, it.duration, isRound = false,
                    mimeType = mime, fileName = it.fileName,
                    width = it.width, height = it.height, isAnimation = true,
                    sizeBytes = it.animation.size
                )
            }
        }
        is TdApi.MessageVideoNote -> content.videoNote?.let {
            MediaUi.Video(
                it.video.id, it.thumbnail?.file?.id, it.duration, isRound = true,
                width = it.length, height = it.length, sizeBytes = it.video.size
            )
        }
        is TdApi.MessageVoiceNote -> content.voiceNote?.let {
            MediaUi.Voice(it.voice.id, it.duration, mimeType = it.mimeType)
        }
        is TdApi.MessageAudio -> content.audio?.let {
            MediaUi.Audio(
                fileId = it.audio.id,
                durationSec = it.duration,
                title = it.title?.takeIf { t -> t.isNotBlank() }
                    ?: it.fileName?.takeIf { n -> n.isNotBlank() },
                mimeType = it.mimeType,
                performer = it.performer?.takeIf { p -> p.isNotBlank() }
            )
        }
        is TdApi.MessageDocument -> content.document?.let {
            val name = it.fileName?.takeIf { n -> n.isNotBlank() } ?: "File"
            if (it.mimeType.equals("image/gif", ignoreCase = true) ||
                name.endsWith(".gif", ignoreCase = true)
            ) {
                MediaUi.Gif(
                    fileId = it.document.id,
                    thumbFileId = it.thumbnail?.file?.id,
                    fileName = name,
                    sizeBytes = it.document.size,
                    mimeType = "image/gif",
                    width = it.thumbnail?.width ?: 0,
                    height = it.thumbnail?.height ?: 0
                )
            } else {
                MediaUi.Document(
                    fileId = it.document.id,
                    fileName = name,
                    sizeBytes = it.document.size,
                    mimeType = it.mimeType,
                    thumbFileId = it.thumbnail?.file?.id
                )
            }
        }
        is TdApi.MessageSticker -> content.sticker?.let { mapSticker(it) } ?: MediaUi.Unsupported
        is TdApi.MessageText -> null
        else -> MediaUi.Unsupported
    }

    fun mapSticker(sticker: TdApi.Sticker): MediaUi? {
        val file = sticker.sticker ?: return null
        val format = when (sticker.format) {
            is TdApi.StickerFormatWebp -> StickerFormat.WEBP
            is TdApi.StickerFormatTgs -> StickerFormat.TGS
            is TdApi.StickerFormatWebm -> StickerFormat.WEBM
            else -> return null
        }
        return MediaUi.Sticker(
            fileId = file.id,
            thumbFileId = sticker.thumbnail?.file?.id,
            format = format,
            width = sticker.width,
            height = sticker.height,
            emoji = sticker.emoji?.takeIf { it.isNotBlank() }
        )
    }

    /** Largest size within [maxWidth], or the smallest size when all exceed it. */
    fun pickPhotoSize(sizes: Array<TdApi.PhotoSize>, maxWidth: Int = THUMB_MAX_WIDTH): TdApi.PhotoSize? {
        if (sizes.isEmpty()) return null
        val within = sizes.filter { it.width <= maxWidth }
        return within.maxByOrNull { it.width } ?: sizes.minByOrNull { it.width }
    }

    fun formatDuration(sec: Int): String {
        val total = sec.coerceAtLeast(0)
        val hours = total / 3600
        val minutes = (total % 3600) / 60
        val seconds = total % 60
        return if (hours > 0) {
            "%d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%d:%02d".format(minutes, seconds)
        }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 1000) return "$bytes B"
        val units = arrayOf("KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var unitIndex = -1
        while (value >= 1000.0 && unitIndex < units.lastIndex) {
            value /= 1000.0
            unitIndex++
        }
        return String.format(Locale.US, "%.1f %s", value, units[unitIndex])
    }

    private const val THUMB_MAX_WIDTH = 720
}
