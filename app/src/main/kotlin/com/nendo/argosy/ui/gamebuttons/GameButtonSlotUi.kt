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
import com.nendo.argosy.ui.input.ButtonGlyphs
import com.nendo.argosy.ui.input.FaceMark
import com.nendo.argosy.ui.input.printedMark

/**
 * What is printed on the controller button this slot answers to under [glyphs].
 */
@StringRes
fun GameButton.labelRes(glyphs: ButtonGlyphs): Int = when (glyph.printedMark(glyphs)) {
    FaceMark.A -> R.string.game_buttons_slot_a
    FaceMark.B -> R.string.game_buttons_slot_b
    FaceMark.X -> R.string.game_buttons_slot_x
    FaceMark.Y -> R.string.game_buttons_slot_y
    FaceMark.CROSS -> R.string.game_buttons_slot_cross
    FaceMark.CIRCLE -> R.string.game_buttons_slot_circle
    FaceMark.SQUARE -> R.string.game_buttons_slot_square
    FaceMark.TRIANGLE -> R.string.game_buttons_slot_triangle
    null -> if (glyphs.swaps.startSelect) R.string.game_buttons_slot_start else R.string.game_buttons_slot_select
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

/**
 * Names the screens that have [action], or null when every game list has it.
 */
@StringRes
fun gameButtonScopeRes(action: GameButtonAction): Int? = when (action) {
    GameButtonAction.SEARCH -> R.string.game_buttons_scope_search
    GameButtonAction.FILTER -> R.string.game_buttons_scope_filter
    GameButtonAction.VIEW_SETTINGS -> R.string.game_buttons_scope_view_settings
    else -> null
}

/**
 * The line under [action] in the picker for [view] alone: where it runs, when some of the screens
 * [view] covers do not have it.
 */
@StringRes
fun viewChoiceNoteRes(view: GameButtonView, action: GameButtonAction): Int? =
    gameButtonScopeRes(action).takeIf { view == GameButtonView.COLLECTIONS && action == GameButtonAction.FILTER }

/**
 * The line under [action] in the picker for every screen: the screens that have it, or why the
 * table refuses it on [slot].
 */
@StringRes
fun globalChoiceNoteRes(buttons: GameButtons, slot: GameButtonSlot, action: GameButtonAction): Int? {
    val refused = action != buttons.globalAction(slot) && buttons.withGlobal(slot, action) == null
    val scope = gameButtonScopeRes(action)
    return if (refused && (scope == null || slot != GameButtons.A_PRESS)) gameButtonRefusalRes(slot, action) else scope
}

@get:StringRes
val GameButtonView.buttonsTitleRes: Int
    get() = when (this) {
        GameButtonView.HOME -> R.string.game_buttons_view_title_home
        GameButtonView.LIBRARY -> R.string.game_buttons_view_title_library
        GameButtonView.COLLECTIONS -> R.string.game_buttons_view_title_collections
        GameButtonView.MEDIA -> R.string.game_buttons_view_title_media
    }
