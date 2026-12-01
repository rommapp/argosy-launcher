package com.nendo.argosy.ui.screens.settings

import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.InstalledEmulator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EmulatorPickerLayoutTest {

    private val edenNx2 = EmulatorRegistry.getById("eden_nx2")!!
    private val edenDuo = EmulatorRegistry.getById("eden_duo")!!

    private fun info(installed: List<InstalledEmulator>, downloadable: List<com.nendo.argosy.data.emulator.EmulatorDef>) =
        EmulatorPickerInfo(
            platformId = 32,
            platformSlug = "switch2",
            platformName = "Switch 2",
            installedEmulators = installed,
            downloadableEmulators = downloadable,
            selectedEmulatorName = null
        )

    @Test
    fun `with nothing installed the downloads start at the top and other app comes last`() {
        val before = info(emptyList(), listOf(edenNx2, edenDuo))

        assertEquals(0, pickerDownloadBaseIndex(before))
        assertEquals(3, pickerItemCount(before))
        assertEquals("eden_duo", pickerEmulatorIdAt(before, 1))
        assertNull(pickerEmulatorIdAt(before, 2))
    }

    @Test
    fun `an emulator keeps focus when it moves from downloads to installed`() {
        val before = info(emptyList(), listOf(edenNx2, edenDuo))
        val after = info(listOf(InstalledEmulator(edenDuo, "0.3.54", 1)), listOf(edenNx2))
        val focused = pickerEmulatorIdAt(before, 1)!!

        assertEquals(1, pickerIndexOf(after, focused))
        assertEquals(2, pickerDownloadBaseIndex(after))
        assertEquals("eden_nx2", pickerEmulatorIdAt(after, 2))
        assertNull(pickerEmulatorIdAt(after, 0))
        assertNull(pickerIndexOf(after, "eden"))
    }
}
