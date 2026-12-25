package com.nendo.argosy.ui.screens.settings.sections

import androidx.lifecycle.viewModelScope
import com.nendo.argosy.BuildConfig
import com.nendo.argosy.data.model.AppUpdateRelease
import com.nendo.argosy.data.model.RootScript
import com.nendo.argosy.data.update.BuildChannel
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.primitives.ValueRowKind
import com.nendo.argosy.ui.screens.settings.AboutUpdateAction
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.UpdateCheckState
import com.nendo.argosy.ui.screens.settings.delegates.AboutToolsDelegate
import com.nendo.argosy.ui.screens.settings.routeAutoCheckForUpdates
import com.nendo.argosy.ui.screens.settings.routeCheckForUpdates
import com.nendo.argosy.ui.screens.settings.routeExportSettings
import com.nendo.argosy.ui.screens.settings.routeMoveUpdateActionFocus
import com.nendo.argosy.ui.screens.settings.routeNavigateToSection
import com.nendo.argosy.ui.screens.settings.routeOpenChangelog
import com.nendo.argosy.ui.screens.settings.routeRequestImportSettings
import com.nendo.argosy.ui.screens.settings.routeSetAutoUpdateCheckEnabled
import com.nendo.argosy.ui.screens.settings.routeSetBetaUpdatesEnabled
import com.nendo.argosy.ui.screens.settings.routeSetDebugUpdateChecksEnabled
import com.nendo.argosy.ui.screens.settings.routeSetFileLogLevel
import com.nendo.argosy.ui.screens.settings.routeSetSaveDebugLoggingEnabled
import com.nendo.argosy.ui.screens.settings.routeToggleFileLogging
import com.nendo.argosy.ui.screens.settings.routeUpdateAction
import com.nendo.argosy.util.LogLevel
import com.nendo.argosy.util.SystemAppStatus
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private const val ABOUT_ROUTER_KT = "com.nendo.argosy.ui.screens.settings.SettingsAboutRouterKt"

class AboutSectionListTest {

    @get:Rule
    val viewModelScopeRule = ViewModelScopeRule()

    private val tools = mockk<AboutToolsDelegate>(relaxed = true)

    private val release = AppUpdateRelease(
        tag = "v9.9.9",
        name = "9.9.9",
        notes = "Notes",
        assetName = "argosy.apk",
        assetUrl = "https://example.com/argosy.apk",
        assetSize = 1L,
        assetDigest = null,
        abi = "arm64-v8a"
    )

    private val everything = SettingsUiState(
        updateCheck = UpdateCheckState(latest = release, isStored = true),
        fileLoggingPath = "/storage/emulated/0/logs"
    )

    private val updateRows = listOf("checkUpdates", "autoUpdateCheck", "betaUpdates")
    private val prereleaseRows = listOf("runSetupAgain", "showUpdatePrompt", "resetNotices")
    private val alwaysShown = listOf(
        "licenses", "exportSettings", "importSettings", "systemizeHelper", "restartApp",
        "controllerTest", "displayInfo", "exportDiagnostics", "fileLogging"
    )

    private fun shown(ui: SettingsUiState, key: String) = key in aboutSettings.visibleKeys(ui)

    private fun row(
        key: String,
        ui: SettingsUiState = everything,
        parent: SettingsSection? = null
    ): SectionListHarness {
        val harness = SectionListHarness(SettingsSection.ABOUT, aboutSettings, key, ui, parent)
        every { harness.vm.aboutTools } returns tools
        return harness
    }

    private fun ignoresRight(key: String) = assertEquals(key, InputResult.UNHANDLED, row(key).handler.onRight())

    @Test
    fun `every item is declared in order`() {
        assertEquals(
            listOf(
                "versionHeader", "licenses", "checkUpdates", "changelogPreview", "autoUpdateCheck", "betaUpdates",
                "backupSpacer", "backupHeader", "exportSettings", "importSettings",
                "systemSpacer", "systemHeader", "systemizeHelper", "restartApp",
                "debugSpacer", "debugHeader", "controllerTest", "displayInfo", "exportDiagnostics", "runSetupAgain",
                "showUpdatePrompt", "resetNotices", "debugUpdateChecks", "fileLogging", "logLevel", "saveDebugLogging"
            ),
            aboutSettings.layout.allItems.map { it.key }
        )
    }

    @Test
    fun `about opens on the update row, with licenses one press above it`() {
        val state = MutableStateFlow(everything)
        val vm = mockk<SettingsViewModel>(relaxed = true) { every { _uiState } returns state }

        routeNavigateToSection(vm, SettingsSection.ABOUT)

        val focusable = aboutSettings.focusableKeys(state.value)
        assertEquals("licenses", focusable.first())
        assertEquals(focusable[1], aboutSettings.focusedRow(state.value)?.key)
        if (BuildChannel.selfUpdates) assertEquals("checkUpdates", focusable[1])
    }

    @Test
    fun `licenses opens its window on A and ignores Right`() {
        row("licenses").confirms(openListResult) { verify(exactly = 1) { tools.setLicensesOpen(true) } }
        ignoresRight("licenses")
    }

