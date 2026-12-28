package com.nendo.argosy.data.scanner

import com.nendo.argosy.data.cache.ImageCacheManager
import com.nendo.argosy.data.cache.recordArtSource
import com.nendo.argosy.data.local.dao.AppCategoryDao
import com.nendo.argosy.data.local.dao.GameArtDao
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.GameScreenshotDao
import com.nendo.argosy.data.model.ArtSlot
import com.nendo.argosy.data.remote.playstore.PlayStoreService
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AndroidAppMetadataFetcher @Inject constructor(
    private val playStoreService: PlayStoreService,
    private val appCategoryDao: AppCategoryDao,
    private val gameDao: GameDao,
    private val gameArtDao: GameArtDao,
    private val gameScreenshotDao: GameScreenshotDao,
    private val imageCacheManager: ImageCacheManager
) {
    /**
     * Fills [gameId] from its Play Store page: text fields, background, screenshots and a cover,
     * which falls back to the installed app's icon when the page has none that loads. Keeps the
     * store's category for the package too. True when the page was found.
     */
    suspend fun fetch(gameId: Long, packageName: String): Boolean {
        val details = runCatching { playStoreService.getAppDetails(packageName).getOrNull() }
            .getOrNull()

        details?.category?.takeIf { it.isNotBlank() }?.let { category ->
            runCatching { appCategoryDao.rememberCategory(packageName, category, System.currentTimeMillis()) }
        }
        if (details != null) {
            runCatching {
                gameDao.getById(gameId)?.let { game ->
                    gameDao.update(
                        game.copy(
                            description = details.description ?: game.description,
                            developer = details.developer ?: game.developer,
                            genre = details.genre ?: game.genre,
                            rating = details.ratingPercent ?: game.rating
                        )
                    )
                    details.screenshotUrls.firstOrNull()?.let { url ->
                        recordArtSource(gameArtDao, imageCacheManager, gameId, ArtSlot.BACKGROUND, listOf(url), game.title)
                    }
                    if (details.screenshotUrls.isNotEmpty()) {
                        gameScreenshotDao.replaceSources(gameId, details.screenshotUrls)
                        imageCacheManager.queueScreenshotCacheByGameId(gameId)
                    }
                }
            }
        }

        val coverUrls = details?.coverUrls.orEmpty()
        if (coverUrls.isNotEmpty()) {
            recordArtSource(gameArtDao, imageCacheManager, gameId, ArtSlot.COVER, coverUrls, "")
        } else {
            imageCacheManager.queueAppIconCache(gameId, packageName)
        }
        return details != null
    }
}
