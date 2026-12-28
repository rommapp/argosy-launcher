package com.nendo.argosy.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The expected colours come from running the function in the Social server's
 * web/design/milestones/template.html.
 */
class AccentSafeTest {

    private val dark = listOf(0xFF06070A, 0xFF262834, 0xFF1C1E26, 0xFF13141A).map { Color(it) }
    private val light = listOf(0xFFF4F5F8, 0xFFDEE1E9, 0xFFE9EBF0, 0xFFF3F4F8).map { Color(it) }
    private val darkInk = Color(0xFFE6E8EC)
    private val lightInk = Color(0xFF1C1B1F)

    private fun check(accent: Long, onDark: Triple<Int, Int, Int>, onLight: Triple<Int, Int, Int>) {
        assertEquals(argb(onDark), accentSafe(Color(accent), darkInk, dark).toArgb())
        assertEquals(argb(onLight), accentSafe(Color(accent), lightInk, light).toArgb())
    }

    private fun argb(rgb: Triple<Int, Int, Int>): Int = Color(rgb.first, rgb.second, rgb.third).toArgb()

    @Test
    fun `an accent that is visible already stays as it is`() {
        assertEquals(Color(0xFF40C6D6).toArgb(), accentSafe(Color(0xFF40C6D6), darkInk, dark).toArgb())
        assertEquals(Color(0xFF14203A).toArgb(), accentSafe(Color(0xFF14203A), lightInk, light).toArgb())
    }

    @Test
    fun `accents move towards the ink exactly as the server's page moves them`() {
        check(0xFF40C6D6, Triple(64, 198, 214), Triple(33, 140, 153))
        check(0xFF14203A, Triple(74, 112, 193), Triple(20, 32, 58))
        check(0xFFFFF3A6, Triple(255, 243, 166), Triple(146, 126, 0))
        check(0xFFE0526F, Triple(224, 82, 111), Triple(222, 73, 104))
    }

    @Test
    fun `an accent with no lightness left to give ends the search`() {
        assertEquals(Color.Black.toArgb(), accentSafe(Color.Black, darkInk, dark).toArgb())
        assertEquals(Color.White.toArgb(), accentSafe(Color.White, lightInk, light).toArgb())
    }
}
