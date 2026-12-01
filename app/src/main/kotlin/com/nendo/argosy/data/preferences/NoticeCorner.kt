package com.nendo.argosy.data.preferences

/**
 * The screen corner notices draw in. [token] is the stored value; start and end follow the
 * layout direction.
 */
enum class NoticeCorner(val token: String, val isTop: Boolean, val isStart: Boolean) {
    TOP_START("top_start", isTop = true, isStart = true),
    TOP_END("top_end", isTop = true, isStart = false),
    BOTTOM_START("bottom_start", isTop = false, isStart = true),
    BOTTOM_END("bottom_end", isTop = false, isStart = false);

    companion object {
        val DEFAULT = BOTTOM_END

        fun fromToken(value: String?): NoticeCorner = entries.firstOrNull { it.token == value } ?: DEFAULT
    }
}
