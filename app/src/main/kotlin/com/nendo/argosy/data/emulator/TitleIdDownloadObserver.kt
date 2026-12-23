package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.download.DownloadManager
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.SafeCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "TitleIdDownloadObserver"

private fun hasTitleId(platformSlug: String) =
    com.nendo.argosy.data.platform.PlatformDefinitions.hasTitleId(platformSlug)

sealed interface TitleIdRecheck {
    data class Found(val titleId: String, val replaced: String?) : TitleIdRecheck
    data class NotFound(val fileName: String) : TitleIdRecheck
    data object NoFile : TitleIdRecheck
    data object Unsupported : TitleIdRecheck
}

@Singleton
class TitleIdDownloadObserver @Inject constructor(
    private val downloadManager: DownloadManager,
    private val gameDao: GameDao,
    private val titleIdReader: TitleIdReader,
    private val cartFeatureScanner: CartFeatureScanner
) {
    private val scope = SafeCoroutineScope(Dispatchers.IO, "TitleIdDownloadObserver")

    fun start() {
        scope.launch {
            downloadManager.completionEvents.collect { event ->
                handleDownloadCompletion(event)
            }
        }
        Logger.debug(TAG, "Started observing download completions for title ID extraction")
    }

    private suspend fun handleDownloadCompletion(
        event: com.nendo.argosy.data.download.DownloadCompletionEvent
    ) {
        if (event.isDiscDownload) {
            Logger.debug(TAG, "Skipped disc download for game ${event.gameId}")
            return
        }

        val game = gameDao.getById(event.gameId)
        if (game == null) {
            Logger.error(TAG, "Game ${event.gameId} not found")
            return
        }

        if (cartFeatureScanner.appliesTo(game.platformSlug)) {
            cartFeatureScanner.scan(game.copy(localPath = event.localPath))
        }

        if (!hasTitleId(game.platformSlug)) {
            Logger.debug(TAG, "Platform ${game.platformSlug} doesn't use title IDs, skipping")
            return
        }

        if (gameDao.isTitleIdLocked(event.gameId)) {
            Logger.debug(TAG, "Title ID already locked for game ${event.gameId}, skipping extraction")
            return
        }

        val romFile = if (game.isMultiDisc) titleIdReader.gameFile(game) else File(event.localPath)
        if (romFile == null) {
            Logger.debug(TAG, "First disc of game ${event.gameId} is not on this device yet, skipping extraction")
            return
        }
        if (!romFile.exists()) {
            Logger.warn(TAG, "ROM file not found: ${event.localPath}")
            return
        }

        titleIdReader.readInto(game, romFile)
    }

    suspend fun extractTitleIdForGame(gameId: Long): Boolean {
        val game = gameDao.getById(gameId) ?: return false

        if (!hasTitleId(game.platformSlug)) {
            return false
        }

        if (gameDao.isTitleIdLocked(gameId)) {
            Logger.debug(TAG, "Title ID already locked for game $gameId, skipping")
            return true
        }

        val romFile = titleIdReader.gameFile(game) ?: return false
        return titleIdReader.readInto(game, romFile) != null
    }

    /**
     * Reads the title id off the game's own file again, past an established lock.
     *
     * Extraction gains platforms and formats over time, so the id a game carries is only as good
     * as the reader that produced it, and a recheck has to be able to replace one.
     */
    suspend fun recheckTitleId(gameId: Long): TitleIdRecheck {
        val game = gameDao.getById(gameId) ?: return TitleIdRecheck.Unsupported

        if (!hasTitleId(game.platformSlug)) {
            return TitleIdRecheck.Unsupported
        }

        val romFile = titleIdReader.gameFile(game) ?: return TitleIdRecheck.NoFile
        val titleId = titleIdReader.readInto(game, romFile) ?: return TitleIdRecheck.NotFound(romFile.name)
        return TitleIdRecheck.Found(titleId, game.titleId?.takeIf { it != titleId })
    }
}
