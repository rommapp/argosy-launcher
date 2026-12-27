package com.nendo.argosy.ui.inputtour

import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.core.input.ControllerProfile
import com.nendo.argosy.data.model.GameButtonAction
import com.nendo.argosy.data.model.GameButtonSlot
import com.nendo.argosy.data.model.GameButtonView
import com.nendo.argosy.data.model.GameButtons
import com.nendo.argosy.data.preferences.SelectSwapMode
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.controls.BindingGesture
import com.nendo.argosy.ui.controls.ControlBinding
import com.nendo.argosy.ui.controls.ControlsGuideState
import com.nendo.argosy.ui.controls.combosTo
import com.nendo.argosy.ui.input.GamepadEvent

enum class TourCard { INTRO, FACE_BUTTONS, SHOULDERS, TRIGGERS, QUICK_MENU, QUICK_PANEL }

enum class TourFocus { ICONS, VIEW, PANEL_TOGGLE, BACK, CONTROLS, NEXT }

enum class TourExit { DONE, CONTROLS }

/**
 * Another way to reach a [TourKey]'s job, with its own label when it does a different job.
 */
data class TourAlternate(val binding: ControlBinding, @StringRes val label: Int? = null)

/**
 * One taught job: [buttons] used with [gesture], each of them doing [label].
 */
data class TourKey(
    val buttons: List<InputButton>,
    @StringRes val label: Int,
    val alternates: List<TourAlternate> = emptyList(),
    val gesture: BindingGesture = BindingGesture.PRESS
)

/**
 * What a card teaches under the player's settings. [taught] tints the drawing.
 */
data class TourCardContent(
    val keys: List<TourKey>,
    val taught: Set<InputButton> = keys.flatMap { it.buttons }.toSet()
)

/**
 * A press shown on the drawing and its label. [serial] tells two presses of one button apart.
 */
data class TourPulse(val button: InputButton, val hold: Boolean, val serial: Int)

/**
 * The open tour. [guide] carries the player's settings and the view the Face Buttons card reads;
 * [library] is what the demos play on; [touched] stops the demo loops for good; the demo fields
 * are where each demo stands, and [previewSerial] replays the quick menu or quick panel opening.
 */
data class InputTourState(
    val card: TourCard = TourCard.INTRO,
    val focus: TourFocus = TourFocus.NEXT,
    val cardDirection: Int = 1,
    val buttonIcons: String = ControllerProfile.ICONS_POSITION,
    val guide: ControlsGuideState = ControlsGuideState(),
    val quickPanelInEmulators: Boolean = false,
    val accessibilityServiceOn: Boolean = true,
    val library: TourLibrary = TourLibrary(),
    val pulse: TourPulse? = null,
    val touched: Boolean = false,
    val section: Int = 0,
    val sectionDirection: Int = 0,
    val listRow: Int = 0,
    val tab: Int = SAMPLE_TAB_START,
    val previewSerial: Int = 0
) {
    /**
     * The card's own controls above the footer, top to bottom.
     */
    val rows: List<TourFocus>
        get() = when (card) {
            TourCard.FACE_BUTTONS -> listOf(TourFocus.ICONS, TourFocus.VIEW)
            TourCard.QUICK_PANEL -> listOf(TourFocus.PANEL_TOGGLE)
            TourCard.INTRO, TourCard.SHOULDERS, TourCard.TRIGGERS, TourCard.QUICK_MENU -> emptyList()
        }

    val focusables: List<TourFocus>
        get() = rows + footer

    val footer: List<TourFocus>
        get() = buildList {
            if (card != TourCard.INTRO) add(TourFocus.BACK)
            if (isLastCard) add(TourFocus.CONTROLS)
            add(TourFocus.NEXT)
        }

    val isLastCard: Boolean get() = card == TourCard.entries.last()

    val panelServiceOff: Boolean get() = quickPanelInEmulators && !accessibilityServiceOn
}

internal const val TOUR_LIST_PAGE = 6
internal const val SAMPLE_TAB_START = 2

/**
 * The section a strip of [count] sections opens on: the middle one, rounded down, so pills show
 * on both sides once there are three or more.
 */
internal fun stripStartSection(count: Int): Int = (count - 1).coerceAtLeast(0) / 2

/**
 * The buttons the intro card lights: the face cluster, both shoulders, both triggers and both
 * stick clicks.
 */
val INTRO_LIT: Set<InputButton> = setOf(
    InputButton.A, InputButton.B, InputButton.X, InputButton.Y,
    InputButton.LB, InputButton.RB, InputButton.LT, InputButton.RT,
    InputButton.LEFT_STICK_CLICK, InputButton.RIGHT_STICK_CLICK
)

/**
 * The intro's first paragraph under the player's Quick Navigation setting. Its two placeholders are
 * the A and B glyphs, in [INTRO_ACTION_GLYPHS] order.
 */
@StringRes
fun introActionsRes(quickNavigation: Boolean): Int =
    if (quickNavigation) R.string.input_tour_intro_actions_quick_nav else R.string.input_tour_intro_actions

val INTRO_ACTION_GLYPHS: List<InputButton> = listOf(InputButton.A, InputButton.B)

/**
 * The card a lit button on the intro opens, or null for a button the intro does not light.
 */
