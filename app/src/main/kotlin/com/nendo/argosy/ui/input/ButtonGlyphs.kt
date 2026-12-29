package com.nendo.argosy.ui.input

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import com.nendo.argosy.core.input.ActivePad
import com.nendo.argosy.core.input.ControllerDetector
import com.nendo.argosy.core.input.ControllerProfile
import com.nendo.argosy.core.input.DetectedLayout
import com.nendo.argosy.data.preferences.ControlsPreferences
import com.nendo.argosy.data.preferences.UserPreferences
import com.nendo.argosy.ui.components.InputButton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

data class ButtonGlyphSwaps(
    val ab: Boolean,
    val xy: Boolean,
    val startSelect: Boolean
)

enum class ControllerPosition { TOP, LEFT, RIGHT, BOTTOM, MENU_LEFT, MENU_RIGHT }

enum class FaceIcons { POSITION, LETTERS, SHAPES }

/**
 * What is printed on a face button.
 */
enum class FaceMark { A, B, X, Y, CROSS, CIRCLE, SQUARE, TRIANGLE }

/**
 * How button icons draw for the pad in use: [swaps] places each action on the pad, [icons] is the
 * player's icon style, and [nintendo] says which lettering the pad is printed with.
 */
data class ButtonGlyphs(
    val swaps: ButtonGlyphSwaps = ButtonGlyphSwaps(ab = false, xy = false, startSelect = false),
    val icons: FaceIcons = FaceIcons.POSITION,
    val nintendo: Boolean = false
)

val LocalButtonGlyphs = staticCompositionLocalOf { ButtonGlyphs() }

private val POSITIONED_BUTTONS = listOf(
    InputButton.A, InputButton.B, InputButton.X, InputButton.Y, InputButton.START, InputButton.SELECT
)

/**
 * The physical position an intent button sits at under [swaps], or null for a button with no face
 * or menu position. The one home of the swap mapping: glyphs and the controller diagram both read it.
 */
fun InputButton.positionUnder(swaps: ButtonGlyphSwaps): ControllerPosition? = when (this) {
    InputButton.A -> if (swaps.ab) ControllerPosition.RIGHT else ControllerPosition.BOTTOM
    InputButton.B -> if (swaps.ab) ControllerPosition.BOTTOM else ControllerPosition.RIGHT
    InputButton.X -> if (swaps.xy) ControllerPosition.TOP else ControllerPosition.LEFT
    InputButton.Y -> if (swaps.xy) ControllerPosition.LEFT else ControllerPosition.TOP
    InputButton.START -> if (swaps.startSelect) ControllerPosition.MENU_LEFT else ControllerPosition.MENU_RIGHT
    InputButton.SELECT -> if (swaps.startSelect) ControllerPosition.MENU_RIGHT else ControllerPosition.MENU_LEFT
    else -> null
}

fun ControllerPosition.intentButton(swaps: ButtonGlyphSwaps): InputButton =
    POSITIONED_BUTTONS.first { it.positionUnder(swaps) == this }

/**
 * The shape or pad letter printed on the face button at this position, or null for a menu position.
 */
fun ControllerPosition.printedMark(glyphs: ButtonGlyphs): FaceMark? {
    val shapes = glyphs.icons == FaceIcons.SHAPES
    return when (this) {
        ControllerPosition.TOP -> if (shapes) FaceMark.TRIANGLE else if (glyphs.nintendo) FaceMark.X else FaceMark.Y
        ControllerPosition.LEFT -> if (shapes) FaceMark.SQUARE else if (glyphs.nintendo) FaceMark.Y else FaceMark.X
        ControllerPosition.RIGHT -> if (shapes) FaceMark.CIRCLE else if (glyphs.nintendo) FaceMark.A else FaceMark.B
        ControllerPosition.BOTTOM -> if (shapes) FaceMark.CROSS else if (glyphs.nintendo) FaceMark.B else FaceMark.A
        ControllerPosition.MENU_LEFT, ControllerPosition.MENU_RIGHT -> null
    }
}

/**
 * What is printed on the button that performs this action, or null for a button that is not one
 * of the four face buttons.
 */
fun InputButton.printedMark(glyphs: ButtonGlyphs): FaceMark? = positionUnder(glyphs.swaps)?.printedMark(glyphs)

fun ControllerProfile.buttonGlyphs(detected: DetectedLayout?): ButtonGlyphs {
    val nintendo = ControllerDetector.isNintendoLayout(controllerLayout, detected)
    return ButtonGlyphs(
        swaps = ButtonGlyphSwaps(
            ab = nintendo xor swapAB,
            xy = nintendo xor swapXY,
            startSelect = swapStartSelect
        ),
        icons = when (buttonIcons) {
            ControllerProfile.ICONS_LETTERS -> FaceIcons.LETTERS
            ControllerProfile.ICONS_SHAPES -> FaceIcons.SHAPES
            else -> FaceIcons.POSITION
        },
        nintendo = nintendo
    )
}

fun UserPreferences.buttonGlyphs(pad: ActivePad): ButtonGlyphs = controls.buttonGlyphs(pad)

fun ControlsPreferences.buttonGlyphs(pad: ActivePad): ButtonGlyphs =
    controllerProfiles.forController(pad.controllerId).buttonGlyphs(pad.layout)
        .let { if (pad.isTurned) it.copy(icons = FaceIcons.POSITION) else it }

/**
 * Supplies the button glyphs to [content] for a surface that is not hosted inside `ArgosyApp`.
 * [activePad] is the pad that last sent input.
 */
@Composable
fun ProvideButtonGlyphs(
    preferences: Flow<UserPreferences>,
    activePad: StateFlow<ActivePad>,
    content: @Composable () -> Unit
) {
    val prefs by preferences.collectAsState(initial = null)
    val pad by activePad.collectAsState()
    val glyphs = remember(prefs, pad) { prefs?.buttonGlyphs(pad) ?: ButtonGlyphs() }
    CompositionLocalProvider(LocalButtonGlyphs provides glyphs, content = content)
}
