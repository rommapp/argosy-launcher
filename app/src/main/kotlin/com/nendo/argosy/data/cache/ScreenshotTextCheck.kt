package com.nendo.argosy.data.cache

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.nendo.argosy.data.local.dao.GameScreenshotDao
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Tells a game's screenshots of menus and dialogue from its other pictures. Art that is not one of
 * the game's screenshots never counts as text. Results for cached files are kept in [file].
 */
class ScreenshotTextCheck(private val screenshots: GameScreenshotDao, private val file: File) {

    private val lines: ConcurrentHashMap<String, Int> by lazy(::read)

    suspend fun isMostlyText(gameId: Long, url: String, bitmap: Bitmap): Boolean =
        isScreenshot(gameId) { it == url } && linesIn(bitmap) >= TEXT_LINES

    suspend fun isMostlyText(gameId: Long, cached: File): Boolean {
        if (!isScreenshot(gameId) { isCachedFileFrom(cached.path, it) }) return false
        return (lines[cached.path] ?: measure(cached)) >= TEXT_LINES
    }

    private suspend fun isScreenshot(gameId: Long, matches: (String) -> Boolean): Boolean =
        screenshots.getForGame(gameId).any { matches(it.sourceUrl) }

    private fun measure(cached: File): Int {
        val bitmap = BitmapFactory.decodeFile(cached.path) ?: return 0
        val count = try {
            linesIn(bitmap)
        } finally {
            bitmap.recycle()
        }
        lines[cached.path] = count
        record(cached.path, count)
        return count
    }

    private fun linesIn(bitmap: Bitmap): Int {
        val scale = TextLineDetector.ANALYSIS_LONG_SIDE.toFloat() / max(bitmap.width, bitmap.height)
        val width = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
        val height = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(bitmap, width, height, true)
        val pixels = IntArray(width * height)
        scaled.getPixels(pixels, 0, width, 0, 0, width, height)
        if (scaled !== bitmap) scaled.recycle()
        return TextLineDetector.lineCount(pixels, width, height)
    }

    @Synchronized
    private fun record(path: String, count: Int) {
        runCatching { file.appendText("$count\t$path\n") }
    }

    private fun read(): ConcurrentHashMap<String, Int> {
        val known = ConcurrentHashMap<String, Int>()
        runCatching {
            if (file.isFile) file.forEachLine { line ->
                val count = line.substringBefore('\t').toIntOrNull()
                if (count != null) known[line.substringAfter('\t')] = count
            }
        }
        return known
    }

    private companion object {
        const val TEXT_LINES = 7
    }
}
