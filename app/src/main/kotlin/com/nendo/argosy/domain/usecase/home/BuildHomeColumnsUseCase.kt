package com.nendo.argosy.domain.usecase.home

import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.ownershipTier
import com.nendo.argosy.domain.model.ColumnsConfig
import com.nendo.argosy.domain.model.GamesLayoutCount
import com.nendo.argosy.domain.model.HomeColumn
import com.nendo.argosy.domain.model.HomeColumnLabel
import com.nendo.argosy.domain.model.HomeColumnWindow
import com.nendo.argosy.domain.model.HomeColumnSources
import com.nendo.argosy.domain.model.HomeColumnTheme
import com.nendo.argosy.domain.model.HomeFriendsPlayingGame
import com.nendo.argosy.domain.model.HomeMediaRow
import com.nendo.argosy.domain.model.HomePlatformGames
import com.nendo.argosy.domain.model.HomePlayedGame
import com.nendo.argosy.domain.model.HomeSectionKey
import com.nendo.argosy.domain.model.HomeSections
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

const val HOME_COLUMN_MAX_GAMES = 10
const val PLAY_IT_AGAIN_DAYS_AROUND = 3L
const val PLAY_IT_AGAIN_YEARS_BACK = 1L
const val GATHERING_DUST_DAYS = 90L
const val ALMOST_THERE_MAX_REMAINING_SEC = 3L * 60 * 60
const val MOST_PLAYED_GENRE_WINDOW_DAYS = 90L

/**
 * Whether a column showing [count] games needs more than the first [HOME_COLUMN_MAX_GAMES] it loads
 * with, and so fetches in full once focus settles on it.
 */
fun homeColumnFetchesInFull(count: GamesLayoutCount): Boolean =
    (count.limit ?: Int.MAX_VALUE) > HOME_COLUMN_MAX_GAMES

/**
 * How many games one Columns column holds: at most [count], and no more than
 * [HOME_COLUMN_MAX_GAMES] until the column has been fetched in full.
 */
fun homeColumnGameLimit(count: GamesLayoutCount, fetchedInFull: Boolean): Int {
    val cap = count.limit ?: Int.MAX_VALUE
    return if (fetchedInFull) cap else minOf(cap, HOME_COLUMN_MAX_GAMES)
}

/**
 * The Columns loop in the order [HomeSections] gives it, without empty and hidden columns. A column
 * holds at most [homeColumnGameLimit] games. A platform column leads with its most recently played
 * game, else its best rated, passing over any game that already leads an earlier column.
 */
class BuildHomeColumnsUseCase @Inject constructor() {

    operator fun invoke(
        sources: HomeColumnSources,
        config: ColumnsConfig = ColumnsConfig(),
        sections: HomeSections = HomeSections(),
        fullColumns: Set<String> = emptySet()
    ): List<HomeColumn> {
        val limit = { id: String -> homeColumnGameLimit(config.count, id in fullColumns) }
        val leads = mutableSetOf<Long>()
        val builders = buildList<Pair<HomeSectionKey, () -> HomeColumn?>> {
            themeColumns(sources, limit).forEach { (key, column) -> add(key to { column }) }
            sources.platforms.forEach { platform ->
                add(platform.key to { platformColumn(platform, leads, sources.otherVersionGames, limit) })
            }
            sources.media.forEach { row -> add(HomeSectionKey.media(row.mediaKind) to { mediaColumn(row, limit) }) }
        }
        val byKey = builders.groupBy({ it.first }, { it.second })
        return sections.shown(builders.map { it.first }).flatMap { byKey.getValue(it) }.mapNotNull { build ->
            build()?.also { column -> column.games.firstOrNull()?.let { leads += it.id } }
        }
    }

    private fun mediaColumn(row: HomeMediaRow, limit: (String) -> Int): HomeColumn? {
        val id = "$ID_MEDIA${row.id}"
        val ids = row.itemIds.distinct().take(limit(id)).ifEmpty { return null }
        return HomeColumn(id = id, label = HomeColumnLabel.Media(row.mediaKind), mediaItemIds = ids)
    }

    private fun themeColumns(sources: HomeColumnSources, limit: (String) -> Int): List<Pair<HomeSectionKey, HomeColumn>> {
        val genre = mostPlayedGenre(sources.genrePlay)
        return listOfNotNull(
            theme(HomeColumnTheme.CONTINUE, sources.recent, limit),
            theme(HomeColumnTheme.RECOMMENDATIONS, sources.recommended, limit),
            theme(HomeColumnTheme.PLAY_IT_AGAIN, sources.playItAgain, limit),
            theme(HomeColumnTheme.ALMOST_THERE, sources.almostThere, limit),
            theme(HomeColumnTheme.FRIENDS_PLAYING, friendsOrder(sources.friendsPlaying), limit),
            theme(HomeColumnTheme.JUST_ADDED, sources.newlyAdded, limit),
            theme(HomeColumnTheme.GATHERING_DUST, sources.gatheringDust, limit),
            theme(HomeColumnTheme.FAVORITES, sources.favorites, limit)
        ).map { it.themeKey() to it } + sources.pinnedCollections.mapNotNull { collection ->
            theme(
                HomeColumnTheme.PINNED_COLLECTION,
                collection.games,
                limit,
                subject = collection.name,
                id = collectionColumnId(collection.collectionId)
            )?.let { collection.key to it }
        } + listOfNotNull(
            genre?.let { (name, games) ->
                theme(HomeColumnTheme.MOST_PLAYED_GENRE, games, limit, subject = name)
            }
        ).map { it.themeKey() to it }
    }

