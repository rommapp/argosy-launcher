package com.nendo.argosy.core.notification

/**
 * The person a notice is about, drawn as their avatar in place of the launcher's mark.
 * [avatarColor] is a hex color string; [pngBase64] is the raster avatar when they have one.
 */
data class NoticeAvatar(
    val displayName: String,
    val avatarColor: String?,
    val pngBase64: String? = null
)
