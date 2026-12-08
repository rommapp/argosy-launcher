package com.nendo.argosy.data.remote.romm

import com.nendo.argosy.data.local.dao.RommSteamGameDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.RommSteamGameEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.steam.SteamAuthManager
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

enum class SteamBindingGap { NOT_A_STEAM_GAME, STEAM_SIGNED_OUT, ROMM_SIGNED_OUT, NO_SERVER_RECORD }

/**
 * Which `romm_steam_games` record of the signed-in RomM account a library game is backed up to.
 * A game resolves only when its source is [GameSource.STEAM], a record carries its Steam app id,
 * and a Steam account is signed in. GOG, Epic and Amazon rows reuse the app id column for their
 * own store ids and never resolve. Nothing here writes to `games`.
 */
@Singleton
class RomMSteamBinding @Inject constructor(
    private val steamGameDao: RommSteamGameDao,
    private val steamAuthManager: SteamAuthManager,
    private val syncPreferencesRepository: SyncPreferencesRepository
) {
    suspend fun recordFor(game: GameEntity): RommSteamGameEntity? {
        val appId = steamAppIdOf(game) ?: return null
        if (steamAuthManager.getActiveAccount() == null) return null
        val ownerUserId = syncPreferencesRepository.getRommUserId() ?: return null
        return steamGameDao.getBySteamAppId(ownerUserId, appId)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeRecordFor(game: GameEntity): Flow<RommSteamGameEntity?> {
        val appId = steamAppIdOf(game) ?: return flowOf(null)
        val record = syncPreferencesRepository.preferences
            .map { it.rommUserId }
            .distinctUntilChanged()
            .flatMapLatest { owner ->
                if (owner == null) flowOf(null) else steamGameDao.observeBySteamAppId(owner, appId)
            }
        return combine(steamAuthManager.observeActiveAccount(), record) { account, stored ->
            stored.takeIf { account != null }
        }.distinctUntilChanged()
    }

    suspend fun gapFor(game: GameEntity): SteamBindingGap? = when {
        steamAppIdOf(game) == null -> SteamBindingGap.NOT_A_STEAM_GAME
        steamAuthManager.getActiveAccount() == null -> SteamBindingGap.STEAM_SIGNED_OUT
        syncPreferencesRepository.getRommUserId() == null -> SteamBindingGap.ROMM_SIGNED_OUT
        recordFor(game) == null -> SteamBindingGap.NO_SERVER_RECORD
        else -> null
    }

    private fun steamAppIdOf(game: GameEntity): Long? =
        game.steamAppId.takeIf { game.source == GameSource.STEAM }
}
