package com.nendo.argosy.core.media

import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File

enum class MediaFileCheck { USABLE, UNREADABLE, UNSUPPORTED_VIDEO }

/**
 * Whether a file picked for a tile or a backdrop can be shown on this device. A video container
 * whose video track the platform can read also needs a decoder for that track; a container the
 * platform cannot parse is left to the player. Every other file only needs to be readable.
 * Blocking; call off the main thread.
 */
object MediaFileProbe {
    fun check(path: String): MediaFileCheck {
        if (!isReadable(path)) return MediaFileCheck.UNREADABLE
        if (!VideoFileTypes.isVideoContainer(path)) return MediaFileCheck.USABLE
        val format = videoTrackFormat(path) ?: return MediaFileCheck.USABLE
        val decoder = runCatching {
            MediaCodecList(MediaCodecList.REGULAR_CODECS).findDecoderForFormat(format)
        }.getOrNull()
        return if (decoder != null) MediaFileCheck.USABLE else MediaFileCheck.UNSUPPORTED_VIDEO
    }

    fun isReadable(path: String): Boolean = runCatching {
        val file = File(path)
        file.isFile && file.canRead() && file.length() > 0L
    }.getOrDefault(false)

    private fun videoTrackFormat(path: String): MediaFormat? {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(path)
            (0 until extractor.trackCount)
                .map(extractor::getTrackFormat)
                .firstOrNull { it.getString(MediaFormat.KEY_MIME)?.startsWith(VIDEO_MIME_PREFIX) == true }
        } catch (_: Exception) {
            null
        } finally {
            extractor.release()
        }
    }

    private const val VIDEO_MIME_PREFIX = "video/"
}
