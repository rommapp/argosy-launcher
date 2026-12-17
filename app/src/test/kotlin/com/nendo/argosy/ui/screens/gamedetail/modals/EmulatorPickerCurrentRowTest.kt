package com.nendo.argosy.ui.screens.gamedetail.modals

import com.nendo.argosy.data.emulator.InstalledEmulator
import com.nendo.argosy.data.emulator.definitions.BundledEmulatorDefinitions
import org.junit.Assert.assertEquals
import org.junit.Test

class EmulatorPickerCurrentRowTest {

    private val bundled = BundledEmulatorDefinitions.layer()
    private val edenNx2 = bundled.emulatorsById.getValue("eden_nx2")
    private val edenDuo = bundled.emulatorsById.getValue("eden_duo")
    private val installed = listOf(InstalledEmulator(edenNx2, "1.0", 1), InstalledEmulator(edenDuo, "0.3.54", 1))

    @Test
    fun `the platform default is row zero`() {
        assertEquals(0, emulatorPickerCurrentRow(installed, null))
    }

    @Test
    fun `an installed emulator is its row after the default`() {
        assertEquals(1, emulatorPickerCurrentRow(installed, edenNx2.displayName))
        assertEquals(2, emulatorPickerCurrentRow(installed, edenDuo.displayName))
    }

    @Test
    fun `a name no installed emulator carries is the other app row`() {
        assertEquals(3, emulatorPickerCurrentRow(installed, "Some Other App"))
        assertEquals(1, emulatorPickerCurrentRow(emptyList(), "Some Other App"))
    }
}
