package com.nendo.argosy.ui.screens.settings.components

import com.nendo.argosy.core.input.pads.JoyConHalf
import com.nendo.argosy.core.input.pads.JoyConIds
import com.nendo.argosy.core.input.pads.JoyConSide
import com.nendo.argosy.core.input.pads.PadScanCodes
import com.nendo.argosy.core.input.pads.SeatScreens
import com.nendo.argosy.data.repository.InputConfigRepository
import com.nendo.argosy.libretro.ControllerSeating
import com.nendo.argosy.libretro.SeatedPad
import com.nendo.argosy.ui.input.GamepadEvent
import com.nendo.argosy.ui.input.mapKeycodeToGamepadEvent
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JoyConSeatingScreenTest {

    private val left = JoyConHalf(JoyConSide.LEFT, "1406:8198:aa", deviceId = 1)
    private val right = JoyConHalf(JoyConSide.RIGHT, "1406:8199:bb", deviceId = 2)
    private val pairId = JoyConIds.pairOf(left.controllerId, right.controllerId)
    private val halves = setOf(left.controllerId, right.controllerId)
    private val handheld = "8226:12289:own"

    private val repository = mockk<InputConfigRepository>(relaxed = true)
    private val seats = controller(CoroutineScope(Dispatchers.Unconfined))

    private fun controller(scope: CoroutineScope) =
        ControllerSeatController(repository, scope, halvesAmong = { it intersect halves }).also {
            it.open()
            it.onPadsPresent(halves + handheld)
        }

    @After
    fun tearDown() = seats.close()

    private fun ControllerSeatController.press(half: JoyConHalf, scanCode: Int) =
        onJoyConKey(JoyConKey(half, "Joy-Con", scanCode), isDown = true) { mapKeycodeToGamepadEvent(it) }

    private fun press(half: JoyConHalf, scanCode: Int) = seats.press(half, scanCode)

    private fun release(half: JoyConHalf, scanCode: Int) =
        seats.onJoyConKey(JoyConKey(half, "Joy-Con", scanCode), isDown = false) { mapKeycodeToGamepadEvent(it) }

    private fun seatedIds() = seats.state.value.seats.map { it?.controllerId }

    @Test
    fun `L or ZL with R or ZR seats the pair on one seat, in any order`() {
        listOf(PadScanCodes.TL, PadScanCodes.TL2).forEach { shoulder ->
            listOf(PadScanCodes.TR, PadScanCodes.TR2).forEach { otherShoulder ->
                assertEquals(SeatKeyOutcome.NONE, press(left, shoulder))
                assertEquals(SeatKeyOutcome.CLAIMED, press(right, otherShoulder))
                assertEquals(listOf(pairId, null, null, null), seatedIds())
                release(left, shoulder)
                release(right, otherShoulder)
                seats.clearAll()

                press(right, otherShoulder)
                assertEquals(SeatKeyOutcome.CLAIMED, press(left, shoulder))
                assertEquals(listOf(pairId, null, null, null), seatedIds())
                release(left, shoulder)
                release(right, otherShoulder)
                seats.clearAll()
            }
        }
    }

    @Test
    fun `shoulders pressed one after the other seat nobody`() {
        press(left, PadScanCodes.TL)
        release(left, PadScanCodes.TL)

        assertEquals(SeatKeyOutcome.NONE, press(right, PadScanCodes.TR))
        assertEquals(listOf(null, null, null, null), seatedIds())
    }

    @Test
    fun `SL with SR seats either half alone`() {
        assertEquals(SeatKeyOutcome.NONE, press(left, PadScanCodes.TR))
        assertEquals(SeatKeyOutcome.CLAIMED, press(left, PadScanCodes.TR2))
        assertEquals(SeatKeyOutcome.NONE, press(right, PadScanCodes.TL2))
        assertEquals(SeatKeyOutcome.CLAIMED, press(right, PadScanCodes.TL))

        assertEquals(listOf(left.controllerId, right.controllerId, null, null), seatedIds())
    }

    @Test
    fun `both shoulders of one half seat nobody`() {
        press(left, PadScanCodes.TL)

        assertEquals(SeatKeyOutcome.NONE, press(left, PadScanCodes.TL2))
        assertEquals(listOf(null, null, null, null), seatedIds())
    }

    @Test
    fun `A on a loose half does nothing on both sides`() {
        assertEquals(SeatKeyOutcome.NONE, press(right, PadScanCodes.EAST))
        press(left, PadScanCodes.DPAD_DOWN)

        assertEquals(listOf(null, null, null, null), seatedIds())
    }

    @Test
    fun `a pair finishes with the printed A and leaves with B, freeing both halves`() {
        press(left, PadScanCodes.TL)
        press(right, PadScanCodes.TR)
        release(left, PadScanCodes.TL)
        release(right, PadScanCodes.TR)

        assertEquals(SeatKeyOutcome.READY, press(right, PadScanCodes.EAST))
        assertEquals(SeatKeyOutcome.RELEASED, press(right, PadScanCodes.SOUTH))
        assertEquals(setOf(JoyConSide.LEFT, JoyConSide.RIGHT), seats.state.value.looseJoyCons.sides)

        press(left, PadScanCodes.TR)
        assertEquals(SeatKeyOutcome.CLAIMED, press(left, PadScanCodes.TR2))
    }

    @Test
    fun `a sideways left half leaves its seat with its own turned button`() {
        press(left, PadScanCodes.TR)
        press(left, PadScanCodes.TR2)

        assertEquals(SeatKeyOutcome.READY, press(left, PadScanCodes.DPAD_DOWN))
        assertEquals(SeatKeyOutcome.RELEASED, press(left, PadScanCodes.DPAD_LEFT))
        assertEquals(listOf(null, null, null, null), seatedIds())
    }

    @Test
    fun `a seated half can't be taken into a pair`() {
        press(left, PadScanCodes.TR)
        press(left, PadScanCodes.TR2)
        press(left, PadScanCodes.TL)

        assertEquals(SeatKeyOutcome.NONE, press(right, PadScanCodes.TR))
        assertEquals(listOf(left.controllerId, null, null, null), seatedIds())
    }

    @Test
    fun `the player's own A and B swap counts once`() {
        press(left, PadScanCodes.TL)
        press(right, PadScanCodes.TR)
        val swapped = { keyCode: Int -> mapKeycodeToGamepadEvent(keyCode, swapAB = true) }

        assertEquals(
            SeatKeyOutcome.READY,
            seats.onJoyConKey(JoyConKey(right, "Joy-Con", PadScanCodes.SOUTH), isDown = true, eventFor = swapped)
        )
    }

    @Test
    fun `a pair is saved as one controller and asks for no seats next time`() {
        press(left, PadScanCodes.TL)
        press(right, PadScanCodes.TR)

        coVerify { repository.seatController(pairId, JoyConIds.PAIR_NAME, 0) }
        coVerify { repository.setSeatRoster(setOf(pairId, handheld)) }
        val nextLaunch = listOf(SeatedPad(pairId, isBuiltIn = false), SeatedPad(handheld, isBuiltIn = true))
        assertFalse(ControllerSeating.shouldPromptForSeats(nextLaunch, setOf(pairId, handheld)))
        val oneHalf = listOf(SeatedPad(left.controllerId, isBuiltIn = false), SeatedPad(handheld, isBuiltIn = true))
        assertTrue(ControllerSeating.shouldPromptForSeats(oneHalf, setOf(pairId, handheld)))
    }

    @Test
    fun `a pair missing one half is unplugged and loses its seat after the grace`() = runTest {
        val timed = controller(backgroundScope)
        timed.press(left, PadScanCodes.TL)
        timed.press(right, PadScanCodes.TR)

        timed.onPadsPresent(setOf(right.controllerId, handheld))
        assertEquals(setOf(pairId), timed.state.value.unplugged)

        advanceTimeBy(UNPLUG_GRACE_MS + 1)
        runCurrent()
        assertEquals(listOf(null, null, null, null), timed.state.value.seats)
        timed.close()
    }

    @Test
    fun `a pair whose half comes back keeps its seat`() = runTest {
        val timed = controller(backgroundScope)
        timed.press(left, PadScanCodes.TL)
        timed.press(right, PadScanCodes.TR)

        timed.onPadsPresent(setOf(right.controllerId))
        timed.onPadsPresent(setOf(pairId))
        advanceTimeBy(UNPLUG_GRACE_MS + 1)
        runCurrent()

        assertEquals(pairId, timed.state.value.seats.first()?.controllerId)
        timed.close()
    }

    @Test
    fun `the prompt knows which halves wait and whether anything else is connected`() {
        assertTrue(seats.state.value.looseJoyCons.canPair)
        assertFalse(seats.state.value.looseJoyCons.nothingElse)

        press(right, PadScanCodes.TL)
        press(right, PadScanCodes.TL2)
        assertEquals(setOf(JoyConSide.LEFT), seats.state.value.looseJoyCons.sides)

        seats.onPadsPresent(halves)
        assertTrue(seats.state.value.looseJoyCons.nothingElse)
    }

    @Test
    fun `the seat screen counts as open only while the player sees it`() {
        press(right, PadScanCodes.TL)
        seats.onShown(false)
        assertFalse(SeatScreens.open.value)

        seats.onShown(true)
        assertTrue(SeatScreens.open.value)
        press(right, PadScanCodes.TL2)
        assertTrue(seats.state.value.seats.all { it == null })

        seats.close()
        seats.onShown(true)
        assertFalse(SeatScreens.open.value)
    }

    @Test
    fun `the seat screen counts as open only until it closes`() {
        assertTrue(SeatScreens.open.value)

        seats.close()

        assertFalse(SeatScreens.open.value)
    }

    @Test
    fun `other pads still seat with A and see no Joy-Con prompt`() {
        seats.onPadsPresent(setOf(handheld))

        assertEquals(SeatKeyOutcome.CLAIMED, seats.onPadKey(GamepadEvent.Confirm, true, SeatHolder(handheld, "Pad")))
        assertEquals(LooseJoyCons(), seats.state.value.looseJoyCons)
    }
}
