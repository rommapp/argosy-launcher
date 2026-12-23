package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.core.input.SoundConfig
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.SoundFeedbackManager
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

class CustomizeSoundsSectionListTest {

    @get:Rule
    val viewModelScopeRule = ViewModelScopeRule()

    private val scope = settingsTestScope
    private val player = mockk<SoundFeedbackManager>(relaxed = true)
    private val types = SoundType.entries.filterNot { it == SoundType.SILENT }

    private fun keyOf(type: SoundType) = "soundType_${type.name}"

    private fun ui(state: SoundState) = SettingsUiState(sounds = state)

    private fun row(key: String, state: SoundState = SoundState(enabled = true)): SectionListHarness {
        val harness = SectionListHarness(
            SettingsSection.CUSTOMIZE_SOUNDS,
            customizeSoundsSettings,
            key,
            ui(state),
            parent = SettingsSection.AUDIO
        )
        every { harness.vm.soundManager } returns player
        return harness
    }

    @Test
    fun `the page is one row per sound and nothing while sounds are off`() {
        assertEquals(types.map(::keyOf), customizeSoundsSettings.visibleKeys(ui(SoundState(enabled = true))))
        assertEquals(emptyList<String>(), customizeSoundsSettings.visibleKeys(ui(SoundState(enabled = false))))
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

        listOf(row(keyOf(type)), row(keyOf(types.last()), customized)).forEach { plain ->
            assertEquals(silentResult, plain.handler.onSecondaryAction())
            confirmVerified(plain.sounds)
        }
    }

    @Test
    fun `the footer reads the sound of the focused row`() {
        val type = types.first()

        assertEquals(type, focusedSoundType(row(keyOf(type)).state.value))
        assertNull(focusedSoundType(ui(SoundState(enabled = false))))
    }

    @Test
    fun `a group jump past either end is swallowed`() {
        row(keyOf(types.first())).swallowsGroupJumpsPastTheEnds()
    }
}
