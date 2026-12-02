package com.nendo.argosy.core.notification

const val NOTICE_STACK_DEPTH = 3

/**
 * One card of a notice's image stack, front first. [More] stands for every image past the ones
 * drawn.
 */
sealed interface NoticeStackLayer {
    data class Picture(val image: NoticeImage) : NoticeStackLayer
    data class More(val count: Int) : NoticeStackLayer
}

/**
 * The cards a notice draws for [images], newest first, out of [total] images in all. Up to
 * [NOTICE_STACK_DEPTH] images draw as themselves; past that the front card counts the images not
 * drawn and the two newest stand behind it.
 */
fun noticeStackLayers(images: List<NoticeImage>, total: Int = images.size): List<NoticeStackLayer> {
    val count = maxOf(total, images.size)
    if (count <= NOTICE_STACK_DEPTH) return images.take(NOTICE_STACK_DEPTH).map { NoticeStackLayer.Picture(it) }
    val behind = images.take(NOTICE_STACK_DEPTH - 1).map { NoticeStackLayer.Picture(it) }
    return listOf(NoticeStackLayer.More(count - behind.size)) + behind
}
