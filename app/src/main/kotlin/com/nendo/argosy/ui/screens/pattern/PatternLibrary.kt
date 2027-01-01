package com.nendo.argosy.ui.screens.pattern

import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.domain.model.PatternUse
import com.nendo.argosy.domain.model.PatternUseKind
import com.nendo.argosy.ui.retro.PatternGame
import com.nendo.argosy.ui.retro.covers

/**
 * One thing the player can pick a pattern for, and how many games it has.
 */
data class PatternChoice(val use: PatternUse, val games: Int)

private const val MOST_CHOICES = 60

/**
 * The player's games as the pattern editor knows them, and the names of their platforms by slug.
 */
class PatternLibrary(val games: List<PatternGame> = emptyList(), private val platformNames: Map<String, String> = emptyMap()) {

    private val series: List<PatternChoice> by lazy {
        games.flatMap { it.series.distinctBy(String::lowercase) }.groupBy(String::lowercase).values
            .map { PatternChoice(PatternUse(PatternUseKind.SERIES, it.first()), it.size) }
            .sortedBy { it.use.label.lowercase() }
    }

    private val platforms: List<PatternChoice> by lazy {
        games.groupBy { PlatformDefinitions.getCanonicalSlug(it.platformSlug) }
            .map { (slug, games) -> PatternChoice(platformUse(games.first().platformSlug, slug), games.size) }
            .sortedBy { it.use.label.lowercase() }
    }

    private fun platformUse(slug: String, canonical: String = PlatformDefinitions.getCanonicalSlug(slug)) =
        PatternUse(PatternUseKind.PLATFORM, canonical, platformNames[slug] ?: platformNames[canonical] ?: canonical)

    fun platformName(slug: String): String = platformNames[slug] ?: slug

    fun matching(use: PatternUse): List<PatternGame> = games.filter(use::covers)

    /**
     * What a pattern of [kind] is for when it starts from [game]. Null when the game has nothing of
     * that kind.
     */
    fun useFrom(game: PatternGame, kind: PatternUseKind): PatternUse? = when (kind) {
        PatternUseKind.GAME -> gameUse(game)
        PatternUseKind.SERIES -> game.series.firstOrNull()?.let { PatternUse(kind, it) }
        PatternUseKind.NAME -> PatternUse(kind, game.series.firstOrNull { it.lowercase() in game.title.lowercase() } ?: game.title)
        PatternUseKind.PLATFORM -> platformUse(game.platformSlug)
    }

    /**
     * What the player can pick for a pattern of [kind] with [query] typed. A name has the games it is
     * found in.
     */
    fun choices(kind: PatternUseKind, query: String): List<PatternChoice> = when (kind) {
        PatternUseKind.SERIES -> series.named(query)
        PatternUseKind.PLATFORM -> platforms.named(query)
        PatternUseKind.GAME, PatternUseKind.NAME -> gamesNamed(query).map { PatternChoice(gameUse(it), 1) }
    }

    private fun gameUse(game: PatternGame) = PatternUse(PatternUseKind.GAME, game.id.toString(), game.title)

    private fun gamesNamed(query: String): List<PatternGame> {
        if (query.isBlank()) return games.take(MOST_CHOICES)
        val name = PatternUse(PatternUseKind.NAME, query)
        return games.asSequence().filter(name::covers).take(MOST_CHOICES).toList()
    }

    private fun List<PatternChoice>.named(query: String): List<PatternChoice> =
        filter { query.isBlank() || query.trim().lowercase() in it.use.label.lowercase() }.take(MOST_CHOICES)
}
