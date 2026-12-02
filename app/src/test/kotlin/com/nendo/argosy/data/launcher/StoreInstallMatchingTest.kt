package com.nendo.argosy.data.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class StoreInstallMatchingTest {

    @Test
    fun `title keys ignore case punctuation trademark symbols and spacing`() {
        val key = StoreInstallMatching.titleKey("The Witcher 3: Wild Hunt")

        assertEquals(key, StoreInstallMatching.titleKey("THE WITCHER™ 3 - Wild  Hunt"))
        assertEquals(key, StoreInstallMatching.titleKey("  the witcher 3 wild hunt® "))
        assertNotEquals(key, StoreInstallMatching.titleKey("The Witcher 3 Wild Hunt Complete Edition"))
        assertEquals("", StoreInstallMatching.titleKey("™ - :"))
    }

    @Test
    fun `the owner and a launcher with a same-titled marker both report the game`() {
        val reports = StoreInstallMatching.reports(
            owner = StoreLauncher.GAMENATIVE,
            ownerId = 1207664663,
            title = "Row title",
            markers = mapOf(
                StoreLauncher.GAMENATIVE to listOf(1207664663L to "The Witcher 3: Wild Hunt"),
                StoreLauncher.DROIDDECK to listOf(-1L to "The Witcher 3 Wild Hunt")
            )
        )

        assertEquals(
            listOf(
                StoreInstallReport(StoreLauncher.GAMENATIVE, 1207664663),
                StoreInstallReport(StoreLauncher.DROIDDECK, -1)
            ),
            reports
        )
    }

    @Test
    fun `a different title is never reported for the owner's row`() {
        val reports = StoreInstallMatching.reports(
            owner = StoreLauncher.GAMENATIVE,
            ownerId = 42,
            title = "Cyberpunk 2077",
            markers = mapOf(
                StoreLauncher.GAMENATIVE to listOf(42L to "Cyberpunk 2077"),
                StoreLauncher.DROIDDECK to listOf(42L to "Cyberpunk 2078")
            )
        )

        assertEquals(listOf(StoreInstallReport(StoreLauncher.GAMENATIVE, 42)), reports)
    }

    @Test
    fun `an unread owner folder still reports the owner and matches others on the row title`() {
        val reports = StoreInstallMatching.reports(
            owner = StoreLauncher.DROIDDECK,
            ownerId = -1,
            title = "Celeste",
            markers = mapOf(StoreLauncher.GAMENATIVE to listOf(9L to "Celeste"))
        )

        assertEquals(
            listOf(StoreInstallReport(StoreLauncher.DROIDDECK, -1), StoreInstallReport(StoreLauncher.GAMENATIVE, 9)),
            reports
        )
    }

    @Test
    fun `an owner whose markers no longer list the game does not report it`() {
        val reports = StoreInstallMatching.reports(
            owner = StoreLauncher.DROIDDECK,
            ownerId = -1,
            title = "Celeste",
            markers = mapOf(StoreLauncher.DROIDDECK to emptyList())
        )

        assertEquals(emptyList<StoreInstallReport>(), reports)
    }
}
