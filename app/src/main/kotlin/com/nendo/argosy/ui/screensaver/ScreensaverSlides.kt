package com.nendo.argosy.ui.screensaver

import com.nendo.argosy.data.local.entity.GameListItem
import com.nendo.argosy.data.repository.CollectionRepository
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.repository.PlatformRepository
import com.nendo.argosy.domain.model.ScreensaverSettings
import com.nendo.argosy.domain.model.ScreensaverStyle
import com.nendo.argosy.domain.model.forScreensaver
import com.nendo.argosy.ui.common.LandscapeArtSource
import com.nendo.argosy.ui.retro.PatternGame
import com.nendo.argosy.ui.retro.seriesNames
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

private const val WALL_COVERS = 40
private const val WIDE_ART_TRIES = 40
private const val MS_PER_SECOND = 1000L

/**
 * One game on the screensaver. [art] is its wide picture, or null on the wall and in the 16-bit look.
 */
data class ScreensaverSlide(
    val game: PatternGame,
    val platformName: String,
    val year: Int?,
    val genre: String?,
    val coverPath: String?,
    val art: String?
)

/**
 * What the screensaver draws now: [slide] over its own picture, or over a wall of [covers] when it has
 * none.
 */
data class ScreensaverScene(
    val settings: ScreensaverSettings,
    val slide: ScreensaverSlide,
    val covers: List<String> = emptyList()
)

/**
 * The games the screensaver goes through, in a new order each time.
 */
class ScreensaverSlides @Inject constructor(
    private val games: GameRepository,
    private val collections: CollectionRepository,
    private val platforms: PlatformRepository,
    private val landscapeArt: LandscapeArtSource
) {
    suspend fun matching(settings: ScreensaverSettings): List<GameListItem> = withContext(Dispatchers.Default) {
        val collection = settings.collectionId
            ?.takeIf { id -> collections.observeCollectionById(id).first() != null }
            ?.let { collections.getGameIdsInCollection(it).toSet() }
        games.observeAllList().first().forScreensaver(settings, collection)
    }

    /**
     * A new scene every [ScreensaverSettings.secondsPerGame], and none at all when no game with a
     * picture matches. [isInPixels] leaves the wide pictures out.
     */
    fun scenes(settings: ScreensaverSettings, isInPixels: Boolean): Flow<ScreensaverScene> = flow {
        val order = matching(settings).shuffled()
        if (order.isEmpty()) return@flow
        val names = platforms.getAllPlatforms().associate { it.id to it.name }
        val wantsArt = !isInPixels && settings.style == ScreensaverStyle.FAN_ART
        val hasArt = wantsArt && order.take(WIDE_ART_TRIES).any { wideArt(it.id) != null }
        val covers = if (isInPixels || hasArt) emptyList() else coversOf(order)
        var shown = 0
        var misses = 0
        for (index in generateSequence(0) { (it + 1) % order.size }) {
            val slide = slideOf(order[index], names[order[index].platformId].orEmpty(), hasArt)
            if (slide == null) {
                misses++
                if (shown == 0 && misses >= order.size) return@flow
                continue
            }
            shown++
            emit(ScreensaverScene(settings, slide, covers))
            delay(settings.secondsPerGame * MS_PER_SECOND)
        }
    }.flowOn(Dispatchers.Default)

    private suspend fun slideOf(game: GameListItem, platformName: String, needsArt: Boolean): ScreensaverSlide? {
        val art = if (needsArt) wideArt(game.id) ?: return null else null
        val cover = games.getArt(game.id).coverPath
        if (cover == null && art == null) return null
        return ScreensaverSlide(
            game = PatternGame(game.id, game.title, seriesNames(games.getById(game.id)?.franchises), game.platformSlug),
            platformName = platformName,
            year = game.releaseYear,
            genre = game.genre?.substringBefore(',')?.trim()?.takeIf { it.isNotEmpty() },
            coverPath = cover,
            art = art
        )
    }

    private suspend fun wideArt(gameId: Long): String? {
        val background = games.getArt(gameId).backgroundPath?.takeIf { it.startsWith(File.separator) } ?: return null
        return landscapeArt.resolve(gameId, background, cover = null)?.takeIf { !it.isTitleCard }?.path
    }

    private suspend fun coversOf(order: List<GameListItem>): List<String> =
        games.getArt(order.take(WALL_COVERS * 2).map { it.id }).values.mapNotNull { it.coverPath }.take(WALL_COVERS)
}
