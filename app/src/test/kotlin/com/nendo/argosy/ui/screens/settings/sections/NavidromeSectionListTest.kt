package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.NavidromeConnectionStatus
import com.nendo.argosy.ui.screens.settings.NavidromeState
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.delegates.NavidromeSettingsDelegate
import io.mockk.confirmVerified
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class NavidromeSectionListTest {

    @get:Rule
    val viewModelScopeRule = ViewModelScopeRule()

    private val signedOut = NavidromeState(serverUrl = "http://music.local")
    private val signedIn = signedOut.copy(
        isSignedIn = true,
        userName = "player",
        connectionStatus = NavidromeConnectionStatus.CONNECTED
    )
    private val rows = listOf("navidromeServer", "navidromeAccount", "navidromeConnection")

    private class Row(val harness: SectionListHarness, val navidrome: NavidromeSettingsDelegate)

    private fun ui(state: NavidromeState) = SettingsUiState(navidrome = state)

    private fun row(key: String, state: NavidromeState = signedIn): Row {
        val navidrome = mockk<NavidromeSettingsDelegate>(relaxed = true)
        val harness = SectionListHarness(
            SettingsSection.NAVIDROME,
            navidromeSettings,
            key,
            ui(state),
            parent = SettingsSection.MAIN
        )
        every { harness.vm.navidromeDelegate } returns navidrome
        return Row(harness, navidrome)
    }

    private fun SectionListHarness.openForm(form: NavidromeState) {
        state.value = state.value.copy(navidrome = form)
    }

    @Test
    fun `rows follow the server and the sign-in`() {
        assertEquals(
            listOf("navidromeServerHeader", "navidromeServer"),
            navidromeSettings.visibleKeys(ui(NavidromeState()))
        )
        assertEquals(
            listOf("navidromeServerHeader", "navidromeServer", "navidromeAccount"),
            navidromeSettings.visibleKeys(ui(signedOut))
        )
        assertEquals(listOf("navidromeServerHeader") + rows, navidromeSettings.visibleKeys(ui(signedIn)))
        assertEquals(rows, navidromeSettings.focusableKeys(ui(signedIn)))
    }

    @Test
    fun `the server row opens the address form on A`() {
        row("navidromeServer").harness.confirms(InputResult.HANDLED) {
            verify(exactly = 1) { vm.startNavidromeConfig() }
        }
    }

    @Test
    fun `the account row signs in or asks before signing out`() {
        val login = row("navidromeAccount", signedOut)
        login.harness.confirms(InputResult.HANDLED) {
            verify(exactly = 1) { vm.showNavidromeLoginForm() }
            confirmVerified(login.navidrome)
        }
        val logout = row("navidromeAccount")
        logout.harness.confirms(openListResult) {
            verify(exactly = 1) { logout.navidrome.requestSignOut() }
            verify(exactly = 0) { vm.showNavidromeLoginForm() }
        }
    }

    @Test
    fun `the connection row checks again unless a check is running`() {
        listOf(NavidromeConnectionStatus.CONNECTED, NavidromeConnectionStatus.FAILED).forEach { status ->
            val ready = row("navidromeConnection", signedIn.copy(connectionStatus = status))
            ready.harness.confirms(InputResult.HANDLED) {
                verify(exactly = 1) { ready.navidrome.checkConnection(settingsTestScope) }
            }
        }
        val checking = row(
            "navidromeConnection",
            signedIn.copy(connectionStatus = NavidromeConnectionStatus.CHECKING)
        )
        checking.harness.confirms(silentResult) { confirmVerified(checking.navidrome) }
    }

    @Test
    fun `no row takes Right, X or Y`() {
        rows.forEach { key ->
            assertEquals(key, InputResult.UNHANDLED, row(key).harness.handler.onRight())
            assertEquals(key, InputResult.UNHANDLED, row(key).harness.handler.onContextMenu())
            assertEquals(key, InputResult.UNHANDLED, row(key).harness.handler.onSecondaryAction())
        }
    }

    @Test
    fun `an open form takes A instead of the rows`() {
        val config = row("navidromeServer").harness
        config.openForm(signedIn.copy(configuring = true))
        assertEquals(InputResult.HANDLED, config.handler.onConfirm())
        verify(exactly = 1) { config.vm.setNavidromeConfigFocusField(0) }
        verify(exactly = 0) { config.vm.startNavidromeConfig() }

        val login = row("navidromeServer").harness
        login.openForm(signedOut.copy(showLoginForm = true))
        assertEquals(InputResult.HANDLED, login.handler.onConfirm())
        verify(exactly = 1) { login.vm.setNavidromeLoginFocusField(0) }
        verify(exactly = 0) { login.vm.startNavidromeConfig() }
    }
}
