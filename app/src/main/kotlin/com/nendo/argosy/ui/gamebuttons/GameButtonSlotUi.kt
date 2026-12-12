package com.nendo.argosy.ui.gamebuttons

import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.data.model.GameButton
import com.nendo.argosy.data.model.GameButtonAction
import com.nendo.argosy.data.model.GameButtonGesture
import com.nendo.argosy.data.model.GameButtonSlot
import com.nendo.argosy.data.model.GameButtonView
import com.nendo.argosy.data.model.GameButtons
import com.nendo.argosy.ui.components.InputButton

@get:StringRes
val GameButton.labelRes: Int
    get() = when (this) {
        GameButton.A -> R.string.game_buttons_slot_a
        GameButton.X -> R.string.game_buttons_slot_x
        GameButton.Y -> R.string.game_buttons_slot_y
        GameButton.SELECT -> R.string.game_buttons_slot_select
    }

val GameButton.glyph: InputButton
    get() = when (this) {
        GameButton.A -> InputButton.A
        GameButton.X -> InputButton.X
        GameButton.Y -> InputButton.Y
        GameButton.SELECT -> InputButton.SELECT
    }

/**
 * Names a slot, as in "Press A". Takes the button's label as its argument.
 */
@get:StringRes
val GameButtonGesture.slotNameRes: Int
    get() = when (this) {
        GameButtonGesture.PRESS -> R.string.game_buttons_picker_title_press
        GameButtonGesture.HOLD -> R.string.game_buttons_picker_title_hold
    }

/**
 * Why the table refuses [action] on [slot].
 */
@StringRes
fun gameButtonRefusalRes(slot: GameButtonSlot, action: GameButtonAction?): Int =
    if (slot == GameButtons.A_PRESS && action == GameButtonAction.NOTHING) {
        R.string.game_buttons_picker_refused_a_press
    } else {
        R.string.game_buttons_picker_refused_options
    }

@get:StringRes
val GameButtonView.buttonsTitleRes: Int
    get() = when (this) {
        GameButtonView.HOME -> R.string.game_buttons_view_title_home
        GameButtonView.LIBRARY -> R.string.game_buttons_view_title_library
        GameButtonView.COLLECTIONS -> R.string.game_buttons_view_title_collections
    }
