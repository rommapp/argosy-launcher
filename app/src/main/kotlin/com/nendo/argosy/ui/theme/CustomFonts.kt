package com.nendo.argosy.ui.theme

import android.content.Context
import android.graphics.Typeface
import android.os.Build
import androidx.compose.ui.text.font.FontFamily
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class CustomFontFamilies(
    val display: FontFamily? = null,
    val body: FontFamily? = null
)

object CustomFontLoader {

    private val loaded = ConcurrentHashMap<String, FontFamily>()

    fun fontsDir(context: Context): File = File(context.filesDir, "fonts")

    /**
     * [loadFamily] remembered by path for the life of the process. A failed load is not remembered.
     */
    fun loadFamilyCached(path: String): FontFamily? =
        loaded[path] ?: loadFamily(path)?.also { loaded[path] = it }

    /**
     * The families for [displayPath] and [bodyPath], read on an IO thread. A null path, or a font
     * that fails to load, gives a null family.
     */
    suspend fun loadFamilies(displayPath: String?, bodyPath: String?): CustomFontFamilies =
        withContext(Dispatchers.IO) {
            CustomFontFamilies(
                display = displayPath?.let(::loadFamilyCached),
                body = bodyPath?.let(::loadFamilyCached)
            )
        }

    /**
     * The already-loaded families for [displayPath] and [bodyPath], or null when a non-null path
     * has not been loaded yet. Reads no file.
     */
    fun loadedFamilies(displayPath: String?, bodyPath: String?): CustomFontFamilies? {
        val display = displayPath?.let { loaded[it] ?: return null }
        val body = bodyPath?.let { loaded[it] ?: return null }
        return CustomFontFamilies(display = display, body = body)
    }

    fun forget(path: String) {
        loaded.remove(path)
    }

    fun loadFamily(path: String): FontFamily? {
        val file = File(path)
        if (!file.isFile) return null
        return try {
            validate(file)
            FontFamily(typefaceWithSystemFallback(file))
        } catch (e: Exception) {
            null
        }
    }

    /**
     * A user-supplied font covers the scripts its designer drew and nothing else, so a family
     * built from it alone renders tofu for every other script. Chaining the system fallback
     * behind it keeps the chosen face for the glyphs it has and borrows the rest.
     */
    private fun typefaceWithSystemFallback(file: File): Typeface {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return Typeface.createFromFile(file)
        return try {
            val font = android.graphics.fonts.Font.Builder(file).build()
            val family = android.graphics.fonts.FontFamily.Builder(font).build()
            Typeface.CustomFallbackBuilder(family)
                .setSystemFallback("sans-serif")
                .build()
        } catch (e: Exception) {
            Typeface.createFromFile(file)
        }
    }

    /** Throws if the file is not a parseable font. */
    fun validate(file: File) {
        val typeface = Typeface.createFromFile(file)
        check(typeface != null && typeface != Typeface.DEFAULT) { "Typeface could not be loaded" }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            android.graphics.fonts.Font.Builder(file).build()
        }
    }
}
