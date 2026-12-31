package com.nendo.argosy.data.cache

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextLineDetectorTest {

    private val width = 800
    private val height = 450
    private val dark = 0xFF202030.toInt()
    private val light = 0xFFF0F0F0.toInt()
    private val letters = listOf(
        listOf("X...X", "X...X", "X...X", "XXXXX", "X...X", "X...X", "X...X"),
        listOf("XXXXX", "X....", "X....", "XXXX.", "X....", "X....", "XXXXX"),
        listOf("X....", "X....", "X....", "X....", "X....", "X....", "XXXXX"),
        listOf("XXXXX", "..X..", "..X..", "..X..", "..X..", "..X..", "..X..")
    )

    private fun page(ground: Int) = IntArray(width * height) { ground }

    private fun IntArray.write(row: Int, count: Int, ink: Int, scale: Int = 2): IntArray {
        repeat(count) { index ->
            val left = 40 + index * 7 * scale
            letters[index % letters.size].forEachIndexed { y, line ->
                line.forEachIndexed { x, cell ->
                    if (cell == 'X') {
                        for (dy in 0 until scale) for (dx in 0 until scale) {
                            this[(row + y * scale + dy) * width + left + x * scale + dx] = ink
                        }
                    }
                }
            }
        }
        return this
    }

    @Test
    fun `a flat picture has no lines`() {
        assertEquals(0, TextLineDetector.lineCount(page(dark), width, height))
    }

    @Test
    fun `every row of a menu counts, light on dark and dark on light`() {
        val rows = (0 until 8).map { 40 + it * 45 }
        val lightOnDark = rows.fold(page(dark)) { pixels, row -> pixels.write(row, count = 12, ink = light) }
        val darkOnLight = rows.fold(page(light)) { pixels, row -> pixels.write(row, count = 12, ink = dark) }

        assertTrue(TextLineDetector.lineCount(lightOnDark, width, height) >= rows.size)
        assertTrue(TextLineDetector.lineCount(darkOnLight, width, height) >= rows.size)
    }

    @Test
    fun `a large logo is not a line`() {
        val logo = page(dark).write(row = 150, count = 8, ink = light, scale = 10)

        assertEquals(0, TextLineDetector.lineCount(logo, width, height))
    }

    @Test
    fun `a few loose shapes are not a line`() {
        val shapes = page(dark).write(row = 60, count = 2, ink = light).write(row = 200, count = 3, ink = light)

        assertEquals(0, TextLineDetector.lineCount(shapes, width, height))
    }

    @Test
    fun `pixels that do not fill the size are refused`() {
        assertEquals(0, TextLineDetector.lineCount(IntArray(10), width, height))
    }
}
