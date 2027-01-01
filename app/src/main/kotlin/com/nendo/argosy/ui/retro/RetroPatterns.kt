package com.nendo.argosy.ui.retro

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.domain.model.PatternColors
import com.nendo.argosy.domain.model.PatternUse
import com.nendo.argosy.domain.model.PatternUseKind
import com.nendo.argosy.domain.model.ReadyMadePattern
import com.nendo.argosy.domain.model.RetroPattern
import com.nendo.argosy.ui.common.LocalCoverGlowSource
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.PixelLook
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import java.text.Normalizer

private const val SERIES_SEPARATOR = ","
private val accentMarks = Regex("\\p{Mn}+")

/**
 * What a pattern can know a game by. [series] is every series it is in, as the server names them.
 */
data class PatternGame(val id: Long, val title: String, val series: List<String>, val platformSlug: String) {
    constructor(id: Long, title: String, series: String?, platformSlug: String) :
        this(id, title, seriesNames(series), platformSlug)
}

fun seriesNames(joined: String?): List<String> =
    joined?.split(SERIES_SEPARATOR)?.map(String::trim)?.filter(String::isNotEmpty).orEmpty()

private fun plain(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD).replace(accentMarks, "").lowercase().trim()

fun PatternUse.covers(game: PatternGame): Boolean = when (kind) {
    PatternUseKind.GAME -> key == game.id.toString()
    PatternUseKind.NAME -> plain(key).let { it.isNotEmpty() && it in plain(game.title) }
    PatternUseKind.SERIES -> game.series.any { it.equals(key, ignoreCase = true) }
    PatternUseKind.PLATFORM -> coversPlatform(game.platformSlug)
}

private fun PatternUse.coversPlatform(slug: String): Boolean =
    kind == PatternUseKind.PLATFORM &&
        PlatformDefinitions.getCanonicalSlug(key) == PlatformDefinitions.getCanonicalSlug(slug)

/**
 * The pattern for [game], or for the whole of [platformSlug] while no game is selected. A pattern for
 * the game itself comes first, then the longest name in its title, its series, and its platform.
 */
fun List<RetroPattern>.patternFor(game: PatternGame?, platformSlug: String?): RetroPattern? = asSequence()
    .flatMap { pattern -> pattern.uses.asSequence().map { it to pattern } }
    .filter { (use, _) ->
        if (game != null) use.covers(game) else platformSlug != null && use.coversPlatform(platformSlug)
    }
    .minWithOrNull(compareBy({ (use, _) -> use.kind }, { (use, _) -> -use.key.length }))
    ?.second

private val betweenWords = Regex("[^\\p{L}\\p{N}]+")

private fun words(text: String): String = " ${plain(text).replace(betweenWords, " ").trim()} "

private fun ReadyMadePattern.placeIn(text: String): Int? =
    names.map { words(text).indexOf(" $it ") }.filter { it >= 0 }.minOrNull()

/**
 * The ready-made pattern for the franchise [game] is in, going by its series, or by its title when it
 * has none. In a game of several franchises the one named first in the title counts, and with none
 * named there it gets no pattern.
 */
fun List<ReadyMadePattern>.readyMadeFor(game: PatternGame): ReadyMadePattern? {
    val known = if (game.series.isEmpty()) this else filter { pattern -> game.series.any { pattern.placeIn(it) != null } }
    return known.filter { it.placeIn(game.title) != null }.minByOrNull { it.placeIn(game.title) ?: 0 }
        ?: known.singleOrNull()?.takeIf { game.series.isNotEmpty() }
}

private const val COVER_SATURATION = 0.55f

/**
 * This skin with [pattern] in place of its own. In the cover's colors the shades take the hue of
 * [cover] and keep their brightness, and stay the console's while the cover has none yet.
 */
fun RetroSkin.drawnWith(pattern: RetroPattern, cover: Color?): RetroSkin {
    val drawn = copy(drawn = pattern.grid)
    if (pattern.colors != PatternColors.COVER || cover == null) return drawn.withClearShades()
    val hue = hueOf(cover)
    val saturation = if (isGrey(cover)) 0f else COVER_SATURATION
    fun shade(of: Color) = shadeAt(hue, saturation, luminanceOf(of))
    return drawn.copy(ground = shade(ground), pattern = shade(this.pattern), patternHigh = shade(patternHigh)).withClearShades()
}

private const val LIGHT_GROUND = 0.5f
private const val LIGHT_CONTRAST = 1.6f

private fun RetroSkin.withClearShades(): RetroSkin {
    if (luminanceOf(ground) < LIGHT_GROUND) return this
    fun further(from: Float, to: Float) = (from + (to - from) * LIGHT_CONTRAST).coerceIn(0f, 1f)
    fun clear(shade: Color) =
        Color(further(ground.red, shade.red), further(ground.green, shade.green), further(ground.blue, shade.blue))
    return copy(pattern = clear(pattern), patternHigh = clear(patternHigh))
}

/**
 * The skin of a page on which [game] is selected, with the pattern the player drew for it or the
 * ready-made one for its franchise.
 */
@Composable
fun rememberPageSkin(platformSlug: String?, game: PatternGame?): RetroSkin {
    val skin = rememberPageSkin(platformSlug)
    val patterns = PixelLook.patterns
    val readyMade = PixelLook.readyMadePatterns
    val pattern = remember(patterns, readyMade, game, platformSlug) {
        patterns.patternFor(game, platformSlug) ?: game?.let(readyMade::readyMadeFor)?.asDrawn
    }
    val cover = rememberCoverColor(game?.id?.takeIf { pattern?.colors == PatternColors.COVER })
    return remember(skin, pattern, cover) { pattern?.let { skin.drawnWith(it, cover) } ?: skin }
}

@Composable
internal fun rememberCoverColor(gameId: Long?): Color? {
    val source = LocalCoverGlowSource.current
    val colors = remember(source, gameId) {
        if (source == null || gameId == null) flowOf(null) else source.coverColor(gameId).distinctUntilChanged()
    }
    val color by colors.collectAsState(initial = null)
    return color
}