    private fun HomeColumn.themeKey(): HomeSectionKey = HomeSectionKey(id)

    private fun theme(
        theme: HomeColumnTheme,
        games: List<GameEntity>,
        limit: (String) -> Int,
        subject: String? = null,
        id: String = themeColumnId(theme)
    ): HomeColumn? {
        val capped = games.distinctBy { it.id }.take(limit(id))
        if (capped.isEmpty()) return null
        return HomeColumn(id = id, label = HomeColumnLabel.Theme(theme, subject), games = capped)
    }

    private fun platformColumn(
        platform: HomePlatformGames,
        leads: Set<Long>,
        otherVersionGames: Set<Long>,
        limit: (String) -> Int
    ): HomeColumn? {
        val ranked = platform.games.distinctBy { it.id }.sortedWith(leadOrder(otherVersionGames))
        if (ranked.isEmpty()) return null
        val id = platformColumnId(platform.platformId)
        val lead = ranked.firstOrNull { it.id !in leads } ?: ranked.first()
        val games = (listOf(lead) + ranked.filter { it.id != lead.id }).take(limit(id))
        return HomeColumn(
            id = id,
            label = HomeColumnLabel.Platform(platform.name, platform.shortName),
            games = games
        )
    }

    private fun friendsOrder(entries: List<HomeFriendsPlayingGame>): List<GameEntity> =
        entries.groupBy { it.game.igdbId ?: -it.game.id }.values.map { listings ->
            listings.maxWith(
                compareBy<HomeFriendsPlayingGame>({ it.game.isGroupVisible }, { it.game.localPath != null }, { it.game.lastPlayed })
                    .thenByDescending { it.game.id }
            )
        }.sortedWith(
            compareByDescending<HomeFriendsPlayingGame> { it.playingNow }
                .thenByDescending { it.lastPlayedAt }
        ).map { it.game }

    private fun mostPlayedGenre(played: List<HomePlayedGame>): Pair<String, List<GameEntity>>? {
        val tokensByGame = played.associate { it.game.id to genreTokens(it.game) }
        val totals = mutableMapOf<String, Long>()
        played.forEach { entry ->
            tokensByGame[entry.game.id].orEmpty().forEach { token ->
                totals[token] = (totals[token] ?: 0L) + entry.activeMs
            }
        }
        val top = totals.entries
            .filter { it.value > 0 }
            .sortedWith(compareByDescending<Map.Entry<String, Long>> { it.value }.thenBy { it.key })
            .firstOrNull()?.key ?: return null
        val games = played
            .filter { top in tokensByGame[it.game.id].orEmpty() }
            .sortedByDescending { it.activeMs }
            .map { it.game }
        return top to games
    }

    companion object {
        private const val ID_THEME = "theme:"
        private const val ID_COLLECTION = "collection:"
        private const val ID_PLATFORM = "platform:"
        private const val ID_MEDIA = "media:"
        private const val GENRE_SEPARATOR = ","

        fun themeColumnId(theme: HomeColumnTheme): String = "$ID_THEME${theme.name}"

        fun collectionColumnId(collectionId: Long): String = "$ID_COLLECTION$collectionId"

        fun platformColumnId(platformId: Long): String = "$ID_PLATFORM$platformId"

        fun collectionIdOf(columnId: String): Long? =
            columnId.removePrefix(ID_COLLECTION).takeIf { it != columnId }?.toLongOrNull()

        fun platformIdOf(columnId: String): Long? =
            columnId.removePrefix(ID_PLATFORM).takeIf { it != columnId }?.toLongOrNull()

        private fun leadOrder(otherVersionGames: Set<Long>): Comparator<GameEntity> =
            compareBy<GameEntity> {
                ownershipTier(it.isDownloaded || it.playableInPeanuts || it.id in otherVersionGames, it.isFavorite)
            }
                .thenBy { it.lastPlayed == null }
                .thenByDescending { it.lastPlayed }
                .thenBy { it.rating == null }
                .thenByDescending { it.rating }
                .thenBy { it.sortTitle }

        /**
         * A game's genres as single names. RomM writes a comma list to `genres` and its first genre
         * to `genre`; Steam and the store syncs write a comma list to `genre` and leave `genres`
         * empty.
         */
        fun genreTokens(game: GameEntity): Set<String> =
            (game.genres?.takeIf { it.isNotBlank() } ?: game.genre.orEmpty())
                .split(GENRE_SEPARATOR)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toSet()

        /**
         * Sessions within [PLAY_IT_AGAIN_DAYS_AROUND] days of [today] one year back, whole days in
         * [zone], end exclusive.
         */
        fun playItAgainWindow(today: LocalDate, zone: ZoneId): HomeColumnWindow {
            val anchor = today.minusYears(PLAY_IT_AGAIN_YEARS_BACK)
            return HomeColumnWindow(
                start = anchor.minusDays(PLAY_IT_AGAIN_DAYS_AROUND).atStartOfDay(zone).toInstant(),
                end = anchor.plusDays(PLAY_IT_AGAIN_DAYS_AROUND + 1).atStartOfDay(zone).toInstant()
            )
        }

        fun gatheringDustCutoff(now: Instant): Instant = now.minus(Duration.ofDays(GATHERING_DUST_DAYS))

        fun mostPlayedGenreWindow(now: Instant): HomeColumnWindow =
            HomeColumnWindow(start = now.minus(Duration.ofDays(MOST_PLAYED_GENRE_WINDOW_DAYS)), end = now)
    }
}
