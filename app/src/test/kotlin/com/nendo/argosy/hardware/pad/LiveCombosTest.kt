package com.nendo.argosy.hardware.pad

import android.view.KeyEvent
import com.nendo.argosy.hardware.SystemHotkeyConfig
import com.nendo.argosy.hardware.vpad.ComboKind
import com.nendo.argosy.hardware.vpad.EatenCombo
import com.nendo.argosy.hardware.vpad.EatenCombos
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveCombosTest {

    private val select = KeyEvent.KEYCODE_BUTTON_SELECT
    private val start = KeyEvent.KEYCODE_BUTTON_START
    private val a = KeyEvent.KEYCODE_BUTTON_A
    private val b = KeyEvent.KEYCODE_BUTTON_B
    private val l1 = KeyEvent.KEYCODE_BUTTON_L1
    private val r1 = KeyEvent.KEYCODE_BUTTON_R1

    private val swappedPad = "1406:8201:swapped"
    private val plainPad = "1406:8201:plain"
    private val screenshot = listOf(l1, r1, start)

    private fun config(enabled: Boolean = true, swapAB: Boolean = false, withScreenshot: Boolean = false) =
        SystemHotkeyConfig.resolve(
            enabled = enabled,
            customHome = null,
            customBack = null,
            swapAB = swapAB,
            swapStartSelect = false,
            customScreenshot = screenshot.takeIf { withScreenshot }
        )

    private fun resolve(
        systemFor: (String?) -> SystemHotkeyConfig = { config() },
        bound: Boolean = true,
        foreign: Boolean = true,
        padIds: Set<String> = setOf(plainPad),
        inGame: Map<String, List<List<Int>>>? = null
    ) = LiveCombos.resolve(systemFor, bound, foreign, padIds, inGame)

    private val guide = EatenCombo(ComboKind.SINGLE, listOf(KeyEvent.KEYCODE_BUTTON_MODE))
    private val back = EatenCombo(ComboKind.LAST_COMPLETES, listOf(select, b))

    @Test
    fun `over a foreign app the Back combo and guide are live for every pad and Home is not`() {
        val combos = resolve()

        assertEquals(listOf(guide, back), combos.getValue(plainPad))
        assertEquals(listOf(guide, back), combos.getValue(EatenCombos.ANY_CONTROLLER))
        assertTrue(combos.values.flatten().none { it.keyCodes == listOf(select, start) })
    }

    @Test
    fun `over Argosy or a built-in game only the screenshot combo stays live`() {
        val combos = resolve(systemFor = { config(withScreenshot = true) }, foreign = false)

        assertEquals(listOf(EatenCombo(ComboKind.LAST_COMPLETES, screenshot)), combos.getValue(plainPad))
        assertTrue(resolve(foreign = false).values.all { it.isEmpty() })
    }

    @Test
    fun `the overlay combos are live over another app and a built-in game but not over Argosy`() {
        val panel = listOf(select, l1)
        val overlay = EatenCombo(ComboKind.LAST_COMPLETES, panel)
        val withPanel: (String?) -> SystemHotkeyConfig = { config().copy(quickPanelCombo = panel) }

        assertEquals(listOf(overlay, guide, back), resolve(systemFor = withPanel).getValue(plainPad))
        assertEquals(
            listOf(overlay),
            resolve(systemFor = withPanel, foreign = false, inGame = emptyMap()).getValue(plainPad)
        )
        assertTrue(resolve(systemFor = withPanel, foreign = false).values.all { it.isEmpty() })
    }

    @Test
    fun `no system combo is live while the hotkeys are off or the accessibility service is unbound`() {
        assertTrue(resolve(systemFor = { config(enabled = false, withScreenshot = true) }).values.all { it.isEmpty() })
        assertTrue(resolve(systemFor = { config(withScreenshot = true) }, bound = false).values.all { it.isEmpty() })
    }

    @Test
    fun `each pad gets the Back combo of its own profile`() {
        val combos = resolve(
            systemFor = { controllerId -> config(swapAB = controllerId == swappedPad) },
            padIds = setOf(swappedPad, plainPad)
        )

        assertEquals(listOf(guide, EatenCombo(ComboKind.LAST_COMPLETES, listOf(select, a))), combos.getValue(swappedPad))
        assertEquals(listOf(guide, back), combos.getValue(plainPad))
        assertEquals(listOf(guide, back), combos.getValue(EatenCombos.ANY_CONTROLLER))
    }

    @Test
    fun `in-game hotkeys are live only while a built-in session takes them`() {
        assertTrue(resolve(foreign = false).values.all { it.isEmpty() })

        val combos = resolve(
            foreign = false,
            padIds = setOf(plainPad, swappedPad),
            inGame = mapOf(
                swappedPad to listOf(listOf(l1, r1)),
                EatenCombos.ANY_CONTROLLER to listOf(listOf(select, start))
            )
        )

        assertEquals(listOf(EatenCombo(ComboKind.ANY_ORDER, listOf(l1, r1))), combos.getValue(swappedPad))
        assertEquals(listOf(EatenCombo(ComboKind.ANY_ORDER, listOf(select, start))), combos.getValue(plainPad))
        assertEquals(
            listOf(EatenCombo(ComboKind.ANY_ORDER, listOf(select, start))),
            combos.getValue(EatenCombos.ANY_CONTROLLER)
        )
    }

    @Test
    fun `a pad only the in-game hotkeys name still gets the system combos`() {
        val combos = resolve(padIds = emptySet(), inGame = mapOf(swappedPad to listOf(listOf(l1))))

        assertEquals(listOf(guide, back, EatenCombo(ComboKind.ANY_ORDER, listOf(l1))), combos.getValue(swappedPad))
    }

    @Test
    fun `a combo with a key the raw channel cannot carry is left out`() {
        val combos = resolve(
            foreign = false,
            inGame = mapOf(EatenCombos.ANY_CONTROLLER to listOf(listOf(KeyEvent.KEYCODE_BACK, a), listOf(a)))
        )

        assertEquals(listOf(EatenCombo(ComboKind.ANY_ORDER, listOf(a))), combos.getValue(plainPad))
    }
}
