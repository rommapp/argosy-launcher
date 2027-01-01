package com.nendo.argosy.ui.screensaver

import android.graphics.BitmapFactory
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
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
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
private const val SHARP_ENOUGH = 8
private val Tokens = ComponentDefaults.Screensaver
private const val CARD_NAME_LENGTH = 24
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

private class WideArt(val path: String, val width: Int)

/**
 * The narrowest picture to show, given the [widths] found in a sample of the games: a sharp one when
 * the sample holds enough of those, any at all when it holds few, and null when it holds none.
 */
fun minArtWidthFor(widths: List<Int>): Int? = when {
    widths.isEmpty() -> null
    widths.count { it >= Tokens.sharpArtWidthPx } >= SHARP_ENOUGH -> Tokens.sharpArtWidthPx
    else -> 0
}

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
        val names = platforms.getAllPlatforms().associate { platform ->
            platform.id to if (isInPixels && platform.name.length > CARD_NAME_LENGTH) platform.shortName else platform.name
        }
        val wantsArt = !isInPixels && settings.style == ScreensaverStyle.FAN_ART
        val artWidths = if (wantsArt) order.take(WIDE_ART_TRIES).mapNotNull { wideArt(it.id)?.width } else emptyList()
        val minArtWidth = minArtWidthFor(artWidths)
        val covers = if (minArtWidth != null || isInPixels) emptyList() else coversOf(order)
        var shown = 0
        var misses = 0
        for (index in generateSequence(0) { (it + 1) % order.size }) {
            val slide = slideOf(order[index], names[order[index].platformId].orEmpty(), minArtWidth)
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

    private suspend fun slideOf(game: GameListItem, platformName: String, minArtWidth: Int?): ScreensaverSlide? {
        val art = minArtWidth?.let { least -> wideArt(game.id)?.takeIf { it.width >= least }?.path ?: return null }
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

    private suspend fun wideArt(gameId: Long): WideArt? = withContext(Dispatchers.IO) {
        games.getArt(gameId).backgroundPath
            ?.takeIf { it.startsWith(File.separator) }
            ?.let { landscapeArt.resolve(gameId, it, cover = null) }
            ?.takeIf { !it.isTitleCard }
            ?.let { art ->
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(art.path, bounds)
                WideArt(art.path, bounds.outWidth)
            }
    }

    private suspend fun coversOf(order: List<GameListItem>): List<String> =
        games.getArt(order.take(WALL_COVERS * 2).map { it.id }).values.mapNotNull { it.coverPath }.take(WALL_COVERS)
}
