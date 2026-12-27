package com.nendo.argosy.ui.common

import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.data.model.GameButtonAction

@get:StringRes
val GameButtonAction.labelRes: Int
    get() = when (this) {
        GameButtonAction.PLAY -> R.string.game_buttons_action_play
        GameButtonAction.DETAILS -> R.string.game_buttons_action_details
        GameButtonAction.OPTIONS -> R.string.game_buttons_action_options
        GameButtonAction.FAVORITE -> R.string.game_buttons_action_favorite
        GameButtonAction.ADD_TO_COLLECTION -> R.string.game_buttons_action_add_to_collection
        GameButtonAction.SEARCH -> R.string.game_buttons_action_search
        GameButtonAction.FILTER -> R.string.game_buttons_action_filter
        GameButtonAction.VIEW_SETTINGS -> R.string.game_buttons_action_view_settings
        GameButtonAction.NOTHING -> R.string.game_buttons_action_nothing
    }
