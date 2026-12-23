package com.nendo.argosy.ui.screens.settings.sections

import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeLayoutSettings
import com.nendo.argosy.ui.components.HomeLayoutSettingField
import com.nendo.argosy.ui.screens.settings.DisplayState
import com.nendo.argosy.ui.screens.settings.SettingsUiState
import com.nendo.argosy.ui.screens.settings.menu.SettingsItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeScreenRowFieldsTest {

    private fun shownFields(kind: HomeLayoutKind): List<HomeLayoutSettingField> =
        homeScreenSettings.layout
            .visibleItems(SettingsUiState(display = DisplayState(homeLayout = HomeLayoutSettings(selected = kind))))
            .mapNotNull { item -> HomeLayoutSettingField.entries.firstOrNull { item.key == rowKey(it) } }

    private fun rowKey(field: HomeLayoutSettingField) = "layoutField_${field.name}"

    @Test
    fun `the picks switch shows for the carousel and the games layout only`() {
        assertTrue(HomeLayoutSettingField.RAIL_RECOMMENDATIONS in shownFields(HomeLayoutKind.CAROUSEL))
        assertTrue(HomeLayoutSettingField.RAIL_RECOMMENDATIONS in shownFields(HomeLayoutKind.AUTO_GRID))
        assertFalse(HomeLayoutSettingField.RAIL_RECOMMENDATIONS in shownFields(HomeLayoutKind.COLUMNS))
        assertFalse(HomeLayoutSettingField.RAIL_RECOMMENDATIONS in shownFields(HomeLayoutKind.CUSTOM_GRID))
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

    @Test
    fun `the picks switch sits in the content section beside the media switches`() {
        val items = homeScreenSettings.layout.allItems
        val index = items.indexOfFirst { it.key == rowKey(HomeLayoutSettingField.RAIL_RECOMMENDATIONS) }

        assertEquals("contentHeader", items.take(index).last { it is SettingsItem.Header }.key)
        assertEquals(rowKey(HomeLayoutSettingField.RAIL_MEDIA_LIBRARIES), items[index + 1].key)
    }
}
