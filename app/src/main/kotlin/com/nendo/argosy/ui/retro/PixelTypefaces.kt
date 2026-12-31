package com.nendo.argosy.ui.retro

import android.content.Context
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.os.Build
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.annotation.FontRes
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.res.ResourcesCompat
import com.nendo.argosy.R
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import androidx.compose.ui.text.font.FontFamily as TextFamily

internal enum class ChineseForms { NONE, SIMPLIFIED, TRADITIONAL }

internal fun chineseFormsOf(locale: Locale): ChineseForms = when {
    locale.language != "zh" -> ChineseForms.NONE
    locale.script == "Hant" -> ChineseForms.TRADITIONAL
    locale.script.isEmpty() && locale.country in setOf("TW", "HK", "MO") -> ChineseForms.TRADITIONAL
    else -> ChineseForms.SIMPLIFIED
}

internal fun pixelFontsBehind(@FontRes res: Int, forms: ChineseForms): List<Int> = when (res) {
    R.font.pixel_ui -> listOfNotNull(
        when (forms) {
            ChineseForms.NONE -> null
            ChineseForms.SIMPLIFIED -> R.font.pixel_zh_hans_large
            ChineseForms.TRADITIONAL -> R.font.pixel_zh_hant_large
        },
        R.font.pixel_world_large,
        R.font.pixel_hindi_large
    )
    else -> listOfNotNull(
        R.font.pixel_title.takeIf { it != res },
        when (forms) {
            ChineseForms.NONE -> null
            ChineseForms.SIMPLIFIED -> R.font.pixel_zh_hans_small
            ChineseForms.TRADITIONAL -> R.font.pixel_zh_hant_small
        },
        R.font.pixel_world_small,
        R.font.pixel_hindi_small
    )
}

/**
 * The pixel fonts, each with the fonts for other scripts behind it. Android 9 and older can't put
 * one font behind another, so those letters come from the system there.
 */
object PixelTypefaces {
    private val loaded = ConcurrentHashMap<Pair<Int, ChineseForms>, Typeface>()

    val hasEveryScript: Boolean
        @ChecksSdkIntAtLeast(api = Build.VERSION_CODES.Q)
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    fun of(context: Context, @FontRes res: Int): Typeface {
        val forms = chineseFormsOf(context.resources.configuration.locales[0])
        return loaded.getOrPut(res to forms) {
            if (hasEveryScript) chained(context, res, forms) else requireNotNull(ResourcesCompat.getFont(context, res))
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun chained(context: Context, @FontRes res: Int, forms: ChineseForms): Typeface {
        fun family(font: Int) = FontFamily.Builder(Font.Builder(context.resources, font).build()).build()
        val builder = Typeface.CustomFallbackBuilder(family(res))
        pixelFontsBehind(res, forms).forEach { builder.addCustomFallback(family(it)) }
        return builder.setSystemFallback("sans-serif").build()
    }
}

@Composable
fun rememberPixelFamily(@FontRes res: Int): TextFamily {
    val context = LocalContext.current
    val locales = LocalConfiguration.current.locales
    return remember(context, res, locales) { TextFamily(PixelTypefaces.of(context, res)) }
}
