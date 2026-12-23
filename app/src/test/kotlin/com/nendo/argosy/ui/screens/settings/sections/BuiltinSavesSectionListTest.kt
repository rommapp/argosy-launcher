package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.core.emulator.LibretroSettingDef
import com.nendo.argosy.data.local.entity.PlatformLibretroSettingsEntity
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.BuiltinVideoState
import com.nendo.argosy.ui.screens.settings.PlatformContext
import com.nendo.argosy.ui.screens.settings.PlatformLibretroState
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.routeResetBuiltinSavePath
import com.nendo.argosy.ui.screens.settings.routeResetBuiltinStatePath
import com.nendo.argosy.ui.screens.settings.routeResetPlatformBuiltinSavePath
import com.nendo.argosy.ui.screens.settings.routeResetPlatformBuiltinStatePath
import com.nendo.argosy.ui.screens.settings.routeSetBuiltinAutoRestoreState
import com.nendo.argosy.ui.screens.settings.routeSetBuiltinAutoSaveState
import com.nendo.argosy.ui.screens.settings.routeSetBuiltinHwCoreSaveStates
import com.nendo.argosy.ui.screens.settings.routeSetBuiltinPreferNewerServerSave
import com.nendo.argosy.ui.screens.settings.search.SettingsSearchTarget
import com.nendo.argosy.ui.screens.settings.search.buildSettingsSearchIndex
import io.mockk.every
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private const val BUILTIN_ROUTER_KT = "com.nendo.argosy.ui.screens.settings.SettingsBuiltinRouterKt"
private const val SNES_ID = 7L

class BuiltinSavesSectionListTest {

    @get:Rule
    val viewModelScopeRule = ViewModelScopeRule()

    private val snes = PlatformContext(SNES_ID, "SNES", "snes")
    private val settingKeys = listOf("autoSaveState", "autoRestoreState", "preferNewerServerSave", "hwCoreSaveStates")
    private val folderKeys = listOf("save_path", "state_path")

    private fun global(video: BuiltinVideoState = BuiltinVideoState(savePath = "/saves", statePath = "/states")) =
        SettingsUiState(builtinVideo = video.copy(availablePlatforms = listOf(snes)))

    private fun platform(
        stored: PlatformLibretroSettingsEntity? = null,
        savePath: String = "/saves"
    ) = SettingsUiState(
        builtinVideo = BuiltinVideoState(
            savePath = savePath,
            availablePlatforms = listOf(snes),
            platformContextIndex = 1
        ),
        platformLibretro = PlatformLibretroState(listOfNotNull(stored).associateBy { it.platformId })
    )

    private fun row(key: String, ui: SettingsUiState) = SectionListHarness(
        SettingsSection.BUILTIN_SAVES,
        builtinSavesSettings,
        key,
        ui,
        parent = SettingsSection.BUILTIN_EMULATOR
    )

    @Test
    fun `the folder rows show while there is a save folder to show`() {
        val settings = listOf("header_saving") + settingKeys
        val override = PlatformLibretroSettingsEntity(platformId = SNES_ID, savePath = "/snes")

        assertEquals(settings + folderKeys, builtinSavesSettings.visibleKeys(global()))
        assertEquals(settings, builtinSavesSettings.visibleKeys(global(BuiltinVideoState())))
        assertEquals(settings, builtinSavesSettings.visibleKeys(global(BuiltinVideoState(statePath = "/states"))))
        assertEquals(settings + folderKeys, builtinSavesSettings.visibleKeys(platform()))
        assertEquals(settings, builtinSavesSettings.visibleKeys(platform(savePath = "")))
        assertEquals(settings + folderKeys, builtinSavesSettings.visibleKeys(platform(override, savePath = "")))
    }

    @Test
    fun `every focusable row is covered here and found by search from either context`() {
        assertEquals(settingKeys + folderKeys, builtinSavesSettings.focusableKeys(global()))
        listOf(global(), platform()).forEach { ui ->
            val found = buildSettingsSearchIndex(ui).map { it.target }
            (settingKeys + folderKeys).forEach { key ->
                assertTrue(key, SettingsSearchTarget.Row(SettingsSection.BUILTIN_SAVES, key) in found)
            }
        }
    }

    @Test
    fun `global switches write the flipped value on A`() {
        withStaticMock(BUILTIN_ROUTER_KT) {
            every { routeSetBuiltinAutoSaveState(any(), any()) } returns Unit
            every { routeSetBuiltinAutoRestoreState(any(), any()) } returns Unit
            every { routeSetBuiltinPreferNewerServerSave(any(), any()) } returns Unit
            every { routeSetBuiltinHwCoreSaveStates(any(), any()) } returns Unit

            val writes = mapOf<String, (SettingsViewModel) -> Unit>(
                "autoSaveState" to { routeSetBuiltinAutoSaveState(it, false) },
                "autoRestoreState" to { routeSetBuiltinAutoRestoreState(it, false) },
                "preferNewerServerSave" to { routeSetBuiltinPreferNewerServerSave(it, false) },
                "hwCoreSaveStates" to { routeSetBuiltinHwCoreSaveStates(it, true) }
            )
            assertEquals(settingKeys.toSet(), writes.keys)
            writes.forEach { (key, write) ->
                row(key, global()).confirms(toggleResult) {
                    verify(exactly = 1) { write(vm) }
                    verify(exactly = 0) { vm.updatePlatformLibretroSetting(any(), any()) }
                }
            }
        }
    }

