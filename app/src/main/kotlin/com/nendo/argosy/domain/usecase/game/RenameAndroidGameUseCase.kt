package com.nendo.argosy.domain.usecase.game

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.PlaySessionDao
import com.nendo.argosy.data.remote.romm.RomMUtils
import com.nendo.argosy.util.SearchNormalizer
import javax.inject.Inject

/**
 * Gives an Android app in the library a name of the player's own, in its past play sessions too. A
 * game that came from RomM keeps the server's name.
 */
class RenameAndroidGameUseCase @Inject constructor(
    private val gameDao: GameDao,
    private val playSessionDao: PlaySessionDao
) {
    suspend operator fun invoke(gameId: Long, name: String): Boolean {
        val title = name.trim()
        if (title.isEmpty()) return false
        val renamed = gameDao.renameAndroidApp(
            gameId = gameId,
            title = title,
            sortTitle = RomMUtils.createSortTitle(title),
            searchTitle = SearchNormalizer.normalize(title)
        )
        if (renamed == 0) return false
        playSessionDao.renameGame(gameId, title)
        return true
    }
}
