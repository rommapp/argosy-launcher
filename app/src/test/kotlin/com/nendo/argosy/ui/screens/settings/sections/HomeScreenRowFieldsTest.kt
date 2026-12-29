package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeLayoutSettings
import com.nendo.argosy.ui.components.HomeLayoutSettingField
import com.nendo.argosy.ui.screens.settings.DisplayState
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.menu.SettingsItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeScreenRowFieldsTest {

    private fun visibleItems(kind: HomeLayoutKind): List<SettingsItem> = homeScreenSettings.layout
        .visibleItems(SettingsUiState(display = DisplayState(homeLayout = HomeLayoutSettings(selected = kind))))

    private fun shownFields(kind: HomeLayoutKind): List<HomeLayoutSettingField> =
        visibleItems(kind)
            .mapNotNull { item -> HomeLayoutSettingField.entries.firstOrNull { item.key == rowKey(it) } }

    private fun rowKey(field: HomeLayoutSettingField) = "layoutField_${field.name}"

    @Test
    fun `the sections row shows for every layout but the custom grid`() {
        assertEquals(
            HomeLayoutKind.entries - HomeLayoutKind.CUSTOM_GRID,
            HomeLayoutKind.entries.filter { kind -> visibleItems(kind).any { it.key == "homeSections" } }
        )
    }

    @Test
    fun `each layout shows its own count row and no other`() {
        val counts = listOf(
            HomeLayoutSettingField.CAROUSEL_COUNT,
            HomeLayoutSettingField.GAMES_COUNT,
            HomeLayoutSettingField.COLUMNS_COUNT
        )

        assertEquals(
            listOf(HomeLayoutSettingField.CAROUSEL_COUNT),
            shownFields(HomeLayoutKind.CAROUSEL).filter { it in counts }
        )
        assertEquals(
            listOf(HomeLayoutSettingField.GAMES_COUNT),
            shownFields(HomeLayoutKind.AUTO_GRID).filter { it in counts }
        )
        assertEquals(
            listOf(HomeLayoutSettingField.COLUMNS_COUNT),
            shownFields(HomeLayoutKind.COLUMNS).filter { it in counts }
        )
        assertTrue(shownFields(HomeLayoutKind.CUSTOM_GRID).none { it in counts })
    }

}
