package com.nendo.argosy.ui.screens.settings.sections

import androidx.lifecycle.viewModelScope
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.primitives.ValueEditState
import com.nendo.argosy.ui.primitives.ValueRowKind
import com.nendo.argosy.ui.screens.settings.SettingsInputHandler
import com.nendo.argosy.ui.screens.settings.SettingsNavEntry
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.delegates.AmbientAudioSettingsDelegate
import com.nendo.argosy.ui.screens.settings.delegates.ArgosyKeyboardSettingsDelegate
import com.nendo.argosy.ui.screens.settings.delegates.ControlsSettingsDelegate
import com.nendo.argosy.ui.screens.settings.delegates.DisplaySettingsDelegate
import com.nendo.argosy.ui.screens.settings.delegates.SoundSettingsDelegate
import com.nendo.argosy.ui.screens.settings.delegates.StorageSettingsDelegate
import com.nendo.argosy.ui.screens.settings.menu.SettingsItem
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList
import com.nendo.argosy.ui.screens.settings.routeConfirm
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.rules.ExternalResource

private const val VIEW_MODEL_KT = "androidx.lifecycle.ViewModelKt"

internal val settingsTestScope = CoroutineScope(Job())

internal val silentResult = InputResult.handled(SoundType.SILENT)
internal val toggleResult = InputResult.handled(SoundType.TOGGLE)
internal val openListResult = InputResult.handled(SoundType.OPEN_MODAL)
internal val boundaryResult = InputResult.handled(SoundType.BOUNDARY)

/**
 * Lets a mocked view model answer `viewModelScope` with [settingsTestScope].
 */
class ViewModelScopeRule : ExternalResource() {
    override fun before() {
        mockkStatic(VIEW_MODEL_KT)
    }

    override fun after() {
        unmockkStatic(VIEW_MODEL_KT)
    }
}

/**
 * The settings input handler on the row keyed [key] of [list], over a mocked view model. A test
 * class using it needs [ViewModelScopeRule].
 */
internal class SectionListHarness(
    section: SettingsSection,
    val list: SettingsSectionList,
    key: String,
    ui: SettingsUiState,
    parent: SettingsSection? = null
) {
    val delegate = mockk<DisplaySettingsDelegate>(relaxed = true)
    val keyboard = mockk<ArgosyKeyboardSettingsDelegate>(relaxed = true)
    val sounds = mockk<SoundSettingsDelegate>(relaxed = true)
    val music = mockk<AmbientAudioSettingsDelegate>(relaxed = true)
    val storage = mockk<StorageSettingsDelegate>(relaxed = true)
    val controls = mockk<ControlsSettingsDelegate>(relaxed = true)
    val edit = ValueEditState()
    val state: MutableStateFlow<SettingsUiState>
    val vm = mockk<SettingsViewModel>(relaxed = true)
    val handler: SettingsInputHandler

    init {
        val index = list.focusIndexOfKey(key, ui)
        assertTrue("$key is not on screen", index >= 0)
        state = MutableStateFlow(
            ui.copy(
                currentSection = section,
                focusedIndex = index,
                railFocused = false,
                backStack = listOfNotNull(parent?.let { SettingsNavEntry(it, 0) })
            )
        )
        every { vm.uiState } returns state
        every { vm._uiState } returns state
        every { vm.valueEdit } returns edit
        every { vm.displayDelegate } returns delegate
        every { vm.argosyKeyboardDelegate } returns keyboard
        every { vm.soundsDelegate } returns sounds
        every { vm.ambientAudioDelegate } returns music
        every { vm.storageDelegate } returns storage
        every { vm.controlsDelegate } returns controls
        every { vm.viewModelScope } returns settingsTestScope
        every { vm.handleConfirm() } answers { routeConfirm(vm) }
        handler = SettingsInputHandler(vm) {}
    }

    fun claim(kind: ValueRowKind) = edit.claim(Any(), kind)

    fun confirms(expected: InputResult, effect: SectionListHarness.() -> Unit) {
        assertEquals(expected, handler.onConfirm())
        effect()
        assertFalse(edit.editing)
    }

    fun adjusts(direction: Int, expected: InputResult, effect: SectionListHarness.() -> Unit) {
        claim(ValueRowKind.Adjust)
        assertEquals(InputResult.handled(SoundType.SELECT), handler.onConfirm())
        assertTrue(edit.editing)
        verify(exactly = 0) { vm.handleConfirm() }
        assertEquals(expected, if (direction < 0) handler.onLeft() else handler.onRight())
        effect()
        assertTrue(edit.editing)
    }

    /**
     * Shoulder presses with no further group: the section offers its own groups to the jump and
     * the press is swallowed. Needs a parent section, since a rail section gives shoulders to the
     * rail.
     */
    fun swallowsGroupJumpsPastTheEnds() {
        every { vm.jumpToNextSection(any()) } returns false
        every { vm.jumpToPrevSection(any()) } returns false
        state.value = state.value.let { it.copy(controls = it.controls.copy(quickNavigation = false)) }
        val groups = list.layout.buildSections(state.value)

        assertEquals(InputResult.HANDLED, handler.onNextSection())
        assertEquals(InputResult.HANDLED, handler.onPrevSection())

        verify(exactly = 1) { vm.jumpToNextSection(groups) }
        verify(exactly = 1) { vm.jumpToPrevSection(groups) }
    }
}

/**
 * Shoulder presses on a page that edits one platform at a time: they step the platform, and never
 * jump between groups. [harness] needs a parent section and at least one platform.
 */
internal fun stepsPlatformContext(harness: SectionListHarness) {
    harness.state.value = harness.state.value.let { it.copy(controls = it.controls.copy(quickNavigation = false)) }

    assertEquals(InputResult.HANDLED, harness.handler.onNextSection())
    verify(exactly = 1) { harness.vm.cyclePlatformContext(1) }
    assertEquals(InputResult.HANDLED, harness.handler.onPrevSection())
    verify(exactly = 1) { harness.vm.cyclePlatformContext(-1) }

    harness.state.value = harness.state.value.let {
        it.copy(builtinVideo = it.builtinVideo.copy(availablePlatforms = emptyList(), platformContextIndex = 0))
    }
    assertEquals(InputResult.HANDLED, harness.handler.onNextSection())
    verify(exactly = 1) { harness.vm.cyclePlatformContext(1) }
    verify(exactly = 0) { harness.vm.jumpToNextSection(any()) }
    verify(exactly = 0) { harness.vm.jumpToPrevSection(any()) }
}

/**
 * Runs [block] with the functions of the file class [fileClass] open to stubbing.
 */
internal fun withStaticMock(fileClass: String, block: () -> Unit) {
    mockkStatic(fileClass)
    try {
        block()
    } finally {
        unmockkStatic(fileClass)
    }
}

internal fun SettingsSectionList.visibleKeys(ui: SettingsUiState): List<String> =
    layout.visibleItems(ui).map { it.key }

internal fun SettingsSectionList.focusableKeys(ui: SettingsUiState): List<String> =
    layout.focusableItems(ui).map { it.key }

internal fun SettingsSectionList.focusIndexOfKey(key: String, ui: SettingsUiState): Int =
    focusableKeys(ui).indexOf(key)

internal fun SettingsSectionList.item(key: String): SettingsItem = layout.allItems.first { it.key == key }

internal fun SettingsSectionList.listChoice(key: String): SettingsRow.ListChoice<*> =
    item(key) as SettingsRow.ListChoice<*>

internal fun SettingsSectionList.headingAbove(key: String): String? =
    layout.allItems.takeWhile { it.key != key }.lastOrNull { it is SettingsItem.Header }?.key
