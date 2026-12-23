package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.data.preferences.NotOnDeviceAction
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.ConnectionStatus
import com.nendo.argosy.ui.screens.settings.RomMAuthMethod
import com.nendo.argosy.ui.screens.settings.ServerState
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.components.rommConfigIndices
import com.nendo.argosy.ui.screens.settings.routeSetNotOnDeviceAction
import com.nendo.argosy.ui.screens.settings.routeStartRommConfig
import com.nendo.argosy.ui.screens.settings.routeSyncRomm
import io.mockk.every
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

private const val GENERAL_ROUTER_KT = "com.nendo.argosy.ui.screens.settings.SettingsGeneralRouterKt"

class RomMSectionListTest {

    @get:Rule
    val viewModelScopeRule = ViewModelScopeRule()

    private val online = ServerState(
        connectionStatus = ConnectionStatus.ONLINE,
        rommUrl = "http://romm.local",
        rommUsername = "player",
        streamingAvailable = true
    )
    private val offline = online.copy(connectionStatus = ConnectionStatus.OFFLINE, streamingAvailable = false)
    private val rows =
        listOf("romManager", "rommAccounts", "rommNotOnDevice", "rommSignOut", "syncSettings", "syncLibrary")
    private val libraryGroup = listOf("librarySpacer", "libraryHeader", "syncSettings", "syncLibrary")

    private fun ui(server: ServerState = online) = SettingsUiState(server = server)

    private fun row(key: String, server: ServerState = online) =
        SectionListHarness(SettingsSection.ROMM, rommSettings, key, ui(server), parent = SettingsSection.MAIN)

    private fun withRouter(block: () -> Unit) = withStaticMock(GENERAL_ROUTER_KT) {
        every { routeStartRommConfig(any()) } returns Unit
        every { routeSyncRomm(any()) } returns Unit
        every { routeSetNotOnDeviceAction(any(), any()) } returns Unit
        block()
    }

    private fun form(server: ServerState, focusedIndex: Int): SectionListHarness {
        val harness = row("romManager")
        harness.state.value = harness.state.value.let {
            it.copy(
                server = server,
                focusedIndex = focusedIndex,
                controls = it.controls.copy(quickNavigation = false)
            )
        }
        return harness
    }

    @Test
    fun `rows follow the connection`() {
        assertEquals(
            listOf("serverHeader", "romManager", "rommAccounts"),
            rommSettings.visibleKeys(ui(ServerState()))
        )
        assertEquals(
            listOf("serverHeader", "romManager", "rommAccounts", "rommSignOut"),
            rommSettings.visibleKeys(ui(offline.copy(connectionStatus = ConnectionStatus.CHECKING)))
        )
        assertEquals(
            listOf("serverHeader", "romManager", "rommAccounts", "rommSignOut") + libraryGroup,
            rommSettings.visibleKeys(ui(offline))
        )
        assertEquals(
            listOf("serverHeader", "romManager", "rommAccounts", "rommNotOnDevice", "rommSignOut") + libraryGroup,
            rommSettings.visibleKeys(ui())
        )
        assertEquals(rows, rommSettings.focusableKeys(ui()))
    }

    @Test
    fun `links open their page or the address form on A`() = withRouter {
        row("romManager").confirms(InputResult.HANDLED) { verify(exactly = 1) { routeStartRommConfig(vm) } }
        row("rommAccounts").confirms(InputResult.HANDLED) {
            verify(exactly = 1) { vm.navigateToSection(SettingsSection.ACCOUNTS) }
        }
        row("syncSettings").confirms(InputResult.HANDLED) {
            verify(exactly = 1) { vm.navigateToSection(SettingsSection.SYNC_SETTINGS) }
        }
    }

    @Test
    fun `sign out asks once and ignores A while it runs`() {
        row("rommSignOut").confirms(InputResult.HANDLED) { verify(exactly = 1) { vm.requestRommSignOut() } }
        row("rommSignOut", online.copy(rommSigningOut = true)).confirms(silentResult) {
            verify(exactly = 0) { vm.requestRommSignOut() }
        }
    }

    @Test
    fun `the library syncs only while the server is online`() = withRouter {
        row("syncLibrary").confirms(InputResult.HANDLED) { verify(exactly = 1) { routeSyncRomm(vm) } }
        row("syncLibrary", offline).confirms(silentResult) { verify(exactly = 0) { routeSyncRomm(vm) } }
    }

    @Test
    fun `not on device steps in edit mode and stops at the ends`() = withRouter {
        val stream = online.copy(notOnDeviceAction = NotOnDeviceAction.STREAM)

        row("rommNotOnDevice").confirms(silentResult) {
            verify(exactly = 0) { routeSetNotOnDeviceAction(vm, any()) }
        }
        row("rommNotOnDevice").adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { routeSetNotOnDeviceAction(vm, NotOnDeviceAction.STREAM) }
        }
        row("rommNotOnDevice", stream).adjusts(-1, InputResult.HANDLED) {
            verify(exactly = 1) { routeSetNotOnDeviceAction(vm, NotOnDeviceAction.DOWNLOAD) }
        }
        row("rommNotOnDevice").adjusts(-1, boundaryResult) {
            verify(exactly = 0) { routeSetNotOnDeviceAction(vm, any()) }
        }
        row("rommNotOnDevice", stream).adjusts(1, boundaryResult) {
            verify(exactly = 0) { routeSetNotOnDeviceAction(vm, any()) }
        }
    }

    @Test
    fun `rows without a value ignore Right, and no row uses X or Y`() {
        (rows - "rommNotOnDevice").forEach { key ->
            assertEquals(key, InputResult.UNHANDLED, row(key).handler.onRight())
        }
        rows.forEach { key ->
            assertEquals(key, InputResult.UNHANDLED, row(key).handler.onContextMenu())
            assertEquals(key, InputResult.UNHANDLED, row(key).handler.onSecondaryAction())
        }
    }

    @Test
    fun `the connect form steps its sign-in method and keeps other presses off the rows`() {
        val configuring = online.copy(rommConfiguring = true, rommAuthMethod = RomMAuthMethod.DEVICE)
        val indices = rommConfigIndices(configuring)

        val method = form(configuring, indices.authMethodIndex)
        assertEquals(InputResult.HANDLED, method.handler.onRight())
        verify(exactly = 1) { method.vm.setRommAuthMethod(RomMAuthMethod.PAIRING_CODE) }

        val connect = form(configuring, indices.connectIndex)
        assertEquals(InputResult.UNHANDLED, connect.handler.onRight())
        assertEquals(InputResult.HANDLED, connect.handler.onNextSection())
        verify(exactly = 0) { connect.vm.setRommAuthMethod(any()) }
        verify(exactly = 0) { connect.vm.jumpToNextSection(any()) }
        assertEquals(InputResult.HANDLED, connect.handler.onConfirm())
        verify(exactly = 1) { connect.vm.connectToRomm() }

        val pairing = form(configuring.copy(rommDevicePairing = true), indices.authMethodIndex)
        assertEquals(InputResult.UNHANDLED, pairing.handler.onRight())
        verify(exactly = 0) { pairing.vm.setRommAuthMethod(any()) }
    }

    @Test
    fun `a group jump past the ends is swallowed`() {
        row("romManager").swallowsGroupJumpsPastTheEnds()
    }
}
