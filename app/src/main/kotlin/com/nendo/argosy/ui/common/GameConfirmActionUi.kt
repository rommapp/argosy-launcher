package com.nendo.argosy.ui.common

import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.data.preferences.GameConfirmAction

@get:StringRes
val GameConfirmAction.labelRes: Int
    get() = when (this) {
        GameConfirmAction.PLAY -> R.string.settings_navigation_game_confirm_play
        GameConfirmAction.DETAILS -> R.string.settings_navigation_game_confirm_details
    }
