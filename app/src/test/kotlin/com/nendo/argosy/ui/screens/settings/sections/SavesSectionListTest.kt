package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.primitives.ValueRowKind
import com.nendo.argosy.ui.screens.settings.ConnectionStatus
import com.nendo.argosy.ui.screens.settings.ServerState
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.delegates.SyncSettingsDelegate
import io.mockk.confirmVerified
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SavesSectionListTest {

    @get:Rule
    val viewModelScopeRule = ViewModelScopeRule()

    private val sync = mockk<SyncSettingsDelegate>(relaxed = true)

    private fun ui(status: ConnectionStatus) = SettingsUiState(server = ServerState(connectionStatus = status))

    private fun row(key: String, parent: SettingsSection? = null): SectionListHarness {
        val harness = SectionListHarness(
            SettingsSection.SAVES,
            savesSettings,
            key,
            ui(ConnectionStatus.ONLINE),
            parent
        )
        every { harness.vm.syncDelegate } returns sync
        return harness
    }

    @Test
    fun `a paired server shows the sync rows while online or offline`() {
        listOf(ConnectionStatus.ONLINE, ConnectionStatus.OFFLINE).forEach { status ->
            assertEquals(
                status.name,
                listOf(
                    "policyHeader", "saveSync", "secureSaves", "saveCacheLimit",
                    "manageHeader", "manageSaveSync", "saveCaches"
                ),
                savesSettings.visibleKeys(ui(status))
            )
        }
    }

    @Test
    fun `without a paired server a locked row stands in and takes no focus`() {
        listOf(ConnectionStatus.NOT_CONFIGURED, ConnectionStatus.CHECKING).forEach { status ->
            assertEquals(
                status.name,
                listOf("policyHeader", "saveSyncLocked", "secureSaves", "saveCacheLimit", "manageHeader", "saveCaches"),
                savesSettings.visibleKeys(ui(status))
            )
            assertEquals(
                status.name,
                listOf("secureSaves", "saveCacheLimit", "saveCaches"),
                savesSettings.focusableKeys(ui(status))
            )
        }
    }

    @Test
    fun `switches flip on A and ignore Right`() {
        row("saveSync").confirms(toggleResult) { verify(exactly = 1) { vm.toggleSaveSync() } }
        row("secureSaves").confirms(toggleResult) { verify(exactly = 1) { vm.toggleSecureSaves() } }
        listOf("saveSync", "secureSaves").forEach { key ->
            assertEquals(key, InputResult.UNHANDLED, row(key).handler.onRight())
        }
        confirmVerified(sync)
    }

    @Test
    fun `the cache limit opens its list on A, steps in edit mode and writes the picked limit`() {
        row("saveCacheLimit").confirms(openListResult) {
            verify(exactly = 1) { vm.requestEnumPicker("saveCacheLimit") }
        }
        row("saveCacheLimit").adjusts(1, InputResult.HANDLED) { verify(exactly = 1) { vm.cycleSaveCacheLimit(1) } }
        row("saveCacheLimit").adjusts(-1, InputResult.HANDLED) { verify(exactly = 1) { vm.cycleSaveCacheLimit(-1) } }

        val picked = row("saveCacheLimit")
        savesSettings.listChoice("saveCacheLimit").selectAt(picked.vm, picked.state.value, 3)
        verify(exactly = 1) { picked.vm.setSaveCacheLimit(SyncSettingsDelegate.SAVE_CACHE_LIMIT_VALUES[3]) }

        val focused = row("saveCacheLimit")
        focused.claim(ValueRowKind.Picker)
        assertEquals(InputResult.UNHANDLED, focused.handler.onRight())
        verify(exactly = 0) { focused.vm.cycleSaveCacheLimit(any()) }
    }

    @Test
    fun `links open on A and ignore Right`() {
        row("manageSaveSync").confirms(InputResult.HANDLED) { verify(exactly = 1) { vm.navigateToSaveSyncScreen() } }
        row("saveCaches").confirms(InputResult.HANDLED) { verify(exactly = 1) { vm.navigateToStorageCaches() } }
        listOf("manageSaveSync", "saveCaches").forEach { key ->
            assertEquals(key, InputResult.UNHANDLED, row(key).handler.onRight())
        }
    }

    @Test
    fun `every focusable row is covered here`() {
        assertEquals(
            setOf("saveSync", "secureSaves", "saveCacheLimit", "manageSaveSync", "saveCaches"),
            savesSettings.focusableKeys(ui(ConnectionStatus.ONLINE)).toSet()
        )
    }

    @Test
    fun `a group jump past either end is swallowed`() {
        row("saveSync", parent = SettingsSection.THEME).swallowsGroupJumpsPastTheEnds()
    }
}
