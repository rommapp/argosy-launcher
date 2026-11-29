package com.nendo.argosy.data.preferences

enum class VideoWallpaperStyle {
    FULL_SCREEN, BEHIND_MENU, FRAMED;

    companion object {
        fun fromString(value: String?): VideoWallpaperStyle =
            entries.find { it.name == value } ?: FULL_SCREEN
    }
}

enum class VideoWallpaperFrame {
    CLEAN, TILTED;

    companion object {
        fun fromString(value: String?): VideoWallpaperFrame =
            entries.find { it.name == value } ?: CLEAN
    }
}

enum class VideoWallpaperDim(val alpha: Float) {
    LIGHT(0.25f), MEDIUM(0.45f), STRONG(0.65f);

    companion object {
        fun fromString(value: String?): VideoWallpaperDim =
            entries.find { it.name == value } ?: MEDIUM
    }
}
