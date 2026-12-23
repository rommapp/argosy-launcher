package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.primitives.ValueRowKind
import com.nendo.argosy.ui.screens.settings.RASettingsState
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SyncSettingsState
import com.nendo.argosy.ui.screens.settings.delegates.RASettingsDelegate
import com.nendo.argosy.ui.screens.settings.routeLogoutFromRA
import com.nendo.argosy.ui.screens.settings.routeShowRALoginForm
import io.mockk.confirmVerified
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

private const val GENERAL_ROUTER_KT = "com.nendo.argosy.ui.screens.settings.SettingsGeneralRouterKt"

class RASettingsSectionListTest {

    @get:Rule
    val viewModelScopeRule = ViewModelScopeRule()

    private val signedOut = RASettingsState()
    private val signedIn = RASettingsState(
        isLoggedIn = true,
        username = "player",
        proxyEnabled = true,
        canPushToRetroArch = true
    )
    private val signedInRows = listOf(
        "raLogout", "raWebApiKey", "raPlayMode", "raProxyToggle", "raProxyField", "raPushToRetroArch"
    )

    private class Row(val harness: SectionListHarness, val ra: RASettingsDelegate)

    private fun ui(ra: RASettingsState = signedIn, secureSaves: Boolean = true) =
        SettingsUiState(retroAchievements = ra, syncSettings = SyncSettingsState(secureSaves = secureSaves))

    private fun row(key: String, ui: SettingsUiState = ui()): Row {
        val ra = mockk<RASettingsDelegate>(relaxed = true)
        val harness = SectionListHarness(
            SettingsSection.RETRO_ACHIEVEMENTS,
            raSettings,
            key,
            ui,
            parent = SettingsSection.MAIN
        )
        every { harness.vm.raDelegate } returns ra
        return Row(harness, ra)
    }

    @Test
    fun `signed out shows the introduction, sign in and the proxy`() {
        val withoutProxy =
            listOf("raIntro", "raLoginSpacer", "raLogin", "raProxySpacer", "raProxyHeader", "raProxyToggle")

        assertEquals(withoutProxy, raSettings.visibleKeys(ui(signedOut)))
        assertEquals(
            withoutProxy + "raProxyField",
            raSettings.visibleKeys(ui(signedOut.copy(proxyEnabled = true, canPushToRetroArch = true)))
        )
    }

    @Test
    fun `signed in shows the account, pending unlocks and RetroArch when they apply`() {
        val account = listOf("raAccountSpacer", "raAccountHeader", "raLogout", "raWebApiKey", "raPlayMode")
        val proxy = listOf("raProxySpacer", "raProxyHeader", "raProxyToggle")
        val plain = RASettingsState(isLoggedIn = true)

        assertEquals(listOf("raSignedIn") + account + proxy, raSettings.visibleKeys(ui(plain)))
        assertEquals(
            listOf("raSignedIn", "raPendingSync") + account + proxy + "raProxyField" +
                "raRetroArchSpacer" + "raRetroArchHeader" + "raPushToRetroArch",
            raSettings.visibleKeys(ui(signedIn.copy(pendingAchievementsCount = 2)))
        )
        assertEquals(signedInRows, raSettings.focusableKeys(ui()))
    }

    @Test
    fun `the play mode row is locked without secure saves and keeps its place`() {
        val locked = ui(secureSaves = false)

        assertEquals(
            signedInRows.map { if (it == "raPlayMode") "raPlayModeLocked" else it },
            raSettings.focusableKeys(locked)
        )
        val pressed = row("raPlayModeLocked", locked)
        pressed.harness.confirms(silentResult) { confirmVerified(pressed.ra) }
        assertEquals(InputResult.UNHANDLED, pressed.harness.handler.onRight())
    }

