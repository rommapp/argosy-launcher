package com.nendo.argosy.data.repository

import org.junit.Assert.assertEquals
import org.junit.Test

class AppListFilterTest {

    private val installed = InstalledApp("emu.installed", "Emu", isSystemApp = false)
    private val other = InstalledApp("emu.other", "Other", isSystemApp = false)
    private val shownSystem = InstalledApp("sys.settings", "Settings", isSystemApp = true)
    private val defaultSystem = InstalledApp("sys.files", "Files", isSystemApp = true)
    private val all = listOf(installed, other, shownSystem, defaultSystem)

    @Test
    fun `the page lists installed apps and system apps the player added`() {
        val listed = all.filter { AppListFilter.isListed(it, visibleSystemApps = setOf(shownSystem.packageName)) }
        assertEquals(listOf(installed, other, shownSystem), listed)
    }

    @Test
    fun `no system app is listed until the player adds one`() {
        val listed = all.filter { AppListFilter.isListed(it, visibleSystemApps = emptySet()) }
        assertEquals(listOf(installed, other), listed)
    }

    @Test
    fun `full list puts the listed apps before the other system apps`() {
        val grouped = AppListFilter.listedThenSystem(
            listOf(defaultSystem, other, shownSystem, installed),
            visibleSystemApps = setOf(shownSystem.packageName),
            appOrder = listOf(shownSystem.packageName, defaultSystem.packageName)
        )
        assertEquals(listOf(shownSystem, installed, other, defaultSystem), grouped)
    }

    @Test
    fun `custom order leads and unordered apps follow by label`() {
        val apps = listOf(
            InstalledApp("a", "Alpha", false),
            InstalledApp("b", "beta", false),
            InstalledApp("c", "Charlie", false)
        )
        val ordered = AppListFilter.ordered(apps, appOrder = listOf("c"))
        assertEquals(listOf("c", "a", "b"), ordered.map { it.packageName })
    }

    @Test
    fun `no custom order keeps the incoming order`() {
        val apps = listOf(InstalledApp("z", "Zed", false), InstalledApp("a", "Alpha", false))
        assertEquals(apps, AppListFilter.ordered(apps, appOrder = emptyList()))
    }
}
