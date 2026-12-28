package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.data.preferences.MilestoneNoticeMode
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.SocialAuthStatus
import com.nendo.argosy.ui.screens.settings.SocialState
import com.nendo.argosy.ui.screens.settings.search.SettingsSearchTarget
import com.nendo.argosy.ui.screens.settings.search.buildSettingsSearchIndex
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SocialSectionListTest {

    @get:Rule
    val viewModelScopeRule = ViewModelScopeRule()

    private val connected = SocialState(
        authStatus = SocialAuthStatus.CONNECTED,
        username = "player",
        avatarDoodle = "doodle"
    )

    private class Switch(
        val key: String,
        val at: SocialState.(Boolean) -> SocialState,
        val write: SettingsViewModel.(Boolean) -> Unit
    )

    private val freeSwitches = listOf(
        Switch("useDoodleAvatar", { copy(avatarUseDoodle = it) }, { setSocialAvatarUseDoodle(it) }),
        Switch("onlineStatus", { copy(onlineStatusEnabled = it) }, { setSocialOnlineStatus(it) })
    )
    private val onlineSwitches = listOf(
        Switch("showNowPlaying", { copy(showNowPlaying = it) }, { setSocialShowNowPlaying(it) }),
        Switch("notifyFriendOnline", { copy(notifyFriendOnline = it) }, { setSocialNotifyFriendOnline(it) }),
        Switch("notifyFriendPlaying", { copy(notifyFriendPlaying = it) }, { setSocialNotifyFriendPlaying(it) }),
        Switch(
            "suppressInGame",
            { copy(suppressNotificationsInGame = it) },
            { setSocialSuppressNotificationsInGame(it) }
        )
    )
    private val rows = listOf(
        "accountInfo", "editAvatar", "useDoodleAvatar", "onlineStatus", "showNowPlaying",
        "notifyFriendOnline", "notifyFriendPlaying", "suppressInGame", "quayPassEnabled", "unlink"
    )

    private fun ui(social: SocialState = connected) = SettingsUiState(social = social)

    private fun row(key: String, social: SocialState = connected) =
        SectionListHarness(SettingsSection.SOCIAL, socialSettings, key, ui(social), parent = SettingsSection.MAIN)

    private fun panel(status: SocialAuthStatus): SectionListHarness {
        val harness = row("accountInfo")
        harness.state.value = harness.state.value.copy(social = SocialState(authStatus = status), focusedIndex = 0)
        return harness
    }

    @Test
    fun `the doodle switch shows only with a doodle`() {
        val expected = listOf(
            "accountHeader", "accountInfo", "editAvatar", "useDoodleAvatar",
            "privacySpacer", "privacyHeader", "onlineStatus", "showNowPlaying",
            "notificationsSpacer", "notificationsHeader",
            "notifyFriendOnline", "notifyFriendPlaying", "suppressInGame",
            "quayPassSpacer", "quayPassHeader", "quayPassEnabled",
            "unlinkSpacer", "unlink"
        )

        assertEquals(expected, socialSettings.visibleKeys(ui()))
        assertEquals(expected - "useDoodleAvatar", socialSettings.visibleKeys(ui(connected.copy(avatarDoodle = null))))
        assertEquals(rows, socialSettings.focusableKeys(ui()))
    }

    @Test
    fun `the milestones row waits for a linked account and a server that has them`() {
        val offered = ui().copy(milestoneNotices = MilestoneNoticeMode.COMPACT)

        assertEquals(rows.takeWhile { it != "quayPassEnabled" } + "milestoneNotices" + listOf("quayPassEnabled", "unlink"),
            socialSettings.focusableKeys(offered))
        assertEquals(
            emptyList<String>(),
            socialSettings.visibleKeys(offered.copy(social = SocialState(authStatus = SocialAuthStatus.NOT_LINKED)))
        )
    }

    @Test
    fun `no row shows or is found by search until the account is linked`() {
        (SocialAuthStatus.entries - SocialAuthStatus.CONNECTED).forEach { status ->
            val signedOut = ui(SocialState(authStatus = status))
            assertEquals(emptyList<String>(), socialSettings.visibleKeys(signedOut))
            assertEquals(
                emptyList<SettingsSearchTarget.Row>(),
                buildSettingsSearchIndex(signedOut).mapNotNull { it.target as? SettingsSearchTarget.Row }
                    .filter { it.section == SettingsSection.SOCIAL }
            )
        }
    }

    @Test
    fun `A runs the button of each sign-in panel`() {
        listOf(SocialAuthStatus.NOT_LINKED, SocialAuthStatus.ERROR).forEach { status ->
            panel(status).confirms(InputResult.HANDLED) { verify(exactly = 1) { vm.startSocialAuth() } }
        }
        panel(SocialAuthStatus.AWAITING_AUTH).confirms(InputResult.HANDLED) {
            verify(exactly = 1) { vm.cancelSocialAuth() }
        }
        panel(SocialAuthStatus.CONNECTING).confirms(InputResult.UNHANDLED) {
            verify(exactly = 0) { vm.startSocialAuth() }
            verify(exactly = 0) { vm.cancelSocialAuth() }
        }
    }

    @Test
    fun `account rows open the avatar editor or do nothing on A`() {
        row("accountInfo").confirms(InputResult.HANDLED) { verify(exactly = 0) { vm.openAvatarEditor() } }
        row("editAvatar").confirms(InputResult.HANDLED) { verify(exactly = 1) { vm.openAvatarEditor() } }
        row("unlink").confirms(InputResult.HANDLED) { verify(exactly = 1) { vm.logoutSocial() } }
    }

    @Test
    fun `switches flip both ways on A`() {
        (freeSwitches + onlineSwitches).forEach { switch ->
            listOf(true, false).forEach { on ->
                val state = switch.at.invoke(connected, on)
                row(switch.key, state).confirms(toggleResult) {
                    verify(exactly = 1) { switch.write.invoke(vm, !on) }
                }
            }
        }
    }

    @Test
    fun `switches that need online status change nothing while it is off`() {
        onlineSwitches.forEach { switch ->
            listOf(true, false).forEach { on ->
                val state = switch.at.invoke(connected, on).copy(onlineStatusEnabled = false)
                row(switch.key, state).confirms(toggleResult) {
                    verify(exactly = 0) { switch.write.invoke(vm, any()) }
                }
            }
        }
    }

    @Test
    fun `quay pass asks for permission before turning on`() {
        row("quayPassEnabled").confirms(toggleResult) {
            verify(exactly = 1) { vm.requestEnableQuayPass() }
            verify(exactly = 0) { vm.setQuayPassEnabled(any()) }
        }
        row("quayPassEnabled", connected.copy(quayPassEnabled = true)).confirms(toggleResult) {
            verify(exactly = 1) { vm.setQuayPassEnabled(false) }
            verify(exactly = 0) { vm.requestEnableQuayPass() }
        }
    }

    @Test
    fun `no row takes Right, X or Y`() {
        rows.forEach { key ->
            assertEquals(key, InputResult.UNHANDLED, row(key).handler.onRight())
            assertEquals(key, InputResult.UNHANDLED, row(key).handler.onContextMenu())
            assertEquals(key, InputResult.UNHANDLED, row(key).handler.onSecondaryAction())
        }
    }

    @Test
    fun `a group jump past the ends is swallowed`() {
        row("accountInfo").swallowsGroupJumpsPastTheEnds()
    }
}
