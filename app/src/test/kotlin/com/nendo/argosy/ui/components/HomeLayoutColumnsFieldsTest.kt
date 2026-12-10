package com.nendo.argosy.ui.components

import com.nendo.argosy.domain.model.HomeColumnTheme
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeLayoutSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeLayoutColumnsFieldsTest {

    private val columns = HomeLayoutSettings(selected = HomeLayoutKind.COLUMNS)

    @Test
    fun `columns offers a switch for every picked theme`() {
        val themes = homeLayoutFieldsFor(HomeLayoutKind.COLUMNS).mapNotNull { it.columnTheme }

        assertEquals(HomeColumnTheme.entries, themes)
    }

    @Test
    fun `every columns field is shown only while columns is selected`() {
        homeLayoutFieldsFor(HomeLayoutKind.COLUMNS).forEach { field ->
            assertTrue(isHomeLayoutFieldShown(columns, field))
            assertFalse(isHomeLayoutFieldShown(columns.copy(selected = HomeLayoutKind.CAROUSEL), field))
        }
    }

    @Test
    fun `confirm on a theme switch hides it and confirm again shows it`() {
        val hidden = toggleHomeLayoutField(columns, HomeLayoutSettingField.COLUMNS_THEME_GATHERING_DUST)
        val shown = toggleHomeLayoutField(hidden, HomeLayoutSettingField.COLUMNS_THEME_GATHERING_DUST)

        assertEquals(setOf(HomeColumnTheme.GATHERING_DUST), hidden.columns.hiddenThemes)
        assertTrue(shown.columns.hiddenThemes.isEmpty())
    }

    @Test
    fun `left and right leave a theme switch alone`() {
        val field = HomeLayoutSettingField.COLUMNS_THEME_FAVORITES

        assertTrue(field.isToggle)
        assertEquals(columns, adjustHomeLayoutField(columns, field, -1))
        assertEquals(columns, adjustHomeLayoutField(columns, field, 1))
    }

    @Test
    fun `every switch field flips on confirm and every other field does not`() {
        HomeLayoutSettingField.entries.forEach { field ->
            val base = HomeLayoutSettings(selected = HomeLayoutKind.COLUMNS)
            assertEquals(field.name, field.isToggle, toggleHomeLayoutField(base, field) != base)
        }
    }

    @Test
    fun `every columns field is a switch`() {
        homeLayoutFieldsFor(HomeLayoutKind.COLUMNS).forEach { field ->
            assertTrue(field.name, field.isToggle)
            assertEquals(field.name, columns, adjustHomeLayoutField(columns, field, 1))
            assertFalse(field.name, isHomeLayoutFieldAtBound(columns, field, 1))
        }
    }

    @Test
    fun `columns leads with the info band and show every game`() {
        assertEquals(
            listOf(HomeLayoutSettingField.COLUMNS_INFO_BAND, HomeLayoutSettingField.COLUMNS_SHOW_ALL),
            homeLayoutFieldsFor(HomeLayoutKind.COLUMNS).take(2)
        )
    }

    @Test
    fun `confirm flips show every game, the info band and platform columns`() {
        val flipped = listOf(
            HomeLayoutSettingField.COLUMNS_SHOW_ALL,
            HomeLayoutSettingField.COLUMNS_INFO_BAND,
            HomeLayoutSettingField.COLUMNS_PLATFORMS
        ).fold(columns) { settings, field -> toggleHomeLayoutField(settings, field) }

        assertTrue(flipped.columns.showAllGames)
        assertFalse(flipped.columns.showInfoBand)
        assertFalse(flipped.columns.showPlatformColumns)
        assertEquals(columns.autoGrid, flipped.autoGrid)
    }
}
