package com.nendo.argosy.data.sync

import com.nendo.argosy.data.emulator.BuiltinCoreResolver
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.StateCacheDao
import com.nendo.argosy.data.local.dao.StateOwnershipDao
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.runCatchingCancellable
import javax.inject.Inject

/**
 * Names the core of built-in states filed under the player's own id, as the one their game runs
 * with now. Later runs find none left.
 */
class BuiltinStateCoreNaming @Inject constructor(
    private val gameDao: GameDao,
    private val stateCacheDao: StateCacheDao,
    private val stateOwnershipDao: StateOwnershipDao,
    private val coreResolver: BuiltinCoreResolver
) {
    suspend fun run() {
        runCatchingCancellable {
            val gameIds = (stateCacheDao.getGameIdsWithoutCore(PLAYER) + stateOwnershipDao.getGameIdsWithoutCore(PLAYER)).toSet()
            gameIds.forEach { gameId ->
                val game = gameDao.getById(gameId) ?: return@forEach
                val core = coreResolver.resolveCoreId(gameId, game.platformId, game.platformSlug) ?: return@forEach
                stateCacheDao.nameCore(gameId, PLAYER, core)
                stateOwnershipDao.nameCore(gameId, PLAYER, core)
                Logger.info(TAG, "The built-in states of gameId=$gameId are filed under $core")
            }
        }.onFailure { Logger.warn(TAG, "Could not name the cores of older built-in states", it) }
    }

    private companion object {
        const val TAG = "BuiltinStateCoreNaming"
        const val PLAYER = EmulatorRegistry.BUILTIN_ID
    }
}
