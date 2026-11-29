package com.nendo.argosy.ui.common

import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.data.preferences.VideoWallpaperDim
import com.nendo.argosy.data.preferences.VideoWallpaperStyle

@get:StringRes
val VideoWallpaperStyle.labelRes: Int
    get() = when (this) {
        VideoWallpaperStyle.FULL_SCREEN -> R.string.settings_home_screen_video_style_full_screen
        VideoWallpaperStyle.BEHIND_MENU -> R.string.settings_home_screen_video_style_behind_menu
    }

@get:StringRes
val VideoWallpaperDim.labelRes: Int
    get() = when (this) {
        VideoWallpaperDim.LIGHT -> R.string.settings_home_screen_video_dim_light
        VideoWallpaperDim.MEDIUM -> R.string.settings_home_screen_video_dim_medium
        VideoWallpaperDim.STRONG -> R.string.settings_home_screen_video_dim_strong
    }
