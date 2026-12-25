package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.primitives.ValueRowKind
import com.nendo.argosy.ui.screens.settings.DisplayState
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.delegates.DisplaySettingsDelegate
import com.nendo.argosy.ui.screens.settings.routeRequestScreenCapturePermission
import io.mockk.confirmVerified
import io.mockk.every
import io.mockk.verify
import kotlinx.coroutines.CoroutineScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

private const val GENERAL_ROUTER_KT = "com.nendo.argosy.ui.screens.settings.SettingsGeneralRouterKt"

class AmbientLedSectionListTest {

    @get:Rule
    val viewModelScopeRule = ViewModelScopeRule()

    private class Switch(
        val key: String,
        val isOn: (DisplayState) -> Boolean,
        val write: (DisplaySettingsDelegate, CoroutineScope, Boolean) -> Unit
    )

    private val scope = settingsTestScope

    private val everything = DisplayState(
        ambientLedEnabled = true,
        ambientLedCustomColor = true,
        ambientLedCoverArtEnabled = true,
        ambientLedScreenEnabled = true
    )

    private val switches = listOf(
        Switch("enable", { it.ambientLedEnabled }, DisplaySettingsDelegate::setAmbientLedEnabled),
        Switch("customColor", { it.ambientLedCustomColor }, DisplaySettingsDelegate::setAmbientLedCustomColor),
        Switch(
            "achievementFlash",
            { it.ambientLedAchievementFlash },
            DisplaySettingsDelegate::setAmbientLedAchievementFlash
        ),
        Switch(
            "coverArtColors",
            { it.ambientLedCoverArtEnabled },
            DisplaySettingsDelegate::setAmbientLedCoverArtEnabled
        ),
        Switch(
            "audioBrightness",
            { it.ambientLedAudioBrightness },
            DisplaySettingsDelegate::setAmbientLedAudioBrightness
        ),
        Switch("audioColors", { it.ambientLedAudioColors }, DisplaySettingsDelegate::setAmbientLedAudioColors),
        Switch("screenColors", { it.ambientLedScreenEnabled }, DisplaySettingsDelegate::setAmbientLedScreenEnabled)
    )

    private fun keys(display: DisplayState) = ambientLedSettings.visibleKeys(SettingsUiState(display = display))

    private fun row(key: String, display: DisplayState = everything) = SectionListHarness(
        SettingsSection.AMBIENT_LED,
        ambientLedSettings,
        key,
        SettingsUiState(display = display),
        parent = SettingsSection.DISPLAYS
    )

    @Test
    fun `off shows the switch alone`() {
        assertEquals(listOf("generalHeader", "enable"), keys(DisplayState(ambientLedEnabled = false)))
    }

    @Test
    fun `every row is on screen in order`() {
        assertEquals(
            listOf(
                "generalHeader", "enable", "brightness", "customColor", "customColorHue", "achievementFlash",
                "coverArtHeader", "coverArtColors", "transitionSpeed",
                "reactiveHeader", "audioBrightness", "audioColors", "screenColors", "screenColorMode"
            ),
            keys(everything)
        )
    }

    @Test
    fun `each detail row follows its own switch`() {
        assertFalse("customColorHue" in keys(everything.copy(ambientLedCustomColor = false)))
        assertFalse("transitionSpeed" in keys(everything.copy(ambientLedCoverArtEnabled = false)))
        assertFalse("screenColorMode" in keys(everything.copy(ambientLedScreenEnabled = false)))
    }

    @Test
    fun `switches flip on A with the default sound and ignore Right`() {
        switches.forEach { switch ->
            val turnedOn = !switch.isOn(everything)
            row(switch.key).confirms(InputResult.HANDLED) {
                verify(exactly = 1) { switch.write(delegate, scope, turnedOn) }
                confirmVerified(delegate)
            }
            assertEquals(switch.key, InputResult.UNHANDLED, row(switch.key).handler.onRight())
        }
    }

