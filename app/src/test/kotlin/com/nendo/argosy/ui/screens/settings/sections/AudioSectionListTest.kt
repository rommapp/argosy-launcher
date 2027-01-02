package com.nendo.argosy.ui.screens.settings.sections

import android.content.Context
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.SoundFeedbackManager
import com.nendo.argosy.ui.primitives.ValueRowKind
import com.nendo.argosy.ui.screens.settings.AmbientAudioState
import com.nendo.argosy.ui.screens.settings.AudiobookServerUi
import com.nendo.argosy.ui.screens.settings.AudiobookshelfState
import com.nendo.argosy.ui.screens.settings.ServerState
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SoundState
import com.nendo.argosy.ui.screens.settings.delegates.VolumeLevels
import com.nendo.argosy.ui.screens.settings.menu.SettingsRow
import com.nendo.argosy.ui.screens.settings.routeNavigateToMusic
import com.nendo.argosy.ui.screens.settings.routePopSection
import io.mockk.confirmVerified
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AudioSectionListTest {

    @get:Rule
    val viewModelScopeRule = ViewModelScopeRule()

    private val scope = settingsTestScope
    private val player = mockk<SoundFeedbackManager>(relaxed = true)
    private val music = AmbientAudioState(enabled = true, volume = 10, gameVolume = 50)

    private fun ui(
        sounds: Boolean = true,
        music: AmbientAudioState = this.music,
        serverMusic: Boolean = true
    ) = SettingsUiState(
        sounds = SoundState(enabled = sounds),
        ambientAudio = music,
        server = ServerState(musicApiSupported = serverMusic)
    )

    private fun row(key: String, ui: SettingsUiState = ui()): SectionListHarness {
        val harness = SectionListHarness(SettingsSection.AUDIO, audioSettings, key, ui)
        every { harness.vm.soundManager } returns player
        return harness
    }

    private val soundRows = listOf("soundsHeader", "uiSoundsToggle", "uiVolume", "customizeSounds")
    private val musicRows = listOf(
        "musicSpacer", "musicHeader", "bgmToggle", "bgmVolume",
        "playbackSpacer", "playbackHeader", "gameMusicVolume", "bgmShuffle", "gameDetailTheme",
        "playlistSpacer", "playlistHeader", "bgmPlaylist", "browseServerMusic", "browseLocalMusic", "musicLocation"
    )

    @Test
    fun `every row is on screen in order`() {
        assertEquals(soundRows + musicRows, audioSettings.visibleKeys(ui()))
    }

    @Test
    fun `each switch hides its own rows and leaves the others`() {
        val musicOff = music.copy(enabled = false)

        assertEquals(listOf("soundsHeader", "uiSoundsToggle") + musicRows, audioSettings.visibleKeys(ui(sounds = false)))
        assertEquals(
            soundRows + listOf("musicSpacer", "musicHeader", "bgmToggle"),
            audioSettings.visibleKeys(ui(music = musicOff))
        )
        assertEquals(
            listOf("uiSoundsToggle", "bgmToggle"),
            audioSettings.focusableKeys(ui(sounds = false, music = musicOff))
        )
    }

    @Test
    fun `the book volume shows while signed in, with music on or off, and steps on its own`() {
        val server = AudiobookServerUi("s", "https://books.example", "reader", isSignedIn = true)
        val books = AudiobookshelfState(servers = listOf(server.copy(id = "out", isSignedIn = false), server))
        val signedIn = ui().copy(audiobookshelf = books)
        val musicOff = ui(music = music.copy(enabled = false)).copy(audiobookshelf = books)

        assertEquals(
            listOf("gameMusicVolume", "gameBookVolume", "bgmShuffle"),
            audioSettings.visibleKeys(signedIn).dropWhile { it != "gameMusicVolume" }.take(3)
        )
        assertEquals(
            listOf("playbackSpacer", "playbackHeader", "gameBookVolume"),
            audioSettings.visibleKeys(musicOff).takeLast(3)
        )
        row("gameBookVolume", signedIn).adjusts(-1, InputResult.HANDLED) {
            verify(exactly = 1) { this@adjusts.music.adjustBookGameVolume(scope, -1) }
        }
    }

    @Test
    fun `a server without music hides its browse and game theme rows`() {
        assertEquals(
            listOf(
                "uiSoundsToggle", "uiVolume", "customizeSounds", "bgmToggle", "bgmVolume", "gameMusicVolume",
                "bgmShuffle", "bgmPlaylist", "browseLocalMusic", "musicLocation"
            ),
            audioSettings.focusableKeys(ui(serverMusic = false))
        )
    }

    @Test
    fun `every row of the old sounds and music pages is on one page, once`() {
        val oldSounds = listOf("uiSoundsToggle", "uiVolume") +
            SoundType.entries.filterNot { it == SoundType.SILENT }.map { "soundType_${it.name}" }
        val oldMusic = listOf(
            "bgmToggle", "bgmVolume", "gameMusicVolume", "bgmPlaylist", "browseServerMusic", "browseLocalMusic",
            "bgmShuffle", "gameDetailTheme", "musicLocation", "gameBookVolume"
        )
        val rows = (audioSettings.layout.allItems + customizeSoundsSettings.layout.allItems)
            .filterIsInstance<SettingsRow>()
            .map { it.key }

        assertEquals((oldSounds + oldMusic + "customizeSounds").sorted(), rows.sorted())
    }

    @Test
    fun `turning sounds on plays the toggle sound itself and turning them off is silent`() {
        row("uiSoundsToggle", ui(sounds = false)).confirms(InputResult.toggled(true, SoundType.SILENT)) {
            verify(exactly = 1) { sounds.setSoundEnabled(scope, true) }
            verify(exactly = 1) { player.setEnabled(true) }
            verify(exactly = 1) { player.playSound(SoundType.TOGGLE) }
        }
        row("uiSoundsToggle").confirms(InputResult.toggled(false, SoundType.SILENT)) {
            verify(exactly = 1) { sounds.setSoundEnabled(scope, false) }
            confirmVerified(player)
        }
    }

    @Test
    fun `music switches flip on A with their own sounds`() {
        row("bgmToggle", ui(music = music.copy(enabled = false))).confirms(InputResult.toggled(true)) {
            verify(exactly = 1) { this@confirms.music.setEnabled(scope, true) }
        }
        row("bgmToggle").confirms(InputResult.toggled(false, SoundType.SILENT)) {
            verify(exactly = 1) { this@confirms.music.setEnabled(scope, false) }
        }
        row("bgmShuffle").confirms(InputResult.toggled(true)) {
            verify(exactly = 1) { this@confirms.music.setShuffle(scope, true) }
        }
        row("gameDetailTheme", ui(music = music.copy(gameDetailThemeEnabled = true)))
            .confirms(InputResult.toggled(false)) {
                verify(exactly = 1) { this@confirms.music.setGameDetailTheme(scope, false) }
            }
    }

    @Test
    fun `volumes step in edit mode only and A alone changes nothing`() {
        row("uiVolume").adjusts(-1, InputResult.HANDLED) {
            verify(exactly = 1) { sounds.adjustSoundVolume(scope, -1) }
        }
        row("bgmVolume").adjusts(1, InputResult.HANDLED) {
            verify(exactly = 1) { this@adjusts.music.adjustVolume(scope, 1) }
        }
        row("gameMusicVolume").adjusts(-1, InputResult.HANDLED) {
            verify(exactly = 1) { this@adjusts.music.adjustGameVolume(scope, -1) }
        }
        listOf("uiVolume", "bgmVolume", "gameMusicVolume").forEach { key ->
            row(key).confirms(silentResult) {
                confirmVerified(sounds)
                confirmVerified(this@confirms.music)
            }

            val focused = row(key)
            focused.claim(ValueRowKind.Adjust)
            assertEquals(key, InputResult.UNHANDLED, focused.handler.onRight())
            confirmVerified(focused.sounds)
            confirmVerified(focused.music)
        }
    }

    @Test
    fun `music volume shows its step out of all the steps`() {
        val context = mockk<Context>()
        every { context.getString(eq(R.string.settings_music_volume_step), *anyVararg()) } answers {
            call.invocation.args.drop(1)
                .flatMap { if (it is Array<*>) it.toList() else listOf(it) }
                .joinToString(" / ")
        }
        val slider = audioSettings.item("bgmVolume") as SettingsRow.Slider
        fun label(volume: Int) = slider.valueText(context, ui(music = music.copy(volume = volume)))

        assertEquals(
            listOf("1 / 5", "2 / 5", "3 / 5", "4 / 5", "5 / 5"),
            VolumeLevels.AMBIENT_AUDIO.map(::label)
        )
        assertEquals("5 / 5", label(100))
        assertEquals(1..5, slider.range)
    }

    @Test
    fun `the other volumes still show a percentage`() {
        val context = mockk<Context>()
        val sounds = audioSettings.item("uiVolume") as SettingsRow.Slider
        val inGames = audioSettings.item("gameMusicVolume") as SettingsRow.Slider
        val state = ui().copy(sounds = SoundState(enabled = true, volume = 40))

        assertEquals("40%", sounds.valueText(context, state))
        assertEquals("50%", inGames.valueText(context, state))
    }

    @Test
    fun `links open on A`() {
        row("bgmPlaylist").confirms(InputResult.HANDLED) {
            verify(exactly = 1) { this@confirms.music.openPlaylistManager(scope) }
        }
        row("browseServerMusic").confirms(InputResult.HANDLED) {
            verify(exactly = 1) { this@confirms.music.openMusicBrowser(scope) }
        }
        row("browseLocalMusic").confirms(InputResult.HANDLED) {
            verify(exactly = 1) { this@confirms.music.openAddMusicBrowser(scope) }
        }
        row("musicLocation").confirms(InputResult.HANDLED) { verify(exactly = 1) { vm.openMusicLocationPicker() } }
    }

    @Test
    fun `customize sounds opens its page and Back returns to the row`() {
        val harness = row("customizeSounds")
        val focus = harness.state.value.focusedIndex

        harness.confirms(InputResult.HANDLED) {
            assertEquals(SettingsSection.CUSTOMIZE_SOUNDS, state.value.currentSection)
        }
        assertTrue(routePopSection(harness.vm))
        assertEquals(SettingsSection.AUDIO, harness.state.value.currentSection)
        assertEquals(focus, harness.state.value.focusedIndex)
    }

    @Test
    fun `the storage music tile opens audio on the music switch and Back returns to storage`() {
        listOf(true, false).forEach { soundsOn ->
            val harness = row("uiSoundsToggle", ui(sounds = soundsOn))
            harness.state.value = harness.state.value.copy(currentSection = SettingsSection.STORAGE)

            routeNavigateToMusic(harness.vm)

            val opened = harness.state.value
            assertEquals(SettingsSection.AUDIO, opened.currentSection)
            assertEquals("bgmToggle", audioSettings.focusedRow(opened)?.key)
            assertEquals(SettingsSection.STORAGE, opened.backStack.last().section)
        }
    }

    @Test
    fun `rows without a value ignore Right`() {
        listOf(
            "uiSoundsToggle", "customizeSounds", "bgmToggle", "bgmShuffle", "gameDetailTheme", "bgmPlaylist",
            "browseServerMusic", "browseLocalMusic", "musicLocation"
        ).forEach { key -> assertEquals(key, InputResult.UNHANDLED, row(key).handler.onRight()) }
    }

    @Test
    fun `Y resets a moved music folder and does nothing elsewhere`() {
        val moved = ui(music = music.copy(musicDirPath = "/custom", defaultMusicDirPath = "/default"))
        val reset = row("musicLocation", moved)

        assertEquals(InputResult.HANDLED, reset.handler.onSecondaryAction())
        verify(exactly = 1) { reset.vm.resetMusicLocation() }

        listOf(row("musicLocation"), row("bgmShuffle", moved)).forEach { other ->
            assertEquals(InputResult.UNHANDLED, other.handler.onSecondaryAction())
            verify(exactly = 0) { other.vm.resetMusicLocation() }
        }
    }
}
