package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.data.preferences.MediaAudioLanguage
import com.nendo.argosy.data.preferences.MediaDownloadQuality
import com.nendo.argosy.data.preferences.MediaStreamingQuality
import com.nendo.argosy.data.preferences.MediaSubtitleLanguage
import com.nendo.argosy.data.preferences.MediaSubtitleMode
import com.nendo.argosy.data.remote.ssl.ClientCertTarget
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.primitives.ValueRowKind
import com.nendo.argosy.ui.screens.common.ClientCertDelegate
import com.nendo.argosy.ui.screens.settings.JellyfinState
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.delegates.JellyfinSettingsDelegate
import io.mockk.confirmVerified
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class JellyfinSectionListTest {

    @get:Rule
    val viewModelScopeRule = ViewModelScopeRule()

    private val signedOut = JellyfinState(serverUrl = "http://media.local")
    private val signedIn = signedOut.copy(isSignedIn = true, userName = "player")

    private val subtitleDetailKeys = listOf("jellyfinSubtitleLanguage", "jellyfinBurnInSubtitles")
    private val belowServerKeys = listOf(
        "jellyfinLibrarySpacer", "jellyfinLibraryHeader", "jellyfinSyncLibrary",
        "jellyfinPlaybackSpacer", "jellyfinPlaybackHeader",
        "jellyfinStreamingQuality", "jellyfinAudioLanguage", "jellyfinSubtitles"
    ) + subtitleDetailKeys + listOf(
        "jellyfinConfirmPlayerExit",
        "jellyfinDownloadsSpacer", "jellyfinDownloadsHeader", "jellyfinDownloadQuality", "jellyfinMediaLocation",
        "jellyfinPrivacySpacer", "jellyfinPrivacyHeader", "jellyfinSharePresence"
    )
    private val listKeys =
        listOf("jellyfinAudioLanguage", "jellyfinSubtitles", "jellyfinSubtitleLanguage", "jellyfinDownloadQuality")
    private val switchKeys = listOf("jellyfinBurnInSubtitles", "jellyfinConfirmPlayerExit", "jellyfinSharePresence")
    private val plainKeys = listOf(
        "jellyfinServer", "jellyfinAccount", "jellyfinPasswordSignIn", "jellyfinClientCertificate",
        "jellyfinSyncLibrary", "jellyfinMediaLocation"
    )

    private class Row(
        val harness: SectionListHarness,
        val jellyfin: JellyfinSettingsDelegate,
        val certificates: ClientCertDelegate
    )

    private fun ui(state: JellyfinState) = SettingsUiState(jellyfin = state)

    private fun row(key: String, state: JellyfinState = signedIn): Row {
        val jellyfin = mockk<JellyfinSettingsDelegate>(relaxed = true)
        val certificates = mockk<ClientCertDelegate>(relaxed = true)
        val harness = SectionListHarness(
            SettingsSection.JELLYFIN,
            jellyfinSettings,
            key,
            ui(state),
            parent = SettingsSection.MAIN
        )
        every { harness.vm.jellyfinDelegate } returns jellyfin
        every { harness.vm.clientCertDelegate } returns certificates
        return Row(harness, jellyfin, certificates)
    }

    @Test
    fun `without a server only the address and certificate show`() {
        assertEquals(
            listOf("jellyfinServerHeader", "jellyfinServer", "jellyfinClientCertificate"),
            jellyfinSettings.visibleKeys(ui(JellyfinState()))
        )
    }

    @Test
    fun `the server group follows each step of signing in`() {
        fun serverGroup(state: JellyfinState) =
            jellyfinSettings.visibleKeys(ui(state)).takeWhile { it != "jellyfinLibrarySpacer" }
                .drop(2)

        val code = signedOut.copy(quickConnectRequested = true, quickConnectCode = "123456")
        val refused = signedOut.copy(signInError = "Refused", passwordFallbackOffered = true)

        assertEquals(listOf("jellyfinAccount", "jellyfinClientCertificate"), serverGroup(signedOut))
        assertEquals(
            listOf("jellyfinAccount", "jellyfinQuickConnectCode", "jellyfinClientCertificate"),
            serverGroup(code)
        )
        assertEquals(
            listOf("jellyfinAccount", "jellyfinSignInError", "jellyfinPasswordSignIn", "jellyfinClientCertificate"),
            serverGroup(refused)
        )
        assertEquals(
            listOf("jellyfinAccount", "jellyfinClientCertificate"),
            serverGroup(refused.copy(isSignedIn = true))
        )
    }

    @Test
    fun `turning subtitles off hides their details`() {
        val server = listOf("jellyfinServerHeader", "jellyfinServer", "jellyfinAccount", "jellyfinClientCertificate")

        assertEquals(server + belowServerKeys, jellyfinSettings.visibleKeys(ui(signedIn)))
        assertEquals(
            server + belowServerKeys - subtitleDetailKeys.toSet(),
            jellyfinSettings.visibleKeys(ui(signedIn.copy(subtitleMode = MediaSubtitleMode.OFF)))
        )
    }

    @Test
    fun `every focusable row is covered here`() {
        val everything = signedOut.copy(passwordFallbackOffered = true)

        assertEquals(
            (plainKeys + listKeys + switchKeys + "jellyfinStreamingQuality").toSet(),
            jellyfinSettings.focusableKeys(ui(everything)).toSet()
        )
    }

    @Test
    fun `the account row signs in, cancels or asks before signing out`() {
        row("jellyfinAccount", signedOut).harness.confirms(InputResult.HANDLED) {
            verify(exactly = 1) { vm.requestJellyfinSignIn() }
        }
        row("jellyfinAccount", signedOut.copy(quickConnectRequested = true)).harness.confirms(InputResult.HANDLED) {
            verify(exactly = 1) { vm.cancelJellyfinSignIn() }
            verify(exactly = 0) { vm.requestJellyfinSignIn() }
        }
        val signOut = row("jellyfinAccount")
        signOut.harness.confirms(openListResult) { verify(exactly = 1) { signOut.jellyfin.requestSignOut() } }
    }

    @Test
    fun `server, password, certificate and folder rows open on A`() {
        row("jellyfinServer").harness.confirms(InputResult.HANDLED) {
            verify(exactly = 1) { vm.startJellyfinConfig() }
        }
        row("jellyfinPasswordSignIn", signedOut.copy(passwordFallbackOffered = true)).harness
            .confirms(InputResult.HANDLED) { verify(exactly = 1) { vm.showJellyfinLoginForm() } }
        val certificate = row("jellyfinClientCertificate")
        certificate.harness.confirms(openListResult) {
            verify(exactly = 1) { certificate.certificates.openManager(ClientCertTarget.JELLYFIN) }
        }
        val folder = row("jellyfinMediaLocation")
        folder.harness.confirms(InputResult.HANDLED) {
            verify(exactly = 1) { folder.jellyfin.openMediaLocationPicker(settingsTestScope) }
        }
    }

    @Test
    fun `the library syncs only while signed in and idle`() {
        val ready = row("jellyfinSyncLibrary")
        ready.harness.confirms(InputResult.HANDLED) {
            verify(exactly = 1) { ready.jellyfin.syncLibrary(settingsTestScope) }
        }
        listOf(signedOut, signedIn.copy(isSyncingLibrary = true)).forEach { state ->
            val disabled = row("jellyfinSyncLibrary", state)
            disabled.harness.confirms(silentResult) { confirmVerified(disabled.jellyfin) }
        }
    }

    @Test
    fun `streaming quality steps in edit mode and stops at the ends`() {
        fun at(quality: MediaStreamingQuality) = row("jellyfinStreamingQuality", signedIn.copy(streamingQuality = quality))

        val untouched = at(MediaStreamingQuality.HIGH)
        untouched.harness.confirms(silentResult) { confirmVerified(untouched.jellyfin) }
        val next = at(MediaStreamingQuality.HIGH)
        next.harness.adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { next.jellyfin.setStreamingQuality(settingsTestScope, MediaStreamingQuality.MEDIUM) }
        }
        val first = at(MediaStreamingQuality.entries.first())
        first.harness.adjusts(-1, boundaryResult) { confirmVerified(first.jellyfin) }
        val last = at(MediaStreamingQuality.entries.last())
        last.harness.adjusts(1, boundaryResult) { confirmVerified(last.jellyfin) }
    }

    @Test
    fun `lists open on A and cycle in edit mode`() {
        val cycles = mapOf<String, (JellyfinSettingsDelegate, Int) -> Unit>(
            "jellyfinAudioLanguage" to { target, by -> target.cycleAudioLanguage(settingsTestScope, by) },
            "jellyfinSubtitles" to { target, by -> target.cycleSubtitleMode(settingsTestScope, by) },
            "jellyfinSubtitleLanguage" to { target, by -> target.cycleSubtitleLanguage(settingsTestScope, by) },
            "jellyfinDownloadQuality" to { target, by -> target.cycleDownloadQuality(settingsTestScope, by) }
        )
        assertEquals(listKeys.toSet(), cycles.keys)
        cycles.forEach { (key, cycle) ->
            row(key).harness.confirms(openListResult) { verify(exactly = 1) { vm.requestEnumPicker(key) } }
            listOf(-1, 1).forEach { direction ->
                val stepped = row(key)
                stepped.harness.adjusts(direction, InputResult.HANDLED) {
                    verify(exactly = 1) { cycle(stepped.jellyfin, direction) }
                }
            }
        }
    }

    @Test
    fun `picking from a list writes the picked option`() {
        val picked = row("jellyfinServer")
        fun pick(key: String, index: Int) =
            jellyfinSettings.listChoice(key).selectAt(picked.harness.vm, picked.harness.state.value, index)

        pick("jellyfinAudioLanguage", 1)
        pick("jellyfinSubtitles", 0)
        pick("jellyfinSubtitleLanguage", 2)
        pick("jellyfinDownloadQuality", 3)

        verify(exactly = 1) { picked.jellyfin.setAudioLanguage(settingsTestScope, MediaAudioLanguage.entries[1]) }
        verify(exactly = 1) { picked.jellyfin.setSubtitleMode(settingsTestScope, MediaSubtitleMode.entries[0]) }
        verify(exactly = 1) {
            picked.jellyfin.setSubtitleLanguage(settingsTestScope, MediaSubtitleLanguage.entries[2])
        }
        verify(exactly = 1) { picked.jellyfin.setDownloadQuality(settingsTestScope, MediaDownloadQuality.entries[3]) }
    }

    @Test
    fun `switches flip both ways on A`() {
        listOf(true, false).forEach { on ->
            val state = signedIn.copy(burnInImageSubtitles = on, confirmPlayerExit = on, sharePresence = on)
            val burnIn = row("jellyfinBurnInSubtitles", state)
            burnIn.harness.confirms(toggleResult) {
                verify(exactly = 1) { burnIn.jellyfin.setBurnInImageSubtitles(settingsTestScope, !on) }
            }
            val exit = row("jellyfinConfirmPlayerExit", state)
            exit.harness.confirms(toggleResult) {
                verify(exactly = 1) { exit.jellyfin.setConfirmPlayerExit(settingsTestScope, !on) }
            }
            val presence = row("jellyfinSharePresence", state)
            presence.harness.confirms(toggleResult) {
                verify(exactly = 1) { presence.jellyfin.setSharePresence(settingsTestScope, !on) }
            }
        }
    }

    @Test
    fun `rows without a value ignore Right, and no row uses X or Y`() {
        val everything = signedOut.copy(passwordFallbackOffered = true)
        (plainKeys + switchKeys).forEach { key ->
            assertEquals(key, InputResult.UNHANDLED, row(key, everything).harness.handler.onRight())
        }
        jellyfinSettings.focusableKeys(ui(everything)).forEach { key ->
            assertEquals(key, InputResult.UNHANDLED, row(key, everything).harness.handler.onContextMenu())
            assertEquals(key, InputResult.UNHANDLED, row(key, everything).harness.handler.onSecondaryAction())
        }
    }

    @Test
    fun `an open form takes the presses instead of the rows`() {
        listOf(signedIn.copy(configuring = true), signedIn.copy(showLoginForm = true)).forEach { form ->
            val covered = row("jellyfinStreamingQuality")
            val harness = covered.harness
            harness.state.value = harness.state.value.let {
                it.copy(jellyfin = form, controls = it.controls.copy(quickNavigation = false))
            }
            harness.claim(ValueRowKind.Adjust)
            harness.handler.onConfirm()

            assertEquals(boundaryResult, harness.handler.onRight())
            assertEquals(InputResult.HANDLED, harness.handler.onNextSection())

            confirmVerified(covered.jellyfin)
            verify(exactly = 0) { harness.vm.jumpToNextSection(any()) }
        }
        val config = row("jellyfinServer").harness
        config.state.value = config.state.value.copy(jellyfin = signedIn.copy(configuring = true))
        assertEquals(InputResult.HANDLED, config.handler.onConfirm())
        verify(exactly = 1) { config.vm.setJellyfinConfigFocusField(0) }
        verify(exactly = 0) { config.vm.startJellyfinConfig() }
    }

    @Test
    fun `a group jump past the ends is swallowed`() {
        row("jellyfinServer").harness.swallowsGroupJumpsPastTheEnds()
    }
}