    @Test
    fun `an update button drawn as disabled does nothing on A`() {
        if (!BuildChannel.selfUpdates) return
        withStaticMock(ABOUT_ROUTER_KT) {
            every { routeUpdateAction(any(), any()) } returns Unit
            val busy = everything.copy(updateCheck = everything.updateCheck.copy(isDownloading = true))
            row("checkUpdates", busy).confirms(InputResult.handled(SoundType.BOUNDARY)) {
                verify(exactly = 0) { routeUpdateAction(any(), any()) }
            }
        }
    }

    @Test
    fun `opening About checks for updates only while automatic checks are on`() {
        withStaticMock(ABOUT_ROUTER_KT) {
            every { routeCheckForUpdates(any()) } returns Unit
            listOf(true to 1, false to 0).forEach { (allowed, checks) ->
                val vm = row("licenses").vm
                every { vm.viewModelScope } returns CoroutineScope(Dispatchers.Unconfined)
                coEvery { vm.appUpdateManager.allowsAutoCheck() } returns allowed

                routeAutoCheckForUpdates(vm)

                verify(exactly = checks) { routeCheckForUpdates(vm) }
            }
        }
    }

    @Test
    fun `the update button checks even while automatic checks are off`() {
        withStaticMock(ABOUT_ROUTER_KT) {
            every { routeCheckForUpdates(any()) } returns Unit
            val vm = row("licenses", SettingsUiState(autoUpdateCheckEnabled = false)).vm
            coEvery { vm.appUpdateManager.allowsAutoCheck() } returns false

            routeUpdateAction(vm, AboutUpdateAction.PRIMARY)

            verify(exactly = 1) { routeCheckForUpdates(vm) }
        }
    }

    @Test
    fun `rows follow the build and the log folder`() {
        val bare = SettingsUiState()

        alwaysShown.forEach { key -> assertTrue(key, shown(bare, key)) }
        updateRows.forEach { key -> assertEquals(key, BuildChannel.selfUpdates, shown(bare, key)) }
        prereleaseRows.forEach { key -> assertEquals(key, BuildChannel.isPrereleaseBuild, shown(bare, key)) }
        assertEquals(BuildConfig.DEBUG, shown(bare, "debugUpdateChecks"))
        listOf("changelogPreview", "logLevel", "saveDebugLogging").forEach { key ->
            assertFalse(key, shown(bare, key))
            assertTrue(key, shown(everything, key))
        }
    }

    @Test
    fun `the update row runs the focused button and Left and Right move between buttons`() {
        if (!BuildChannel.selfUpdates) return
        withStaticMock(ABOUT_ROUTER_KT) {
            every { routeUpdateAction(any(), any()) } returns Unit
            every { routeMoveUpdateActionFocus(any(), any()) } returns Unit
            val expected = mapOf(
                0 to AboutUpdateAction.PRIMARY,
                1 to AboutUpdateAction.REDOWNLOAD,
                2 to AboutUpdateAction.CHANGELOG,
                9 to AboutUpdateAction.CHANGELOG
            )
            expected.forEach { (index, action) ->
                row("checkUpdates", everything.copy(aboutUpdateActionIndex = index)).confirms(InputResult.HANDLED) {
                    verify(exactly = 1) { routeUpdateAction(vm, action) }
                }
            }
            val moved = row("checkUpdates")
            assertEquals(InputResult.HANDLED, moved.handler.onRight())
            assertEquals(InputResult.HANDLED, moved.handler.onLeft())
            verify(exactly = 1) { routeMoveUpdateActionFocus(moved.vm, 1) }
            verify(exactly = 1) { routeMoveUpdateActionFocus(moved.vm, -1) }
        }
    }

    @Test
    fun `switches flip on A and ignore Right`() {
        withStaticMock(ABOUT_ROUTER_KT) {
            every { routeSetAutoUpdateCheckEnabled(any(), any()) } returns Unit
            every { routeSetBetaUpdatesEnabled(any(), any()) } returns Unit
            every { routeSetDebugUpdateChecksEnabled(any(), any()) } returns Unit
            every { routeSetSaveDebugLoggingEnabled(any(), any()) } returns Unit
            every { routeToggleFileLogging(any(), any()) } returns Unit

            if (BuildChannel.selfUpdates) {
                row("autoUpdateCheck", everything.copy(autoUpdateCheckEnabled = false)).confirms(toggleResult) {
                    verify(exactly = 1) { routeSetAutoUpdateCheckEnabled(vm, true) }
                }
                ignoresRight("autoUpdateCheck")
                row("betaUpdates").confirms(toggleResult) {
                    verify(exactly = 1) { routeSetBetaUpdatesEnabled(vm, true) }
                }
                ignoresRight("betaUpdates")
            }
            if (BuildConfig.DEBUG) {
                row("debugUpdateChecks").confirms(toggleResult) {
                    verify(exactly = 1) { routeSetDebugUpdateChecksEnabled(vm, true) }
                }
                ignoresRight("debugUpdateChecks")
            }
            row("saveDebugLogging").confirms(toggleResult) {
                verify(exactly = 1) { routeSetSaveDebugLoggingEnabled(vm, true) }
            }
            row("fileLogging").confirms(toggleResult) {
                verify(exactly = 1) { routeToggleFileLogging(vm, true) }
                verify(exactly = 0) { vm.openLogFolderPicker() }
            }
            listOf("saveDebugLogging", "fileLogging").forEach(::ignoresRight)
        }
    }

