package com.nendo.argosy.core.notification

/**
 * One picture on a notice: a game's cover or a person's avatar. A notice carries them newest
 * first; hosts stack them as [noticeStackLayers] lays out.
 */
sealed interface NoticeImage {
    data class Cover(val path: String) : NoticeImage
    data class Avatar(val avatar: NoticeAvatar) : NoticeImage

    companion object {
        fun coverOf(path: String?): List<NoticeImage> = listOfNotNull(path?.let(::Cover))
    }
}
