package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeLayoutSettings
import com.nendo.argosy.ui.screens.settings.DisplayState
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.menu.SettingsSectionList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PixelLookRowsTest {

    private fun rows(list: SettingsSectionList, kind: HomeLayoutKind): List<String> {
        val state = SettingsUiState(display = DisplayState(homeLayout = HomeLayoutSettings().choosing(kind)))
        return list.layout.focusableItems(state).map { it.key }
    }

    @Test
    fun `theme keeps only what the 16-bit look uses`() {
        assertEquals(
            listOf(
                "style", "theme", "accentColor", "retroAccentFrom", "retroAccentStrength", "retroWindowShade",
                "retroCoverColors", "retroShell", "retroBackdrop", "retroNotices", "retroScanlines", "iconPack"
            ),
            rows(themeSettings, HomeLayoutKind.RETRO)
        )
        assertTrue(rows(themeSettings, HomeLayoutKind.COLUMNS).containsAll(listOf("tintBleed", "surfaceMaterial", "backdrop", "fonts")))
    }

    @Test
    fun `box art keeps no effects in the 16-bit look`() {
        val shown = rows(boxArtSettings, HomeLayoutKind.RETRO)

        assertTrue("shape" in shown)
        assertTrue(shown.none { it in setOf("cornerRadius", "outerEffect", "glowIntensity", "innerEffect", "borderStyle") })
        assertTrue("outerEffect" in rows(boxArtSettings, HomeLayoutKind.COLUMNS))
    }

    @Test
    fun `the 16-bit settings show only with that style`() {
        assertTrue(rows(themeSettings, HomeLayoutKind.CAROUSEL).none { it.startsWith("retro") })
    }

    @Test
    fun `the 16-bit style has no Home layout to pick`() {
        val state = SettingsUiState(display = DisplayState(homeLayout = HomeLayoutSettings().choosing(HomeLayoutKind.RETRO)))
        val shown = homeScreenSettings.layout.visibleItems(state).map { it.key }

        assertEquals("contentHeader", shown.first())
        assertTrue("homeSections" in shown)
    }
}
