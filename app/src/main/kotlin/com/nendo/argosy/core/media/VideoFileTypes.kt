package com.nendo.argosy.core.media

import java.util.Locale

/**
 * The moving-picture files a tile or a page backdrop can be pointed at on this device.
 *
 * [VIDEO_EXTENSIONS] are containers the video player decodes. [ANIMATED_IMAGE_EXTENSIONS] are
 * looping animations drawn by the image loader; the video player cannot decode them.
 */
object VideoFileTypes {
    val VIDEO_EXTENSIONS: Set<String> = setOf(
        "mp4",
        "m4v",
        "mkv",
        "webm",
        "mov",
        "avi"
    )

    val ANIMATED_IMAGE_EXTENSIONS: Set<String> = setOf("gif")

    val EXTENSIONS: Set<String> = VIDEO_EXTENSIONS + ANIMATED_IMAGE_EXTENSIONS

    fun isAnimatedImage(path: String): Boolean = extensionOf(path) in ANIMATED_IMAGE_EXTENSIONS

    fun isVideoContainer(path: String): Boolean = extensionOf(path) in VIDEO_EXTENSIONS

    private fun extensionOf(path: String): String =
        path.substringAfterLast('.', "").lowercase(Locale.ROOT)
}
