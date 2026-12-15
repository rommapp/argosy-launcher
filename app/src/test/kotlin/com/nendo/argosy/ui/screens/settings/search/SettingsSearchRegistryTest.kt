package com.nendo.argosy.ui.screens.settings.search

import com.nendo.argosy.R
import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.data.model.GameOverlayLayout
import com.nendo.argosy.data.model.OverlayDetail
import com.nendo.argosy.ui.common.OverlaySettingRows
import com.nendo.argosy.ui.screens.settings.OverlaySettingsState
import com.nendo.argosy.ui.screens.settings.sections.builtinOverlayFirstFocusIndex
import com.nendo.argosy.ui.screens.settings.sections.builtinOverlayRowAt
import com.nendo.argosy.ui.screens.settings.sections.builtinOverlayRows
import com.nendo.argosy.ui.common.DisplayText
import com.nendo.argosy.ui.input.ButtonGlyphSwaps
import com.nendo.argosy.ui.input.ButtonGlyphs
import com.nendo.argosy.ui.input.FaceIcons
import com.nendo.argosy.ui.screens.settings.DisplayState
import com.nendo.argosy.ui.screens.settings.EmulatorState
import com.nendo.argosy.ui.screens.settings.PlatformEmulatorConfig
import com.nendo.argosy.ui.screens.settings.SettingsSection
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.matchSettingsSearch
import com.nendo.argosy.ui.screens.settings.ConnectionStatus
import com.nendo.argosy.ui.screens.settings.ServerState
import com.nendo.argosy.ui.screens.settings.sections.RAItem
import com.nendo.argosy.ui.screens.settings.sections.RALayoutState
import com.nendo.argosy.ui.screens.settings.sections.raLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
        val loggedOut = RALayoutState(isLoggedIn = false, proxyEnabled = true, canPushToRetroArch = true)
        val loggedIn = RALayoutState(isLoggedIn = true, proxyEnabled = false, canPushToRetroArch = true)

        assertEquals(
            listOf(RAItem.Login, RAItem.ProxyToggle, RAItem.ProxyField),
            raLayout.focusableItems(loggedOut)
        )
        assertEquals(
            listOf(RAItem.Logout, RAItem.WebApiKey, RAItem.PlayMode, RAItem.ProxyToggle, RAItem.PushToRetroArch),
            raLayout.focusableItems(loggedIn)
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
    fun `overlay rows are found under both interface and the built-in emulator`() {
        val ui = SettingsUiState(
            emulators = EmulatorState(builtinLibretroEnabled = true),
            overlay = OverlaySettingsState(
                layout = GameOverlayLayout(enabled = true, detail = OverlayDetail.EXPANDED),
                hasRoot = true
            )
        )
        val index = buildSettingsSearchIndex(ui)
        val pacing = OverlaySettingRows.visible(ui.overlay.layout, canDrag = true, hasRoot = true)
            .single { it.label == R.string.overlay_setting_frame_pacing }
        val sections = index.mapNotNull { it.target as? SettingsSearchTarget.Row }
            .filter { it.key == pacing.key }
            .map { it.section }
            .toSet()

        assertEquals(setOf(SettingsSection.INTERFACE, SettingsSection.BUILTIN_EMULATOR), sections)
    }

    @Test
    fun `a built-in overlay result opens on its own row`() {
        val ui = SettingsUiState(
            emulators = EmulatorState(builtinLibretroEnabled = true),
            overlay = OverlaySettingsState(layout = GameOverlayLayout(enabled = true))
        )
        val source = settingsSearchSource(SettingsSection.BUILTIN_EMULATOR) as SettingsSearchSource.Rows<*, *>
        builtinOverlayRows(ui).forEachIndexed { i, row ->
            val focus = source.focusIndexOf(row.key, ui)
            assertEquals(builtinOverlayFirstFocusIndex(ui) + i, focus)
            assertEquals(row.key, builtinOverlayRowAt(focus, ui)?.key)
        }
    }

    @Test
    fun `built-in overlay rows follow the built-in emulator switch`() {
        val off = SettingsUiState(
            emulators = EmulatorState(builtinLibretroEnabled = false),
            overlay = OverlaySettingsState(layout = GameOverlayLayout(enabled = true))
        )
        assertFalse(
            buildSettingsSearchIndex(off).any {
                (it.target as? SettingsSearchTarget.Row)?.let { row ->
                    row.section == SettingsSection.BUILTIN_EMULATOR && row.key.startsWith("overlay")
                } == true
            }
        )
    }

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
        keywords = keywords?.let { DisplayText.Raw(it) },
        path = emptyList()
    )

    private fun DisplayText.text(): String = (this as DisplayText.Raw).text
}
