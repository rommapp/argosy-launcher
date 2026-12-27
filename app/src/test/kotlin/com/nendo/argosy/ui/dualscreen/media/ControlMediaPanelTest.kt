package com.nendo.argosy.ui.dualscreen.media

import com.nendo.argosy.DualScreenManager
import com.nendo.argosy.ui.dualscreen.PresentationSlot
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ControlMediaPanelTest {

    private val upper = 0
    private val lower = 4

    private fun shown(itemId: String? = "film", here: Int? = lower, player: Int? = upper, locked: Boolean = false) =
        launcherShowsMediaPanel(itemId, here, player, locked)

    @Test
    fun `the launcher gives way only to a video on another screen`() {
        assertTrue(shown())
        assertFalse(shown(here = upper))
        assertFalse(shown(player = null))
        assertFalse(shown(itemId = null))
    }

    @Test
    fun `locked player controls leave the launcher in view`() {
        assertFalse(shown(locked = true))
    }

    @Test
    fun `presses go to the player from whichever screen shows its details`() {
        val panelItem = MutableStateFlow<String?>("film")
        val locked = MutableStateFlow(false)
        val manager = mockk<DualScreenManager> {
            every { mediaPlayerControlsLocked } returns locked
            every { mediaPanelItemId } returns panelItem
            every { mediaPlayerDisplayId } returns upper
            every { emulatorDisplay } returns MutableStateFlow(null)
            every { presentationSlot } returns MutableStateFlow(PresentationSlot.MediaPlayback("film"))
        }

        assertTrue(manager.mediaPanelTakesPresses(lower, hostsLauncher = true))
        assertTrue(manager.mediaPanelTakesPresses(lower, hostsLauncher = false))
        assertFalse(manager.mediaPanelTakesPresses(upper, hostsLauncher = false))

        locked.value = true
        assertFalse(manager.mediaPanelTakesPresses(lower, hostsLauncher = true))
        locked.value = false
        panelItem.value = null
        assertFalse(manager.mediaPanelTakesPresses(lower, hostsLauncher = true))
    }
}
