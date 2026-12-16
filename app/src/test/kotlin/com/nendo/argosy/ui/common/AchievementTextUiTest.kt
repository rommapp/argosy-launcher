package com.nendo.argosy.ui.common

import com.nendo.argosy.core.game.AchievementUi
import com.nendo.argosy.core.game.revealing
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class AchievementTextUiTest {

    private fun steam(name: String, isUnlocked: Boolean = false) = AchievementUi(
        raId = null, title = name, description = null, points = null, type = null, badgeUrl = null,
        isUnlocked = isUnlocked, steamName = name, isSecret = true
    )

    @Test
    fun `the player share has one decimal in the reader's notation`() {
        assertEquals("85.4%", playerShareText(85.4f, Locale.ENGLISH))
        assertEquals("0.1%", playerShareText(0.1f, Locale.ENGLISH))
        assertEquals("100.0%", playerShareText(100f, Locale.ENGLISH))
        assertEquals("85,4", playerShareText(85.4f, Locale.GERMAN).take(4))
    }

    @Test
    fun `a secret achievement is concealed until it is earned or revealed`() {
        val rows = listOf(steam("A"), steam("B"), steam("C", isUnlocked = true))

        assertEquals(listOf(true, true, false), rows.map { it.isConcealed })
        assertEquals(listOf(false, true, false), rows.revealing(setOf("A")).map { it.isConcealed })
    }
}