    @Test
    fun `turning screen colors on asks for screen capture only while it is missing`() {
        val off = everything.copy(ambientLedScreenEnabled = false)
        withStaticMock(GENERAL_ROUTER_KT) {
            every { routeRequestScreenCapturePermission(any()) } returns Unit

            row("screenColors", off.copy(hasScreenCapturePermission = false)).confirms(InputResult.HANDLED) {
                verify(exactly = 1) { routeRequestScreenCapturePermission(vm) }
                verify(exactly = 1) { delegate.setAmbientLedScreenEnabled(scope, true) }
            }
            row("screenColors", off.copy(hasScreenCapturePermission = true)).confirms(InputResult.HANDLED) {
                verify(exactly = 0) { routeRequestScreenCapturePermission(vm) }
                verify(exactly = 1) { delegate.setAmbientLedScreenEnabled(scope, true) }
            }
            row("screenColors", everything.copy(hasScreenCapturePermission = false)).confirms(InputResult.HANDLED) {
                verify(exactly = 0) { routeRequestScreenCapturePermission(vm) }
            }
        }
    }

    @Test
    fun `brightness and hue step in edit mode and A alone changes nothing`() {
        row("brightness", everything.copy(ambientLedBrightness = 50)).adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.stepAmbientLedBrightness(scope, 1) }
        }
        row("customColorHue").adjusts(-1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.adjustAmbientLedCustomColorHue(scope, -10) }
        }
        listOf("brightness", "customColorHue").forEach { key ->
            row(key).confirms(InputResult.HANDLED) { confirmVerified(delegate) }
        }
    }

    @Test
    fun `brightness and hue stop at both ends with the boundary sound`() {
        val lowest = everything.copy(ambientLedBrightness = 0, ambientLedCustomColorHue = 0)
        val highest = everything.copy(ambientLedBrightness = 100, ambientLedCustomColorHue = 360)
        listOf("brightness", "customColorHue").forEach { key ->
            row(key, lowest).adjusts(-1, boundaryResult) { confirmVerified(delegate) }
            row(key, highest).adjusts(1, boundaryResult) { confirmVerified(delegate) }
            row(key, lowest).adjusts(1, InputResult.HANDLED) {}
            row(key, highest).adjusts(-1, InputResult.HANDLED) {}
        }
    }

    @Test
    fun `lists open on A, cycle in edit mode and write the picked option`() {
        listOf("transitionSpeed", "screenColorMode").forEach { key ->
            row(key).confirms(openListResult) { verify(exactly = 1) { vm.requestEnumPicker(key) } }
        }
        row("transitionSpeed").adjusts(-1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.cycleAmbientLedTransitionMs(scope, -1) }
        }
        row("screenColorMode").adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { delegate.cycleAmbientLedColorMode(scope, 1) }
        }
        val picked = row("transitionSpeed")
        ambientLedSettings.listChoice("transitionSpeed").selectAt(picked.vm, picked.state.value, 4)
        ambientLedSettings.listChoice("screenColorMode").selectAt(picked.vm, picked.state.value, 2)
        verify(exactly = 1) { picked.delegate.setAmbientLedTransitionMs(scope, 1000) }
        verify(exactly = 1) { picked.delegate.cycleAmbientLedColorMode(scope, 2) }
    }

    @Test
    fun `Left and Right outside edit mode never reach a value row`() {
        listOf(
            "brightness" to ValueRowKind.Adjust,
            "customColorHue" to ValueRowKind.Adjust,
            "transitionSpeed" to ValueRowKind.Picker,
            "screenColorMode" to ValueRowKind.Picker
        ).forEach { (key, kind) ->
            val harness = row(key)
            harness.claim(kind)
            assertEquals(key, InputResult.UNHANDLED, harness.handler.onRight())
            assertEquals(key, InputResult.HANDLED, harness.handler.onLeft())
            confirmVerified(harness.delegate)
        }
    }

    @Test
    fun `every focusable row is covered here`() {
        val covered = switches.map { it.key } +
            listOf("brightness", "customColorHue", "transitionSpeed", "screenColorMode")

        assertEquals(ambientLedSettings.focusableKeys(SettingsUiState(display = everything)).toSet(), covered.toSet())
    }

    @Test
    fun `a group jump past either end is swallowed`() {
        row("enable").swallowsGroupJumpsPastTheEnds()
    }
}
