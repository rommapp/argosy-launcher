package com.nendo.argosy.core.notification

import android.os.Bundle

/**
 * A notice with its text already in the user's language, so it can cross into a game slot process
 * or an overlay window that resolves no resources of its own. A bundle carries at most
 * [NOTICE_STACK_DEPTH] of [images]; [imageTotal] keeps the full count across it.
 */
data class ResolvedNotice(
    val title: String,
    val body: String? = null,
    val type: NotificationType = NotificationType.INFO,
    val category: NotificationCategory = NotificationCategory.GENERAL,
    val duration: NotificationDuration = NotificationDuration.SHORT,
    val key: String? = null,
    val images: List<NoticeImage> = emptyList(),
    val accentColor: Int? = null,
    val imageTotal: Int = images.size,
    val milestones: MilestoneNotice? = null
) {
    fun toBundle(): Bundle = Bundle().apply {
        milestones?.let { putAll(it.toBundle()) }
        putString(KEY_TITLE, title)
        putString(KEY_BODY, body)
        putString(KEY_TYPE, type.name)
        putString(KEY_CATEGORY, category.name)
        putString(KEY_DURATION, duration.name)
        putString(KEY_NOTICE_KEY, key)
        accentColor?.let { putInt(KEY_ACCENT_COLOR, it) }
        val sent = images.take(NOTICE_STACK_DEPTH)
        putInt(KEY_IMAGE_COUNT, sent.size)
        putInt(KEY_IMAGE_TOTAL, maxOf(imageTotal, images.size))
        sent.forEachIndexed { index, image -> putImage(index, image) }
    }

    companion object {
        private const val KEY_TITLE = "noticeTitle"
        private const val KEY_BODY = "noticeBody"
        private const val KEY_TYPE = "noticeType"
        private const val KEY_CATEGORY = "noticeCategory"
        private const val KEY_DURATION = "noticeDuration"
        private const val KEY_NOTICE_KEY = "noticeKey"
        private const val KEY_ACCENT_COLOR = "noticeAccentColor"
        private const val KEY_IMAGE_COUNT = "noticeImageCount"
        private const val KEY_IMAGE_TOTAL = "noticeImageTotal"
        private const val KIND_COVER = "cover"
        private const val KIND_AVATAR = "avatar"

        private fun imageKey(index: Int, field: String) = "noticeImage${index}_$field"

        private fun Bundle.putImage(index: Int, image: NoticeImage) {
            when (image) {
                is NoticeImage.Cover -> {
                    putString(imageKey(index, "kind"), KIND_COVER)
                    putString(imageKey(index, "path"), image.path)
                }
                is NoticeImage.Avatar -> {
                    putString(imageKey(index, "kind"), KIND_AVATAR)
                    putString(imageKey(index, "name"), image.avatar.displayName)
                    putString(imageKey(index, "color"), image.avatar.avatarColor)
                    putString(imageKey(index, "png"), image.avatar.pngBase64)
                }
            }
        }

        private fun Bundle.getImage(index: Int): NoticeImage? = when (getString(imageKey(index, "kind"))) {
            KIND_COVER -> getString(imageKey(index, "path"))?.let { NoticeImage.Cover(it) }
            KIND_AVATAR -> getString(imageKey(index, "name"))?.let { name ->
                NoticeImage.Avatar(
                    NoticeAvatar(
                        displayName = name,
                        avatarColor = getString(imageKey(index, "color")),
                        pngBase64 = getString(imageKey(index, "png"))
                    )
                )
            }
            else -> null
        }

        fun fromBundle(bundle: Bundle?): ResolvedNotice? {
            val title = bundle?.getString(KEY_TITLE) ?: return null
            val imageCount = if (bundle.containsKey(KEY_IMAGE_COUNT)) bundle.getInt(KEY_IMAGE_COUNT) else 0
            val images = (0 until imageCount).mapNotNull { bundle.getImage(it) }
            val imageTotal = if (bundle.containsKey(KEY_IMAGE_TOTAL)) bundle.getInt(KEY_IMAGE_TOTAL) else images.size
            return ResolvedNotice(
                title = title,
                body = bundle.getString(KEY_BODY),
                type = enumOr(bundle.getString(KEY_TYPE), NotificationType.INFO),
                category = enumOr(bundle.getString(KEY_CATEGORY), NotificationCategory.GENERAL),
                duration = enumOr(bundle.getString(KEY_DURATION), NotificationDuration.SHORT),
                key = bundle.getString(KEY_NOTICE_KEY),
                images = images,
                accentColor = if (bundle.containsKey(KEY_ACCENT_COLOR)) bundle.getInt(KEY_ACCENT_COLOR) else null,
                imageTotal = maxOf(imageTotal, images.size),
                milestones = MilestoneNotice.fromBundle(bundle)
            )
        }

        private inline fun <reified T : Enum<T>> enumOr(name: String?, fallback: T): T =
            name?.let { runCatching { enumValueOf<T>(it) }.getOrNull() } ?: fallback
    }
}
