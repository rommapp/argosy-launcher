package com.nendo.argosy.ui.screens.settings.search

import com.nendo.argosy.R
import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.data.model.GameOverlayLayout
import com.nendo.argosy.data.model.OverlayDetail
import com.nendo.argosy.data.model.OverlayGroup
import com.nendo.argosy.domain.model.HomeColumnTheme
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeLayoutSettings
import com.nendo.argosy.ui.screens.settings.OverlaySettingsState
import com.nendo.argosy.ui.screens.settings.SoundState
import com.nendo.argosy.ui.common.DisplayText
import com.nendo.argosy.ui.common.OverlayPageRow
import com.nendo.argosy.ui.common.settingTitleRes
import com.nendo.argosy.ui.input.ButtonGlyphSwaps
import com.nendo.argosy.ui.input.ButtonGlyphs
import com.nendo.argosy.ui.input.FaceIcons
import com.nendo.argosy.ui.screens.settings.DisplayState
import com.nendo.argosy.ui.screens.settings.EmulatorState
import com.nendo.argosy.ui.screens.settings.PlatformEmulatorConfig
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.matchSettingsSearch
import com.nendo.argosy.ui.screens.settings.ConnectionStatus
import com.nendo.argosy.ui.screens.settings.ServerState
import com.nendo.argosy.ui.screens.settings.RASettingsState
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList
import com.nendo.argosy.ui.screens.settings.sections.audioSettings
import com.nendo.argosy.ui.screens.settings.sections.displaysSettings
import com.nendo.argosy.ui.screens.settings.sections.focusIndexOfKey
import com.nendo.argosy.ui.screens.settings.sections.presentationPagesSettings
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import io.mockk.verifyOrder
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSearchRegistryTest {

    @Test
    fun `every section resolves to a source naming that section`() {
        SettingsSection.entries.forEach { section ->
            assertEquals(section, settingsSearchSource(section).section)
        }
    }

    @Test
    fun `every focusable row of a registered layout carries a label`() {
        rowSources().forEach { source ->
            source.layout.allItems.filter(source.layout.isFocusable).forEach { item ->
                assertTrue(
                    "${source.section} row ${source.keyOf(item)} is focusable without a label",
                    item is SearchableSetting
                )
                assertNotEquals(
                    "${source.section} row ${source.keyOf(item)} has an empty label",
                    0,
                    (item as SearchableSetting).labelRes
                )
            }
        }
    }

    @Test
    fun `no registered layout repeats a key`() {
        rowSources().forEach { source ->
            val keys = source.layout.allItems.map(source.keyOf)
            val repeated = keys.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
            assertTrue("${source.section} repeats keys $repeated", repeated.isEmpty())
        }
    }

    @Test
    fun `index ids are unique across every source`() {
        val ui = SettingsUiState(
            display = DisplayState(ambientLedAvailable = true, hasPhysicalSecondaryDisplay = true),
            emulators = EmulatorState(platforms = listOf(platform(1, "SNES", enabled = true))),
            settingsSearch = SettingsSearchState(
                coreOptions = listOf(
                    SettingsSearchCoreOption("snes9x", "Snes9x", "snes9x_region", "Console Region"),
                    SettingsSearchCoreOption("snes9x", "Snes9x", "snes9x_aspect", "Preferred Aspect Ratio")
                )
            )
        )
        val ids = buildSettingsSearchIndex(ui).map { it.target.id }
        val repeated = ids.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
        assertTrue("repeated index ids $repeated", repeated.isEmpty())
    }

    @Test
    fun `rows hidden by live state stay out of the index`() {
        val hidden = buildSettingsSearchIndex(SettingsUiState(display = DisplayState(ambientLedAvailable = false)))
        val shown = buildSettingsSearchIndex(SettingsUiState(display = DisplayState(ambientLedAvailable = true)))
        val ledRow = SettingsSearchTarget.Row(SettingsSection.DISPLAYS, "ambientLedSettings")

        assertFalse(hidden.any { it.target == ledRow })
        assertFalse(hidden.any { (it.target as? SettingsSearchTarget.Row)?.section == SettingsSection.AMBIENT_LED })
        assertTrue(shown.any { it.target == ledRow })
        assertTrue(shown.any { (it.target as? SettingsSearchTarget.Row)?.section == SettingsSection.AMBIENT_LED })
    }

    @Test
    fun `controller, navigation and shortcut rows are found under the page that holds them`() {
        val index = buildSettingsSearchIndex(SettingsUiState())
        val pages = listOf(
            Triple(SettingsSection.CONTROLLER, "swapAB", R.string.settings_search_crumb_controller),
            Triple(SettingsSection.NAVIGATION, "menuWrap", R.string.settings_search_crumb_navigation),
            Triple(SettingsSection.SHORTCUTS, "systemHotkeys", R.string.settings_search_crumb_shortcuts)
        )

        pages.forEach { (section, key, crumb) ->
            val entry = index.single { (it.target as? SettingsSearchTarget.Row)?.key == key }
            assertEquals(SettingsSearchTarget.Row(section, key), entry.target)
            assertEquals(listOf(crumb), entry.path.map { (it as DisplayText.Res).resId })

            val vm = mockk<SettingsViewModel>(relaxed = true)
            (settingsSearchSource(section) as SettingsSearchSource.Rows<*, *>).open(vm)
            verify(exactly = 1) { vm.navigateToSection(section) }
        }
    }

    private val dualScreen = SettingsUiState(display = DisplayState(dualScreenEnabled = true, hasSecondaryDisplay = true))

    @Test
    fun `the presentation and presentation screen pages show their new paths and open under them`() {
        class Moved(
            val section: SettingsSection,
            val parent: SettingsSection,
            val rows: SettingsSectionList,
            val rowKey: String,
            val crumbs: List<Int>,
            val open: (SettingsViewModel) -> Unit
        )
        val presentation = R.string.settings_search_crumb_presentation
        val displays = R.string.settings_search_crumb_displays

        listOf(
            Moved(
                SettingsSection.HOME_SCREEN, SettingsSection.PRESENTATION_PAGES, presentationPagesSettings, "homeScreen",
                listOf(presentation, R.string.settings_search_crumb_home_screen)
            ) { it.navigateToHomeScreen() },
            Moved(
                SettingsSection.LIBRARY_VIEW, SettingsSection.PRESENTATION_PAGES, presentationPagesSettings, "libraryView",
                listOf(presentation, R.string.settings_search_crumb_library_view)
            ) { it.navigateToLibraryView() },
            Moved(
                SettingsSection.BOX_ART, SettingsSection.PRESENTATION_PAGES, presentationPagesSettings, "boxArt",
                listOf(presentation, R.string.settings_search_crumb_box_art)
            ) { it.navigateToBoxArt() },
            Moved(
                SettingsSection.CONTROLLER_GRIP, SettingsSection.DISPLAYS, displaysSettings, "controllerGrip",
                listOf(displays, R.string.settings_search_crumb_controller_grip)
            ) { it.navigateToControllerGrip() },
            Moved(
                SettingsSection.PRESENTATION, SettingsSection.DISPLAYS, displaysSettings, "presentation",
                listOf(displays, R.string.settings_search_crumb_presentation_screen)
            ) { it.navigateToPresentation() }
        ).forEach { moved ->
            val source = settingsSearchSource(moved.section) as SettingsSearchSource.Rows<*, *>
            assertEquals(moved.crumbs, source.path)

            val vm = mockk<SettingsViewModel>(relaxed = true)
            every { vm.uiState } returns MutableStateFlow(dualScreen)
            source.open(vm)
            verifyOrder {
                vm.navigateToSection(moved.parent)
                vm.setFocusIndex(moved.rows.focusIndexOfKey(moved.rowKey, dualScreen))
                moved.open(vm)
            }
        }
    }

    @Test
    fun `rows moved off the interface page are found under displays`() {
        val index = buildSettingsSearchIndex(SettingsUiState())

        listOf("screenOrientation", "controllerGrip", "hideSystemNavigationBar", "hideSystemStatusBar").forEach { key ->
            val entry = index.single { (it.target as? SettingsSearchTarget.Row)?.key == key }
            assertEquals(SettingsSearchTarget.Row(SettingsSection.DISPLAYS, key), entry.target)
            assertEquals(listOf(DisplayText.Res(R.string.settings_search_crumb_displays)), entry.path)
        }
    }

    @Test
    fun `presentation finds its three pages, and the presentation screen page while it can be opened`() {
        fun found(state: SettingsUiState) = searchInEnglish(state, "presentation").map { it.entry.target }
        val pages = listOf("homeScreen", "libraryView", "boxArt")
            .map { SettingsSearchTarget.Row(SettingsSection.PRESENTATION_PAGES, it) }
        val link = SettingsSearchTarget.Row(SettingsSection.DISPLAYS, "presentation")

        assertTrue(found(SettingsUiState()).containsAll(pages))
        assertFalse(link in found(SettingsUiState()))
        assertTrue(found(dualScreen).containsAll(pages + link))
    }

    @Test
    fun `second screen still finds the presentation screen link`() {
        val link = searchInEnglish(dualScreen, "second screen").single()

        assertEquals(SettingsSearchTarget.Row(SettingsSection.DISPLAYS, "presentation"), link.entry.target)
        assertEquals(DisplayText.Res(R.string.settings_displays_presentation_screen_title), link.entry.label)
    }

    private fun searchInEnglish(state: SettingsUiState, query: String): List<SettingsSearchResult> {
        val source = listOf(File("src/main/res/values"), File("app/src/main/res/values"))
            .first { it.isDirectory }
            .resolve("strings_settings.xml")
            .readText()
        val texts = Regex("""<string name="([^"]+)">([^<]*)</string>""").findAll(source)
            .associate { it.groupValues[1] to it.groupValues[2] }
        val names = R.string::class.java.fields
            .filter { it.type == Int::class.javaPrimitiveType }
            .associate { it.getInt(null) to it.name }
        return matchSettingsSearch(buildSettingsSearchIndex(state), query) { text ->
            (text as? DisplayText.Res)?.let { texts[names[it.resId]] }.orEmpty()
        }
    }

    @Test
    fun `the old names of renamed rows are still keywords`() {
        val index = buildSettingsSearchIndex(SettingsUiState())
        fun keywordsOf(section: SettingsSection, key: String) =
            (index.single { it.target == SettingsSearchTarget.Row(section, key) }.keywords.single() as DisplayText.Res)
                .resId

        listOf(
            Triple(SettingsSection.NAVIGATION, "drawerPages", R.string.settings_search_keywords_navigation_pages),
            Triple(SettingsSection.SHORTCUTS, "selectLCombo", R.string.settings_search_keywords_quick_settings),
            Triple(SettingsSection.SHORTCUTS, "selectRCombo", R.string.settings_search_keywords_quick_settings),
            Triple(SettingsSection.AUDIO, "uiSoundsToggle", R.string.settings_search_keywords_sounds),
            Triple(SettingsSection.AUDIO, "bgmToggle", R.string.settings_search_keywords_music),
            Triple(SettingsSection.HOME_SCREEN, "homeBackground", R.string.settings_search_keywords_home_background)
        ).forEach { (section, key, keywords) -> assertEquals(key, keywords, keywordsOf(section, key)) }
    }

    @Test
    fun `every column and stat name finds the row that lists it`() {
        val columns = SettingsUiState(
            display = DisplayState(homeLayout = HomeLayoutSettings(selected = HomeLayoutKind.COLUMNS))
        )
        fun foundIn(state: SettingsUiState, section: SettingsSection, key: String): List<DisplayText> =
            buildSettingsSearchIndex(state).single { it.target == SettingsSearchTarget.Row(section, key) }.keywords

        assertEquals(
            HomeColumnTheme.entries.map { DisplayText.Res(it.settingTitleRes) },
            foundIn(columns, SettingsSection.HOME_SCREEN, "homeColumns")
        )
        assertEquals(
            listOf(
                R.string.settings_presentation_stat_developer, R.string.settings_presentation_stat_release_year,
                R.string.settings_presentation_stat_players, R.string.settings_presentation_stat_genre,
                R.string.settings_presentation_stat_community_rating, R.string.settings_presentation_stat_user_rating,
                R.string.settings_presentation_stat_difficulty, R.string.settings_presentation_stat_play_time,
                R.string.settings_presentation_stat_time_to_beat, R.string.settings_presentation_stat_achievements,
                R.string.settings_presentation_stat_friends
            ).map { DisplayText.Res(it) },
            foundIn(dualScreen, SettingsSection.PRESENTATION, "presentationStats")
        )
    }

    @Test
    fun `sound rows are found under audio and open customize sounds over it`() {
        val soundsOn = SettingsUiState(sounds = SoundState(enabled = true))
        val source = settingsSearchSource(SettingsSection.CUSTOMIZE_SOUNDS) as SettingsSearchSource.Rows<*, *>
        fun soundRows(state: SettingsUiState) = buildSettingsSearchIndex(state)
            .count { (it.target as? SettingsSearchTarget.Row)?.section == SettingsSection.CUSTOMIZE_SOUNDS }

        assertEquals(
            listOf(R.string.settings_search_crumb_audio, R.string.settings_search_crumb_customize_sounds),
            source.path
        )
        assertEquals(16, soundRows(soundsOn))
        assertEquals(0, soundRows(SettingsUiState()))

        val state = MutableStateFlow(soundsOn)
        val vm = mockk<SettingsViewModel>(relaxed = true)
        every { vm.uiState } returns state
        every { vm._uiState } returns state
        source.open(vm)
        verifyOrder {
            vm.navigateToSection(SettingsSection.AUDIO)
            vm.setFocusIndex(audioSettings.focusIndexOfKey("customizeSounds", soundsOn))
        }
        assertEquals(SettingsSection.CUSTOMIZE_SOUNDS, state.value.currentSection)
    }

    @Test
    fun `game button rows are indexed under the name the pad prints`() {
        fun labels(glyphs: ButtonGlyphs) = buildSettingsSearchIndex(SettingsUiState(), glyphs)
            .filter { (it.target as? SettingsSearchTarget.Row)?.section == SettingsSection.GAME_BUTTONS }
            .map { (it.label as DisplayText.Res).resId }

        assertEquals(
            listOf(
                R.string.game_buttons_slot_a,
                R.string.game_buttons_slot_x,
                R.string.game_buttons_slot_y,
                R.string.game_buttons_slot_select
            ),
            labels(ButtonGlyphs())
        )
        assertEquals(
            listOf(
                R.string.game_buttons_slot_cross,
                R.string.game_buttons_slot_square,
                R.string.game_buttons_slot_triangle,
                R.string.game_buttons_slot_start
            ),
            labels(
                ButtonGlyphs(
                    swaps = ButtonGlyphSwaps(ab = false, xy = false, startSelect = true),
                    icons = FaceIcons.SHAPES
                )
            )
        )
    }

    @Test
    fun `retroachievements rows keep their focus order in both login states`() {
        fun found(ra: RASettingsState) = buildSettingsSearchIndex(SettingsUiState(retroAchievements = ra))
            .mapNotNull { it.target as? SettingsSearchTarget.Row }
            .filter { it.section == SettingsSection.RETRO_ACHIEVEMENTS }
            .map { it.key }

        assertEquals(
            listOf("raLogin", "raProxyToggle", "raProxyField"),
            found(RASettingsState(isLoggedIn = false, proxyEnabled = true, canPushToRetroArch = true))
        )
        assertEquals(
            listOf("raLogout", "raWebApiKey", "raPlayMode", "raProxyToggle", "raPushToRetroArch"),
            found(RASettingsState(isLoggedIn = true, proxyEnabled = false, canPushToRetroArch = true))
        )
    }

    @Test
    fun `server gated save rows stay out of the index until a server is paired`() {
        val offline = buildSettingsSearchIndex(SettingsUiState())
        val online = buildSettingsSearchIndex(
            SettingsUiState(server = ServerState(connectionStatus = ConnectionStatus.ONLINE))
        )
        val saveSync = SettingsSearchTarget.Row(SettingsSection.SAVES, "saveSync")
        val cacheLimit = SettingsSearchTarget.Row(SettingsSection.SAVES, "saveCacheLimit")

        assertFalse(offline.any { it.target == saveSync })
        assertTrue(offline.any { it.target == cacheLimit })
        assertTrue(online.any { it.target == saveSync })
    }

    @Test
    fun `only enabled platforms are indexed`() {
        val ui = SettingsUiState(
            emulators = EmulatorState(
                platforms = listOf(platform(1, "SNES", enabled = true), platform(2, "Saturn", enabled = false))
            )
        )

        val targets = enabledPlatformEntries(ui).map { it.target }

        assertEquals(listOf<SettingsSearchTarget>(SettingsSearchTarget.Platform(1)), targets)
    }

    @Test
    fun `core option rows follow the built-in emulator switch`() {
        val option = SettingsSearchCoreOption("snes9x", "Snes9x", "snes9x_region", "Console Region")
        val on = SettingsUiState(
            emulators = EmulatorState(builtinLibretroEnabled = true),
            settingsSearch = SettingsSearchState(coreOptions = listOf(option))
        )
        val off = on.copy(emulators = EmulatorState(builtinLibretroEnabled = false))
        val target = SettingsSearchTarget.CoreOption("snes9x", "snes9x_region")

        assertTrue(buildSettingsSearchIndex(on).any { it.target == target })
        assertFalse(buildSettingsSearchIndex(off).any { it.target == target })
    }

    @Test
    fun `overlay editor rows are found under both interface and the built-in emulator`() {
        val ui = expandedOverlay(builtin = true)
        val pacingHosts = buildSettingsSearchIndex(ui)
            .filter { (it.label as? DisplayText.Res)?.resId == R.string.overlay_setting_frame_pacing }
            .mapNotNull { (it.target as? SettingsSearchTarget.OverlayRow)?.host }
            .toSet()

        assertEquals(setOf(SettingsSection.INTERFACE, SettingsSection.BUILTIN_EMULATOR), pacingHosts)
    }

    @Test
    fun `every overlay editor result lands on its own row and readout`() {
        val ui = expandedOverlay(builtin = true)
        val page = ui.overlay.page
        val targets = buildSettingsSearchIndex(ui).mapNotNull { it.target as? SettingsSearchTarget.OverlayRow }

        assertTrue(targets.isNotEmpty())
        targets.forEach { target ->
            val focus = overlayEditorFocusOf(target.key, page)
            assertNotNull("${target.key} lands nowhere", focus)
            val row = page.rows[focus!!.row]
            assertEquals(target.key.substringBefore(":"), row.key)
            val readout = target.key.substringAfter(":", missingDelimiterValue = "")
            if (readout.isNotEmpty()) assertEquals(readout, page.readoutAt(focus)?.name)
        }
        assertEquals(null, overlayEditorFocusOf("overlayReadouts_STATS:FRAME_PACING", page))
    }

    @Test
    fun `overlay editor rows follow the overlay switch and the built-in emulator switch`() {
        val overlayOff = buildSettingsSearchIndex(
            SettingsUiState(
                emulators = EmulatorState(builtinLibretroEnabled = true),
                overlay = OverlaySettingsState(layout = GameOverlayLayout(enabled = false))
            )
        )
        val builtinOff = buildSettingsSearchIndex(expandedOverlay(builtin = false))

        assertEquals(
            listOf(SettingsSection.INTERFACE, SettingsSection.BUILTIN_EMULATOR).map {
                SettingsSearchTarget.OverlayRow(it, OverlayPageRow.Position(OverlayGroup.PLAYERS).key)
            },
            overlayOff.mapNotNull { it.target as? SettingsSearchTarget.OverlayRow }
        )
        assertEquals(
            setOf(SettingsSection.INTERFACE),
            builtinOff.mapNotNull { (it.target as? SettingsSearchTarget.OverlayRow)?.host }.toSet()
        )
    }

    private fun expandedOverlay(builtin: Boolean) = SettingsUiState(
        emulators = EmulatorState(builtinLibretroEnabled = builtin),
        overlay = OverlaySettingsState(
            layout = GameOverlayLayout(enabled = true, detail = OverlayDetail.EXPANDED),
            hasRoot = true
        )
    )

    @Test
    fun `matches rank label prefix, then label infix, then keyword`() {
        val keywordOnly = entry("a", "Brightness", keywords = "dim")
        val infix = entry("b", "Screen dimmer")
        val prefix = entry("c", "Dim level")

        val results = matchSettingsSearch(listOf(keywordOnly, infix, prefix), " dim ") { it.text() }

        assertEquals(listOf("c", "b", "a"), results.map { (it.entry.target as SettingsSearchTarget.Row).key })
        assertEquals(0, results[0].matchStart)
        assertEquals(7, results[1].matchStart)
        assertEquals(3, results[1].matchLength)
        assertEquals(-1, results[2].matchStart)
    }

    @Test
    fun `a blank query matches nothing`() {
        assertTrue(matchSettingsSearch(listOf(entry("a", "Dim level")), "  ") { it.text() }.isEmpty())
    }

    private fun rowSources(): List<SettingsSearchSource.Rows<Any, Any?>> =
        SettingsSection.entries.mapNotNull { section ->
            @Suppress("UNCHECKED_CAST")
            settingsSearchSource(section) as? SettingsSearchSource.Rows<Any, Any?>
        }

    private fun platform(id: Long, name: String, enabled: Boolean) = PlatformEmulatorConfig(
        platform = PlatformEntity(
            id = id,
            slug = name.lowercase(),
            name = name,
            shortName = name,
            romExtensions = "",
            syncEnabled = enabled
        ),
        selectedEmulator = null,
        isUserConfigured = false,
        availableEmulators = emptyList()
    )

    private fun entry(key: String, label: String, keywords: String? = null) = SettingsSearchEntry(
        target = SettingsSearchTarget.Row(SettingsSection.DISPLAYS, key),
        label = DisplayText.Raw(label),
        keywords = listOfNotNull(keywords).map { DisplayText.Raw(it) },
        path = emptyList()
    )

    private fun DisplayText.text(): String = (this as DisplayText.Raw).text
}
