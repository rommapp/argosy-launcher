package com.nendo.argosy.data.remote.romm

import com.nendo.argosy.data.local.dao.RommSteamGameDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.RommSteamGameEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.steam.SteamAuthManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Which `romm_steam_games` record a library game is backed up to. A game resolves only when its
 * source is [GameSource.STEAM], a record carries its Steam app id, and a Steam account is signed
 * in. GOG, Epic and Amazon rows reuse the app id column for their own store ids and never resolve.
 * Nothing here writes to `games`.
 */
@Singleton
class RomMSteamBinding @Inject constructor(
    private val steamGameDao: RommSteamGameDao,
    private val steamAuthManager: SteamAuthManager
) {
    suspend fun recordFor(game: GameEntity): RommSteamGameEntity? {
        val appId = steamAppIdOf(game) ?: return null
        if (steamAuthManager.getActiveAccount() == null) return null
        return steamGameDao.getBySteamAppId(appId)
    }

    fun observeRecordFor(game: GameEntity): Flow<RommSteamGameEntity?> {
        val appId = steamAppIdOf(game) ?: return flowOf(null)
        return combine(
            steamAuthManager.observeActiveAccount(),
            steamGameDao.observeBySteamAppId(appId)
        ) { account, record -> record.takeIf { account != null } }
            .distinctUntilChanged()
    }

    private fun steamAppIdOf(game: GameEntity): Long? =
        game.steamAppId.takeIf { game.source == GameSource.STEAM }
}
