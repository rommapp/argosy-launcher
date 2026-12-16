package com.nendo.argosy.ui.components

import com.nendo.argosy.domain.model.ColumnsConfig
import com.nendo.argosy.domain.model.GamesLayoutCount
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
    fun `every columns field but the count is a switch`() {
        homeLayoutFieldsFor(HomeLayoutKind.COLUMNS)
            .filter { it != HomeLayoutSettingField.COLUMNS_COUNT }
            .forEach { field ->
                assertTrue(field.name, field.isToggle)
                assertEquals(field.name, columns, adjustHomeLayoutField(columns, field, 1))
                assertFalse(field.name, isHomeLayoutFieldAtBound(columns, field, 1))
            }
    }

    @Test
    fun `columns leads with the info band and the games per column`() {
        assertEquals(
            listOf(HomeLayoutSettingField.COLUMNS_INFO_BAND, HomeLayoutSettingField.COLUMNS_COUNT),
            homeLayoutFieldsFor(HomeLayoutKind.COLUMNS).take(2)
        )
    }

    @Test
    fun `left and right step the columns count, stop at its ends and touch no other layout`() {
        val field = HomeLayoutSettingField.COLUMNS_COUNT

        val up = adjustHomeLayoutField(columns, field, 1)
        val down = adjustHomeLayoutField(columns, field, -1)
        val all = columns.copy(columns = ColumnsConfig(count = GamesLayoutCount.ALL))
        val five = columns.copy(columns = ColumnsConfig(count = GamesLayoutCount.FIVE))

        assertFalse(field.isToggle)
        assertEquals(GamesLayoutCount.THIRTY, up.columns.count)
        assertEquals(GamesLayoutCount.TEN, down.columns.count)
        assertEquals(columns.autoGrid, up.autoGrid)
        assertEquals(columns.carousel, up.carousel)
        assertTrue(isHomeLayoutFieldAtBound(all, field, 1))
        assertTrue(isHomeLayoutFieldAtBound(five, field, -1))
        assertFalse(isHomeLayoutFieldAtBound(columns, field, 1))
        assertEquals(all, adjustHomeLayoutField(all, field, 1))
        assertEquals(columns, toggleHomeLayoutField(columns, field))
    }

    @Test
    fun `confirm flips the info band and platform columns`() {
        val flipped = listOf(
            HomeLayoutSettingField.COLUMNS_INFO_BAND,
            HomeLayoutSettingField.COLUMNS_PLATFORMS
        ).fold(columns) { settings, field -> toggleHomeLayoutField(settings, field) }

        assertFalse(flipped.columns.showInfoBand)
        assertFalse(flipped.columns.showPlatformColumns)
        assertEquals(columns.autoGrid, flipped.autoGrid)
    }
}
