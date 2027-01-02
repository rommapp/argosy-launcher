package com.nendo.argosy.libretro.slot

import com.nendo.argosy.data.emulator.PlaySessionTracker
import com.nendo.argosy.ui.components.overlay.OverlayLiveSource
import com.nendo.argosy.ui.quickpanel.QuickPanelOverlay
import com.nendo.argosy.ui.screens.running.ResumeOverlay
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val DISPLAY = 0
private const val GAME = "slot:1"
private const val OTHER_GAME = "slot:2"

class GameOverlaysTest {

    private var canOpen = true
    private var readings: OverlayLiveSource? = null
    private val closePanel = mutableListOf<() -> Unit>()
    private val answers = mutableListOf<Boolean>()

    private val quickPanel = mockk<QuickPanelOverlay> {
        every { isOpen } answers { MutableStateFlow(closePanel.isNotEmpty()) }
        every { show(any(), any(), any(), any()) } answers {
            if (canOpen) {
                readings = thirdArg()
                closePanel += lastArg<() -> Unit>()
            }
            canOpen
        }
        every { hideNow() } answers { closePanel.toList().also { closePanel.clear() }.forEach { it() } }
    }
    private val resume = mockk<ResumeOverlay> {
        every { show(any(), any()) } returns false
    }
    private val tracker = mockk<PlaySessionTracker> {
        every { playClockStart } returns MutableStateFlow(null)
        every { lastSaveWrittenAtMs } returns MutableStateFlow(7L)
    }
    private val overlays = GameOverlays(resume, quickPanel, tracker)

    private fun openPanel() = overlays.show(GAME, GameOverlay.QUICK_PANEL, DISPLAY) { answers += it }

    @Test
    fun `the game hears once that the panel closed`() {
        openPanel()
        assertEquals(emptyList<Boolean>(), answers)

        quickPanel.hideNow()

        assertEquals(listOf(true), answers)
    }

    @Test
    fun `an overlay that cannot open answers at once`() {
        canOpen = false
        openPanel()
        overlays.show(GAME, GameOverlay.RESUME, DISPLAY) { answers += it }

        assertEquals(listOf(false, false), answers)
    }

    @Test
    fun `only the game that opened the panel takes it away`() {
        openPanel()

        overlays.onGameGone(OTHER_GAME)
        verify(exactly = 0) { quickPanel.hideNow() }

        overlays.onGameGone(GAME)
        assertEquals(listOf(true), answers)
    }

    @Test
    fun `a game that only joined an open panel leaves it open`() {
        quickPanel.show(DISPLAY, null, null) {}
        openPanel()

        overlays.onGameGone(GAME)
        verify(exactly = 0) { quickPanel.hideNow() }

        quickPanel.hideNow()
        assertEquals(listOf(true), answers)
    }

    @Test
    fun `a game that closed its panel does not take away a later one`() {
        openPanel()
        quickPanel.hideNow()

        overlays.onGameGone(GAME)

        verify(exactly = 1) { quickPanel.hideNow() }
    }

    @Test
    fun `the panel reads the frame rate of its own game until it closes`() = runTest {
        openPanel()
        overlays.reportFrameRate(OTHER_GAME, 30)
        assertNull(readings?.inputs()?.first()?.fps)

        overlays.reportFrameRate(GAME, 60)
        assertEquals(60, readings?.inputs()?.first()?.fps)
        assertEquals(7L, readings?.inputs()?.first()?.lastSaveAtMs)

        quickPanel.hideNow()
        assertNull(readings?.inputs()?.first()?.fps)
    }
}
