package com.nendo.argosy.data.preferences

enum class LockScreenStyle {
    STILL_MOSAIC, MOSAIC, GAME_HALL;

    companion object {
        fun fromString(value: String?): LockScreenStyle = entries.find { it.name == value } ?: MOSAIC
    }
}

data class LockScreenSettings(
    val showsArt: Boolean = true,
    val style: LockScreenStyle = LockScreenStyle.MOSAIC
)