    @Test
    fun `file logging without a folder asks for one`() {
        withStaticMock(ABOUT_ROUTER_KT) {
            every { routeToggleFileLogging(any(), any()) } returns Unit
            row("fileLogging", SettingsUiState()).confirms(openListResult) {
                verify(exactly = 1) { vm.openLogFolderPicker() }
                verify(exactly = 0) { routeToggleFileLogging(vm, any()) }
            }
        }
    }

    @Test
    fun `the log level steps in edit mode and stops at the last level`() {
        withStaticMock(ABOUT_ROUTER_KT) {
            every { routeSetFileLogLevel(any(), any()) } returns Unit
            val first = everything.copy(fileLogLevel = LogLevel.entries.first())
            row("logLevel", first).adjusts(1, InputResult.HANDLED) {
                verify(exactly = 1) { routeSetFileLogLevel(vm, LogLevel.entries[1]) }
            }
            row("logLevel", everything.copy(fileLogLevel = LogLevel.entries.last())).adjusts(1, boundaryResult) {
                verify(exactly = 0) { routeSetFileLogLevel(vm, any()) }
            }
            row("logLevel").confirms(silentResult) { verify(exactly = 0) { routeSetFileLogLevel(vm, any()) } }
            val focused = row("logLevel")
            focused.claim(ValueRowKind.Adjust)
            assertEquals(InputResult.UNHANDLED, focused.handler.onRight())
        }
    }

    @Test
    fun `backup, changelog and restart rows run on A`() {
        withStaticMock(ABOUT_ROUTER_KT) {
            every { routeExportSettings(any()) } returns Unit
            every { routeRequestImportSettings(any()) } returns Unit
            every { routeOpenChangelog(any()) } returns Unit

            row("exportSettings").confirms(InputResult.HANDLED) { verify(exactly = 1) { routeExportSettings(vm) } }
            row("importSettings").confirms(openListResult) { verify(exactly = 1) { routeRequestImportSettings(vm) } }
            row("changelogPreview").confirms(InputResult.HANDLED) { verify(exactly = 1) { routeOpenChangelog(vm) } }
            row("restartApp").confirms(InputResult.HANDLED) { verify(exactly = 1) { vm.restartApp() } }
            listOf("exportSettings", "importSettings", "changelogPreview", "restartApp").forEach(::ignoresRight)
        }
    }

    @Test
    fun `the system app row runs the script for this install, or nothing when there is none`() {
        mockkObject(SystemAppStatus)
        try {
            every { SystemAppStatus.systemAppScript(any()) } returns RootScript.SYSTEMIZE
            row("systemizeHelper").confirms(InputResult.HANDLED) {
                verify(exactly = 1) { vm.applyRootScript(RootScript.SYSTEMIZE) }
            }
            every { SystemAppStatus.systemAppScript(any()) } returns null
            row("systemizeHelper").confirms(InputResult.HANDLED) {
                verify(exactly = 0) { vm.applyRootScript(any()) }
            }
            ignoresRight("systemizeHelper")
        } finally {
            unmockkObject(SystemAppStatus)
        }
    }

    @Test
    fun `tool rows run on A and ignore Right`() {
        row("controllerTest").confirms(openListResult) { verify(exactly = 1) { tools.openControllerTest() } }
        row("displayInfo").confirms(openListResult) { verify(exactly = 1) { tools.openDisplayInfo() } }
        row("exportDiagnostics").confirms(InputResult.HANDLED) { verify(exactly = 1) { tools.exportDiagnostics() } }
        listOf("controllerTest", "displayInfo", "exportDiagnostics").forEach(::ignoresRight)

        if (!BuildChannel.isPrereleaseBuild) return
        row("runSetupAgain").confirms(InputResult.HANDLED) { verify(exactly = 1) { vm.runSetupAgain() } }
        row("showUpdatePrompt").confirms(InputResult.HANDLED) { verify(exactly = 1) { tools.showUpdatePromptNow() } }
        row("resetNotices").confirms(openListResult) { verify(exactly = 1) { tools.requestResetNotices() } }
        prereleaseRows.forEach(::ignoresRight)
    }

    @Test
    fun `every focusable row is covered here`() {
        val covered = updateRows + prereleaseRows + alwaysShown +
            listOf("changelogPreview", "debugUpdateChecks", "logLevel", "saveDebugLogging")
        assertEquals(
            aboutSettings.layout.allItems.filter(aboutSettings.layout.isFocusable).map { it.key }.toSet(),
            covered.toSet()
        )
    }

    @Test
    fun `a group jump past either end is swallowed`() {
        row("exportSettings", parent = SettingsSection.THEME).swallowsGroupJumpsPastTheEnds()
    }
}