    @Test
    fun `play mode steps in edit mode and stops at the ends`() {
        fun at(mode: String) = row("raPlayMode", ui(signedIn.copy(defaultToHardcore = mode)))
        fun steps(from: String, direction: Int, to: String) {
            val stepped = at(from)
            stepped.harness.adjusts(direction, InputResult.HANDLED) {
                verify(exactly = 1) { stepped.ra.setDefaultToHardcore(settingsTestScope, to) }
            }
        }

        val untouched = at("casual")
        untouched.harness.confirms(silentResult) { confirmVerified(untouched.ra) }
        steps("casual", 1, "hardcore")
        steps("casual", -1, "ask")
        steps("unknown", 1, "casual")
        listOf("ask" to -1, "hardcore" to 1).forEach { (mode, direction) ->
            val stopped = at(mode)
            stopped.harness.adjusts(direction, boundaryResult) { confirmVerified(stopped.ra) }
        }
    }

    @Test
    fun `account rows run on A`() = withStaticMock(GENERAL_ROUTER_KT) {
        every { routeShowRALoginForm(any()) } returns Unit
        every { routeLogoutFromRA(any()) } returns Unit

        row("raLogin", ui(signedOut)).harness.confirms(InputResult.HANDLED) {
            verify(exactly = 1) { routeShowRALoginForm(vm) }
        }
        row("raLogout").harness.confirms(InputResult.HANDLED) { verify(exactly = 1) { routeLogoutFromRA(vm) } }
        row("raLogout", ui(signedIn.copy(isLoggingOut = true))).harness.confirms(silentResult) {
            verify(exactly = 0) { routeLogoutFromRA(vm) }
        }
        val webApiKey = row("raWebApiKey")
        webApiKey.harness.confirms(openListResult) { verify(exactly = 1) { webApiKey.ra.openWebApiKeyEditor() } }
        row("raPushToRetroArch").harness.confirms(InputResult.HANDLED) {
            verify(exactly = 1) { vm.pushRACredentialsToRetroArch() }
        }
    }

    @Test
    fun `the proxy switch flips on A and its address opens the keyboard`() {
        listOf(true, false).forEach { on ->
            val proxy = row("raProxyToggle", ui(signedIn.copy(proxyEnabled = on)))
            proxy.harness.confirms(InputResult.HANDLED) {
                verify(exactly = 1) { proxy.ra.setProxyEnabled(settingsTestScope, !on) }
            }
        }
        val address = row("raProxyField")
        address.harness.confirms(InputResult.HANDLED) {
            verify(exactly = 1) { address.ra.setFocusField(address.harness.state.value.focusedIndex) }
        }
    }

    @Test
    fun `rows without a value ignore Right, and no row uses X or Y`() {
        assertEquals(InputResult.UNHANDLED, row("raLogin", ui(signedOut)).harness.handler.onRight())
        (signedInRows - "raPlayMode").forEach { key ->
            assertEquals(key, InputResult.UNHANDLED, row(key).harness.handler.onRight())
        }
        signedInRows.forEach { key ->
            assertEquals(key, InputResult.UNHANDLED, row(key).harness.handler.onContextMenu())
            assertEquals(key, InputResult.UNHANDLED, row(key).harness.handler.onSecondaryAction())
        }
    }

    @Test
    fun `the login form takes the presses instead of the rows`() {
        val covered = row("raPlayMode")
        val harness = covered.harness
        harness.state.value = harness.state.value.let {
            it.copy(
                retroAchievements = signedIn.copy(showLoginForm = true),
                focusedIndex = 1,
                controls = it.controls.copy(quickNavigation = false)
            )
        }

        assertEquals(InputResult.HANDLED, harness.handler.onConfirm())
        assertEquals(InputResult.UNHANDLED, harness.handler.onRight())
        assertEquals(InputResult.HANDLED, harness.handler.onNextSection())

        verify(exactly = 1) { covered.ra.setFocusField(1) }
        confirmVerified(covered.ra)
        verify(exactly = 0) { harness.vm.jumpToNextSection(any()) }
    }

    @Test
    fun `Left and Right outside edit mode leave the play mode alone`() {
        val focused = row("raPlayMode")
        focused.harness.claim(ValueRowKind.Adjust)

        assertEquals(InputResult.UNHANDLED, focused.harness.handler.onRight())

        confirmVerified(focused.ra)
    }

    @Test
    fun `a group jump past the ends is swallowed`() {
        row("raLogout").harness.swallowsGroupJumpsPastTheEnds()
    }
}
