package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.data.model.GameButtonView
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.primitives.ValueRowKind
import com.nendo.argosy.ui.screens.settings.ControlsState
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import io.mockk.confirmVerified
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ControlsGuideSectionListTest {

    @get:Rule
    val viewModelScopeRule = ViewModelScopeRule()

    private fun row(key: String, view: GameButtonView = GameButtonView.HOME) = SectionListHarness(
        SettingsSection.CONTROLS,
        controlsGuideSettings,
        key,
        SettingsUiState(controls = ControlsState(controlsGuideView = view)),
        parent = SettingsSection.NAVIGATION
    )

    @Test
    fun `the guide sits between its two rows and takes no focus`() {
        val ui = SettingsUiState()

        assertEquals(
            listOf("controlsGuideView", "controlsGuide", "controlsGuideChange"),
            controlsGuideSettings.visibleKeys(ui)
        )
        assertEquals(listOf("controlsGuideView", "controlsGuideChange"), controlsGuideSettings.focusableKeys(ui))
    }

    @Test
    fun `the view steps in edit mode and stops at either end`() {
        row("controlsGuideView").adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { controls.setControlsGuideView(GameButtonView.LIBRARY) }
        }
        row("controlsGuideView").adjusts(-1, boundaryResult) { confirmVerified(controls) }
        row("controlsGuideView", GameButtonView.entries.last()).adjusts(1, boundaryResult) {
            confirmVerified(controls)
        }
        row("controlsGuideView").confirms(silentResult) { confirmVerified(controls) }

        val focused = row("controlsGuideView")
        focused.claim(ValueRowKind.Adjust)
        assertEquals(InputResult.UNHANDLED, focused.handler.onRight())
        confirmVerified(focused.controls)
    }

    @Test
    fun `change buttons opens game buttons on A and ignores Right`() {
        row("controlsGuideChange").confirms(InputResult.HANDLED) {
            verify(exactly = 1) { vm.navigateToGameButtons() }
        }
        assertEquals(InputResult.UNHANDLED, row("controlsGuideChange").handler.onRight())
    }

    @Test
    fun `a group jump past either end is swallowed`() {
        row("controlsGuideView").swallowsGroupJumpsPastTheEnds()
    }
}