    @Test
    fun `platform switches flip the value in force and Y clears only an override`() {
        val setting = LibretroSettingDef.AutoSaveState
        val override = PlatformLibretroSettingsEntity(platformId = SNES_ID, autoSaveState = false)

        row("autoSaveState", platform()).confirms(toggleResult) {
            verify(exactly = 1) { vm.updatePlatformLibretroSetting(setting, "false") }
        }
        row("autoSaveState", platform(override)).confirms(toggleResult) {
            verify(exactly = 1) { vm.updatePlatformLibretroSetting(setting, "true") }
        }

        val overridden = row("autoSaveState", platform(override))
        assertTrue(builtinSavesOverrideResettable(overridden.state.value))
        assertEquals(InputResult.HANDLED, overridden.handler.onSecondaryAction())
        verify(exactly = 1) { overridden.vm.updatePlatformLibretroSetting(setting, null) }

        val inherited = row("autoSaveState", platform())
        assertFalse(builtinSavesOverrideResettable(inherited.state.value))
        assertEquals(InputResult.UNHANDLED, inherited.handler.onSecondaryAction())
        verify(exactly = 0) { inherited.vm.updatePlatformLibretroSetting(any(), any()) }

        val onGlobalPage = row("autoSaveState", global())
        assertFalse(builtinSavesOverrideResettable(onGlobalPage.state.value))
        assertEquals(InputResult.UNHANDLED, onGlobalPage.handler.onSecondaryAction())
    }

    @Test
    fun `folder rows open the browser of the context on A`() {
        row("save_path", global()).confirms(InputResult.HANDLED) {
            verify(exactly = 1) { vm.openBuiltinSavePathBrowser() }
        }
        row("state_path", global()).confirms(InputResult.HANDLED) {
            verify(exactly = 1) { vm.openBuiltinStatePathBrowser() }
        }
        row("save_path", platform()).confirms(InputResult.HANDLED) {
            verify(exactly = 1) { vm.openPlatformBuiltinSavePathBrowser(SNES_ID) }
        }
        row("state_path", platform()).confirms(InputResult.HANDLED) {
            verify(exactly = 1) { vm.openPlatformBuiltinStatePathBrowser(SNES_ID) }
        }
    }

    @Test
    fun `Y resets a custom folder and is swallowed on a default one`() {
        val customGlobal = global(
            BuiltinVideoState(savePath = "/a", statePath = "/b", isCustomSavePath = true, isCustomStatePath = true)
        )
        val customPlatform = platform(
            PlatformLibretroSettingsEntity(platformId = SNES_ID, savePath = "/a", statePath = "/b")
        )
        withStaticMock(BUILTIN_ROUTER_KT) {
            every { routeResetBuiltinSavePath(any()) } returns Unit
            every { routeResetBuiltinStatePath(any()) } returns Unit
            every { routeResetPlatformBuiltinSavePath(any(), any()) } returns Unit
            every { routeResetPlatformBuiltinStatePath(any(), any()) } returns Unit

            resets("save_path", customGlobal) { routeResetBuiltinSavePath(it) }
            resets("state_path", customGlobal) { routeResetBuiltinStatePath(it) }
            resets("save_path", customPlatform) { routeResetPlatformBuiltinSavePath(it, SNES_ID) }
            resets("state_path", customPlatform) { routeResetPlatformBuiltinStatePath(it, SNES_ID) }

            folderKeys.flatMap { key -> listOf(row(key, global()), row(key, platform())) }.forEach { harness ->
                assertFalse(builtinSavesFolderResettable(harness.state.value))
                assertEquals(InputResult.HANDLED, harness.handler.onSecondaryAction())
                verify(exactly = 0) { routeResetBuiltinSavePath(harness.vm) }
                verify(exactly = 0) { routeResetBuiltinStatePath(harness.vm) }
                verify(exactly = 0) { routeResetPlatformBuiltinSavePath(harness.vm, any()) }
                verify(exactly = 0) { routeResetPlatformBuiltinStatePath(harness.vm, any()) }
            }
        }
    }

    private fun resets(key: String, ui: SettingsUiState, reset: (SettingsViewModel) -> Unit) {
        val harness = row(key, ui)
        assertTrue(key, builtinSavesFolderResettable(harness.state.value))
        assertEquals(key, InputResult.HANDLED, harness.handler.onSecondaryAction())
        verify(exactly = 1) { reset(harness.vm) }
    }

    @Test
    fun `no row takes Right or X`() {
        (settingKeys + folderKeys).forEach { key ->
            assertEquals(key, InputResult.UNHANDLED, row(key, global()).handler.onRight())
            assertEquals(key, InputResult.UNHANDLED, row(key, global()).handler.onContextMenu())
        }
    }

    @Test
    fun `shoulders step the platform being edited instead of jumping groups`() {
        stepsPlatformContext(row("autoSaveState", global()))
    }
}
