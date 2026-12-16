package com.nendo.argosy.ui.gamebuttons

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.model.GameButton
import com.nendo.argosy.data.model.GameButtonAction
import com.nendo.argosy.data.model.GameButtonGesture
import com.nendo.argosy.data.model.GameButtonSlot
import com.nendo.argosy.data.model.GameButtonView
import com.nendo.argosy.data.model.GameButtons
import com.nendo.argosy.data.preferences.ControlsPreferencesRepository
import com.nendo.argosy.data.preferences.UserPreferencesRepository
import com.nendo.argosy.ui.input.InputResult
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameButtonOverridesControllerTest {

    private val yPress = GameButtonSlot(GameButton.Y, GameButtonGesture.PRESS)
    private val selectPress = GameButtonSlot(GameButton.SELECT, GameButtonGesture.PRESS)

    private val preferences = mockk<UserPreferencesRepository>(relaxed = true) {
        every { gameButtons } returns GameButtons()
    }

    private val controlsPreferences = mockk<ControlsPreferencesRepository>(relaxed = true)

    private val controller = GameButtonOverridesController(
        GameButtonView.LIBRARY,
        CoroutineScope(Dispatchers.Unconfined),
        preferences,
        controlsPreferences
    )

    private fun rowOf(slot: GameButtonSlot) = GameButtonSlot.ALL.indexOf(slot)

    @Test
    fun `every slot starts on the same as everywhere`() {
        controller.open()
        controller.openPicker(rowOf(yPress))

        assertNull(controller.state.value!!.overrideOf(yPress))
        assertEquals(0, controller.state.value!!.pickerIndex)
        assertNull(controller.state.value!!.choices.first())
    }

    @Test
    fun `a pick changes this view alone, is stored and closes the picker`() {
        val expected = GameButtons().withOverride(GameButtonView.LIBRARY, yPress, GameButtonAction.FILTER)!!
        controller.open()
        controller.openPicker(rowOf(yPress))

        assertTrue(controller.pick(GameButtonAction.FILTER))

        assertFalse(controller.state.value!!.picking)
        assertEquals(expected, controller.state.value!!.buttons)
        assertEquals(GameButtonAction.DETAILS, expected.actionFor(yPress, GameButtonView.HOME))
        coVerify(exactly = 1) { controlsPreferences.setGameButtons(expected) }
    }

    @Test
    fun `picking the same as everywhere drops the override`() {
        every { preferences.gameButtons } returns
            GameButtons().withOverride(GameButtonView.LIBRARY, yPress, GameButtonAction.FILTER)!!
        controller.open()
        controller.openPicker(rowOf(yPress))

        assertTrue(controller.pick(null))

        assertEquals(GameButtons(), controller.state.value!!.buttons)
    }

    @Test
    fun `the last options slot refuses another action and the cursor skips it`() {
        controller.open()
        controller.openPicker(rowOf(selectPress))
        val state = controller.state.value!!

        assertFalse(controller.pick(GameButtonAction.FAVORITE))
        assertTrue(controller.state.value!!.picking)
        assertEquals(listOf(null, GameButtonAction.OPTIONS), state.choices.filter(state::isAllowed))

        controller.input.onDown()
        assertEquals(GameButtonAction.OPTIONS, controller.state.value!!.let { it.choices[it.pickerIndex] })
        coVerify(exactly = 0) { controlsPreferences.setGameButtons(any()) }
    }

    @Test
    fun `the row cursor stops at either end with the boundary sound`() {
        controller.open()

        assertEquals(InputResult.handled(SoundType.BOUNDARY), controller.input.onUp())
        assertEquals(0, controller.state.value!!.row)
        assertEquals(InputResult.HANDLED, controller.input.onDown())
        assertEquals(1, controller.state.value!!.row)
        repeat(GameButtonSlot.ALL.size) { controller.input.onDown() }
        assertEquals(GameButtonSlot.ALL.lastIndex, controller.state.value!!.row)
        assertEquals(InputResult.handled(SoundType.BOUNDARY), controller.input.onDown())
    }

    @Test
    fun `moving on a closed page is swallowed and opens nothing`() {
        assertEquals(InputResult.HANDLED, controller.input.onDown())
        assertNull(controller.state.value)
    }

    @Test
    fun `back leaves the picker before the page, and start leaves both to the app`() {
        controller.open()
        controller.input.onConfirm()
        assertTrue(controller.state.value!!.picking)

        controller.input.onBack()
        assertFalse(controller.state.value!!.picking)
        controller.input.onBack()
        assertNull(controller.state.value)

        controller.open()
        assertEquals(InputResult.UNHANDLED, controller.input.onMenu())
        assertNull(controller.state.value)
    }

    @Test
    fun `hints name the x and y presses of the view and leave out a button that does nothing`() {
        val xPress = GameButtonSlot(GameButton.X, GameButtonGesture.PRESS)
        val buttons = GameButtons()
            .withOverride(GameButtonView.LIBRARY, yPress, GameButtonAction.FILTER)!!
            .withOverride(GameButtonView.HOME, xPress, GameButtonAction.NOTHING)!!
            .withGlobal(xPress, GameButtonAction.ADD_TO_COLLECTION)!!

        assertEquals(
            listOf(GameButton.X to GameButtonAction.ADD_TO_COLLECTION, GameButton.Y to GameButtonAction.FILTER),
            hintedGameButtons(buttons, GameButtonView.LIBRARY)
        )
        assertEquals(
            listOf(GameButton.Y to GameButtonAction.DETAILS),
            hintedGameButtons(buttons, GameButtonView.HOME)
        )
        assertEquals(
            listOf(GameButton.X to GameButtonAction.ADD_TO_COLLECTION, GameButton.Y to GameButtonAction.DETAILS),
            hintedGameButtons(buttons, null)
        )
    }
}
