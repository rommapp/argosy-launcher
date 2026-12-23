package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.primitives.ValueRowKind
import com.nendo.argosy.ui.screens.settings.AmbientAudioState
import com.nendo.argosy.ui.screens.settings.ServerState
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import io.mockk.confirmVerified
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ThemeMusicSectionListTest {

    @get:Rule
    val viewModelScopeRule = ViewModelScopeRule()

    private val scope = settingsTestScope
    private val on = AmbientAudioState(enabled = true, volume = 10, gameVolume = 50)

    private fun ui(audio: AmbientAudioState, serverMusic: Boolean = true) =
        SettingsUiState(ambientAudio = audio, server = ServerState(musicApiSupported = serverMusic))

    private fun row(key: String, audio: AmbientAudioState = on) = SectionListHarness(
        SettingsSection.THEME_MUSIC,
        themeMusicSettings,
        key,
        ui(audio),
        parent = SettingsSection.AUDIO
    )

    @Test
    fun `music off shows the switch alone`() {
        assertEquals(listOf("bgmToggle"), themeMusicSettings.visibleKeys(ui(AmbientAudioState(enabled = false))))
    }

    @Test
    fun `every row is on screen in order`() {
        assertEquals(
            listOf(
                "bgmToggle", "bgmVolume", "gameMusicVolume", "bgmPlaylist", "browseServerMusic", "browseLocalMusic",
                "bgmShuffle", "gameDetailTheme", "storageSpacer", "storageHeader", "musicLocation"
            ),
            themeMusicSettings.visibleKeys(ui(on))
        )
    }

    @Test
    fun `a server without music hides the browse and game theme rows`() {
        assertEquals(
            listOf(
                "bgmToggle", "bgmVolume", "gameMusicVolume", "bgmPlaylist", "browseLocalMusic", "bgmShuffle",
                "musicLocation"
            ),
            themeMusicSettings.focusableKeys(ui(on, serverMusic = false))
        )
    }

    @Test
    fun `switches flip on A with their own sounds and ignore Right`() {
        row("bgmToggle", on.copy(enabled = false)).confirms(InputResult.toggled(true)) {
            verify(exactly = 1) { music.setEnabled(scope, true) }
        }
        row("bgmToggle").confirms(InputResult.toggled(false, SoundType.SILENT)) {
            verify(exactly = 1) { music.setEnabled(scope, false) }
        }
        row("bgmShuffle").confirms(InputResult.toggled(true)) {
            verify(exactly = 1) { music.setShuffle(scope, true) }
        }
        row("gameDetailTheme", on.copy(gameDetailThemeEnabled = true)).confirms(InputResult.toggled(false)) {
            verify(exactly = 1) { music.setGameDetailTheme(scope, false) }
        }
        listOf("bgmToggle", "bgmShuffle", "gameDetailTheme").forEach { key ->
            assertEquals(key, InputResult.UNHANDLED, row(key).handler.onRight())
        }
    }

    @Test
    fun `volumes step in edit mode only and A alone changes nothing`() {
        row("bgmVolume").adjusts(1, InputResult.HANDLED) { verify(exactly = 1) { music.adjustVolume(scope, 1) } }
        row("gameMusicVolume").adjusts(-1, InputResult.HANDLED) {
            verify(exactly = 1) { music.adjustGameVolume(scope, -1) }
        }
        listOf("bgmVolume", "gameMusicVolume").forEach { key ->
            row(key).confirms(silentResult) { confirmVerified(music) }

            val focused = row(key)
            focused.claim(ValueRowKind.Adjust)
            assertEquals(key, InputResult.UNHANDLED, focused.handler.onRight())
            assertEquals(key, InputResult.HANDLED, focused.handler.onLeft())
            confirmVerified(focused.music)
        }
    }

    @Test
    fun `links open on A and ignore Right`() {
        row("bgmPlaylist").confirms(InputResult.HANDLED) { verify(exactly = 1) { music.openPlaylistManager(scope) } }
        row("browseServerMusic").confirms(InputResult.HANDLED) { verify(exactly = 1) { music.openMusicBrowser(scope) } }
        row("browseLocalMusic").confirms(InputResult.HANDLED) {
            verify(exactly = 1) { music.openAddMusicBrowser(scope) }
        }
        row("musicLocation").confirms(InputResult.HANDLED) { verify(exactly = 1) { vm.openMusicLocationPicker() } }
        listOf("bgmPlaylist", "browseServerMusic", "browseLocalMusic", "musicLocation").forEach { key ->
            assertEquals(key, InputResult.UNHANDLED, row(key).handler.onRight())
        }
    }

    @Test
    fun `Y resets a moved music folder and does nothing elsewhere`() {
        val moved = on.copy(musicDirPath = "/custom", defaultMusicDirPath = "/default")
        val reset = row("musicLocation", moved)

        assertEquals(InputResult.HANDLED, reset.handler.onSecondaryAction())
        verify(exactly = 1) { reset.vm.resetMusicLocation() }

        val atDefault = row("musicLocation")
        val otherRow = row("bgmShuffle", moved)
        assertEquals(InputResult.UNHANDLED, atDefault.handler.onSecondaryAction())
        assertEquals(InputResult.UNHANDLED, otherRow.handler.onSecondaryAction())
        verify(exactly = 0) { atDefault.vm.resetMusicLocation() }
        verify(exactly = 0) { otherRow.vm.resetMusicLocation() }
    }

    @Test
    fun `a group jump past either end is swallowed`() {
        row("bgmToggle").swallowsGroupJumpsPastTheEnds()
    }
}
