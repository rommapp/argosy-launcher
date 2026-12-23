package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.core.input.SoundConfig
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.SoundFeedbackManager
import com.nendo.argosy.ui.primitives.ValueRowKind
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SoundState
import io.mockk.confirmVerified
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class ThemeSoundsSectionListTest {

    @get:Rule
    val viewModelScopeRule = ViewModelScopeRule()

    private val scope = settingsTestScope
    private val player = mockk<SoundFeedbackManager>(relaxed = true)
    private val types = SoundType.entries.filterNot { it == SoundType.SILENT }

    private fun keyOf(type: SoundType) = "soundType_${type.name}"

    private fun ui(state: SoundState) = SettingsUiState(sounds = state)

    private fun row(key: String, state: SoundState = SoundState(enabled = true)): SectionListHarness {
        val harness = SectionListHarness(
            SettingsSection.THEME_SOUNDS,
            themeSoundsSettings,
            key,
            ui(state),
            parent = SettingsSection.AUDIO
        )
        every { harness.vm.soundManager } returns player
        return harness
    }

    @Test
    fun `sounds off shows the switch alone`() {
        assertEquals(listOf("uiSoundsToggle"), themeSoundsSettings.visibleKeys(ui(SoundState(enabled = false))))
    }

    @Test
    fun `sounds on adds the volume and one row per sound`() {
        assertEquals(
            listOf("uiSoundsToggle", "uiVolume", "customizeSpacer", "customizeHeader") + types.map(::keyOf),
            themeSoundsSettings.visibleKeys(ui(SoundState(enabled = true)))
        )
    }

    @Test
    fun `turning sounds on plays the toggle sound itself and turning them off is silent`() {
        row("uiSoundsToggle", SoundState(enabled = false))
            .confirms(InputResult.toggled(true, SoundType.SILENT)) {
                verify(exactly = 1) { sounds.setSoundEnabled(scope, true) }
                verify(exactly = 1) { player.setEnabled(true) }
                verify(exactly = 1) { player.playSound(SoundType.TOGGLE) }
            }
        row("uiSoundsToggle").confirms(InputResult.toggled(false, SoundType.SILENT)) {
            verify(exactly = 1) { sounds.setSoundEnabled(scope, false) }
            confirmVerified(player)
        }
        assertEquals(InputResult.UNHANDLED, row("uiSoundsToggle").handler.onRight())
    }

    @Test
    fun `volume steps in edit mode only and A alone changes nothing`() {
        row("uiVolume").adjusts(-1, InputResult.HANDLED) {
            verify(exactly = 1) { sounds.adjustSoundVolume(scope, -1) }
        }
        row("uiVolume").confirms(silentResult) { confirmVerified(sounds) }

        val focused = row("uiVolume")
        focused.claim(ValueRowKind.Adjust)
        assertEquals(InputResult.UNHANDLED, focused.handler.onRight())
        assertEquals(InputResult.HANDLED, focused.handler.onLeft())
        confirmVerified(focused.sounds)
    }

    @Test
    fun `every sound row opens its picker on A and samples itself on X`() {
        types.forEach { type ->
            row(keyOf(type)).confirms(InputResult.HANDLED) { verify(exactly = 1) { sounds.showSoundPicker(type) } }
            val sampled = row(keyOf(type))
            assertEquals(silentResult, sampled.handler.onContextMenu())
            verify(atLeast = 1) { player.playSound(type) }
            confirmVerified(sampled.sounds)
            assertEquals(type.name, InputResult.UNHANDLED, row(keyOf(type)).handler.onRight())
        }
    }

    @Test
    fun `Y resets a customized sound and is silent on every other row`() {
        val type = types.first()
        val customized = SoundState(enabled = true, soundConfigs = mapOf(type to SoundConfig(presetName = "SILENT")))
        val reset = row(keyOf(type), customized)

        assertEquals(InputResult.HANDLED, reset.handler.onSecondaryAction())
        verify(exactly = 1) { reset.sounds.resetSoundToDefault(scope, type) }

        listOf("uiSoundsToggle", "uiVolume", keyOf(type), keyOf(types.last())).forEach { key ->
            val plain = row(key)
            assertEquals(key, silentResult, plain.handler.onSecondaryAction())
            confirmVerified(plain.sounds)
        }
    }

    @Test
    fun `X on the switch and the volume plays nothing`() {
        listOf("uiSoundsToggle", "uiVolume").forEach { key ->
            assertEquals(key, silentResult, row(key).handler.onContextMenu())
        }
        confirmVerified(player)
    }

    @Test
    fun `the footer reads the sound of the focused row`() {
        val type = types.first()

        assertEquals(type, focusedSoundType(row(keyOf(type)).state.value))
        assertNull(focusedSoundType(row("uiVolume").state.value))
        assertNull(focusedSoundType(row("uiSoundsToggle", SoundState(enabled = false)).state.value))
    }

    @Test
    fun `a group jump past either end is swallowed`() {
        row("uiSoundsToggle").swallowsGroupJumpsPastTheEnds()
    }
}
