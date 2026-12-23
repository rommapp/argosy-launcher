package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.data.model.GameButton
import com.nendo.argosy.data.model.GameButtonGesture
import com.nendo.argosy.data.model.GameButtonSlot
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.ControlsState
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.routeMoveFocus
import com.nendo.argosy.ui.screens.settings.routeTouchFocus
import io.mockk.confirmVerified
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class GameButtonsSectionListTest {

    @get:Rule
    val viewModelScopeRule = ViewModelScopeRule()

    private val faceButtons = mapOf(
        "gameButtonA" to GameButton.A,
        "gameButtonX" to GameButton.X,
        "gameButtonY" to GameButton.Y
    )

    private fun row(key: String, gesture: GameButtonGesture = GameButtonGesture.PRESS) = SectionListHarness(
        SettingsSection.GAME_BUTTONS,
        gameButtonsSettings,
        key,
        SettingsUiState(controls = ControlsState(gameButtonsGesture = gesture)),
        parent = SettingsSection.NAVIGATION
    )

    @Test
    fun `there is one focusable row per button and nothing else`() {
        val ui = SettingsUiState()

        assertEquals(faceButtons.keys.toList() + "gameButtonSelect", gameButtonsSettings.visibleKeys(ui))
        assertEquals(gameButtonsSettings.visibleKeys(ui), gameButtonsSettings.focusableKeys(ui))
    }

    @Test
    fun `A opens the picker of the focused half`() {
        faceButtons.forEach { (key, button) ->
            GameButtonGesture.entries.forEach { gesture ->
                row(key, gesture).confirms(openListResult) {
                    verify(exactly = 1) { controls.openGameButtonsPicker(GameButtonSlot(button, gesture)) }
                }
            }
        }
    }

    @Test
    fun `select has only its press half, whatever half is remembered`() {
        GameButtonGesture.entries.forEach { gesture ->
            row("gameButtonSelect", gesture).confirms(openListResult) {
                verify(exactly = 1) {
                    controls.openGameButtonsPicker(GameButtonSlot(GameButton.SELECT, GameButtonGesture.PRESS))
                }
            }
            val focused = row("gameButtonSelect", gesture)
            assertEquals(boundaryResult, focused.handler.onRight())
            confirmVerified(focused.controls)
        }
    }

    @Test
    fun `Left and Right move between the halves and stop at the last`() {
        faceButtons.keys.forEach { key ->
            val toHold = row(key)
            assertEquals(key, InputResult.HANDLED, toHold.handler.onRight())
            verify(exactly = 1) { toHold.controls.setGameButtonsGesture(GameButtonGesture.HOLD) }

            val toPress = row(key, GameButtonGesture.HOLD)
            assertEquals(key, InputResult.HANDLED, toPress.handler.onLeft())
            verify(exactly = 1) { toPress.controls.setGameButtonsGesture(GameButtonGesture.PRESS) }

            val atEnd = row(key, GameButtonGesture.HOLD)
            assertEquals(key, boundaryResult, atEnd.handler.onRight())
            confirmVerified(atEnd.controls)
        }
    }

    @Test
    fun `moving or tapping to another row returns to the press half`() {
        val moved = row("gameButtonA", GameButtonGesture.HOLD)
        routeMoveFocus(moved.vm, 1)
        assertEquals(1, moved.state.value.focusedIndex)
        verify(exactly = 1) { moved.controls.setGameButtonsGesture(GameButtonGesture.PRESS) }

        val tapped = row("gameButtonA", GameButtonGesture.HOLD)
        routeTouchFocus(tapped.vm, 2)
        assertEquals(2, tapped.state.value.focusedIndex)
        verify(exactly = 1) { tapped.controls.setGameButtonsGesture(GameButtonGesture.PRESS) }
    }

    @Test
    fun `a group jump past either end is swallowed`() {
        row("gameButtonA").swallowsGroupJumpsPastTheEnds()
    }
}