fun introTarget(button: InputButton): TourCard? = when (button) {
    InputButton.A, InputButton.B, InputButton.X, InputButton.Y -> TourCard.FACE_BUTTONS
    InputButton.LB, InputButton.RB -> TourCard.SHOULDERS
    InputButton.LT, InputButton.RT -> TourCard.TRIGGERS
    InputButton.LEFT_STICK_CLICK -> TourCard.QUICK_MENU
    InputButton.RIGHT_STICK_CLICK -> TourCard.QUICK_PANEL
    else -> null
}

/**
 * The choices of the Face Buttons view pill in order: the global table, then each view of games.
 */
val TOUR_VIEWS: List<GameButtonView?> =
    listOf<GameButtonView?>(null) + GameButtonView.entries.filter { it != GameButtonView.MEDIA }

/**
 * The cards the counter numbers, in order. The intro is not one of them.
 */
val TOUR_PAGES: List<TourCard> = TourCard.entries.filter { it != TourCard.INTRO }

/**
 * This card's number on the counter, from 1, or null for the intro.
 */
val TourCard.pageNumber: Int?
    get() = TOUR_PAGES.indexOf(this).takeIf { it >= 0 }?.plus(1)

private val FACE_SLOTS: List<Pair<InputButton, Pair<GameButtonSlot, GameButtonSlot?>>> = listOf(
    InputButton.Y to (GameButtons.Y_PRESS to GameButtons.Y_HOLD),
    InputButton.A to (GameButtons.A_PRESS to GameButtons.A_HOLD),
    InputButton.X to (GameButtons.X_PRESS to GameButtons.X_HOLD),
    InputButton.SELECT to (GameButtons.SELECT_PRESS to null)
)

/**
 * What [card] teaches under [guide]. [selectSwap] is the Select gesture that swaps the screens,
 * or null on a device with one screen; a Select tap that swaps screens leaves Select out.
 */
fun tourCardContent(card: TourCard, guide: ControlsGuideState, selectSwap: SelectSwapMode?): TourCardContent =
    when (card) {
        TourCard.INTRO -> TourCardContent(keys = emptyList(), taught = INTRO_LIT)
        TourCard.FACE_BUTTONS -> faceContent(guide, selectSwap)
        TourCard.SHOULDERS -> TourCardContent(
            keys = if (guide.quickNavigation) {
                listOf(
                    TourKey(listOf(InputButton.LB), R.string.input_tour_shoulders_previous_page),
                    TourKey(listOf(InputButton.RB), R.string.input_tour_shoulders_next_page)
                )
            } else {
                listOf(
                    TourKey(listOf(InputButton.LB), R.string.input_tour_shoulders_previous),
                    TourKey(listOf(InputButton.RB), R.string.input_tour_shoulders_next)
                )
            }
        )
        TourCard.TRIGGERS -> TourCardContent(
            keys = if (guide.quickNavigation) {
                listOf(
                    TourKey(listOf(InputButton.LT), R.string.input_tour_triggers_previous_section),
                    TourKey(listOf(InputButton.RT), R.string.input_tour_triggers_next_section),
                    TourKey(listOf(InputButton.RIGHT_STICK_VERTICAL), R.string.input_tour_triggers_stick_jump)
                )
            } else {
                listOf(
                    TourKey(listOf(InputButton.LT), R.string.input_tour_triggers_back),
                    TourKey(listOf(InputButton.RT), R.string.input_tour_triggers_ahead)
                )
            }
        )
        TourCard.QUICK_MENU -> TourCardContent(
            keys = listOf(
                TourKey(
                    listOf(InputButton.LEFT_STICK_CLICK),
                    R.string.input_tour_menu_open,
                    combosTo(GamepadEvent.LeftStickClick, guide).map { TourAlternate(it) }
                ),
                TourKey(listOf(InputButton.LB, InputButton.RB), R.string.input_tour_menu_change_tab)
            )
        )
        TourCard.QUICK_PANEL -> TourCardContent(
            keys = listOf(
                TourKey(
                    listOf(InputButton.RIGHT_STICK_CLICK),
                    R.string.input_tour_panel_open,
                    combosTo(GamepadEvent.RightStickClick, guide).map { TourAlternate(it) } +
                        TourAlternate(ControlBinding(listOf(InputButton.B), BindingGesture.HOLD))
                )
            ),
            taught = setOf(InputButton.RIGHT_STICK_CLICK, InputButton.B)
        )
    }

private fun faceContent(guide: ControlsGuideState, selectSwap: SelectSwapMode?): TourCardContent {
    val table = guide.buttons
    val gameKeys = FACE_SLOTS
        .filterNot { (button, _) -> button == InputButton.SELECT && selectSwap == SelectSwapMode.TAP }
        .mapNotNull { (button, slots) ->
            val (press, hold) = slots
            val action = table.actionFor(press, guide.view)
            if (action == GameButtonAction.NOTHING) return@mapNotNull null
            val held = hold?.let { table.actionFor(it, guide.view) }?.takeIf { it != GameButtonAction.NOTHING }
            TourKey(
                buttons = listOf(button),
                label = action.labelRes,
                alternates = listOfNotNull(
                    held?.let { TourAlternate(ControlBinding(listOf(button), BindingGesture.HOLD), it.labelRes) }
                )
            )
        }
    val back = TourKey(
        buttons = listOf(InputButton.B),
        label = R.string.input_tour_face_back,
        alternates = listOf(
            TourAlternate(ControlBinding(listOf(InputButton.B), BindingGesture.HOLD), R.string.input_tour_face_hold_back)
        )
    )
    return TourCardContent(keys = gameKeys + back)
}
