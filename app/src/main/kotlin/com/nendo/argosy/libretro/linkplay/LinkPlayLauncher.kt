package com.nendo.argosy.libretro.linkplay

import android.content.Context
import android.content.Intent
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.data.emulator.LaunchResult
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.PlatformDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.domain.usecase.game.LaunchGameUseCase
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

/**
 * Prepares a game for a link match the way a normal launch does, its save included.
 */
class LinkPlayLauncher @Inject constructor(
    @ApplicationContext private val context: Context,
    private val launchGame: LaunchGameUseCase,
    private val gameDao: GameDao,
    private val platformDao: PlatformDao,
    private val emulatorResolver: EmulatorResolver,
    private val syncPreferences: SyncPreferencesRepository
) {
    sealed class Prepared {
        class Ready(val intent: Intent) : Prepared()
        data object OtherEmulator : Prepared()
        data object Cancelled : Prepared()
        data object Failed : Prepared()
    }

    suspend fun canLink(gameId: Long): Boolean = withContext(Dispatchers.IO) { gameDao.getById(gameId)?.let(::canLink) == true }

    private fun canLink(game: GameEntity): Boolean {
        val core = LinkCore.forPlatform(game.platformSlug) ?: return false
        return game.localPath?.let { LinkCartridge.canLink(File(it), core) } == true
    }

    suspend fun prepare(gameId: Long, room: LinkRoomToJoin? = null): Prepared {
        val game = withContext(Dispatchers.IO) { gameDao.getById(gameId)?.takeIf(::canLink) } ?: return Prepared.Failed
        if (emulatorResolver.getEmulatorPackageForGame(game.id, game.platformId, game.platformSlug) != EmulatorRegistry.BUILTIN_PACKAGE) {
            return Prepared.OtherEmulator
        }
        return when (val launch = launchGame(gameId = gameId, allowVariantPrompt = false)) {
            is LaunchResult.Success -> LinkPlayIntents.from(context, launch.intent, room)?.let(Prepared::Ready) ?: Prepared.OtherEmulator
            LaunchResult.Cancelled -> Prepared.Cancelled
            else -> Prepared.Failed
        }
    }

    /**
     * Every downloaded game that can be linked with [game], itself first.
     */
    suspend fun partnersOf(game: GameEntity): List<GameEntity> = withContext(Dispatchers.IO) {
        val core = LinkCore.forPlatform(game.platformSlug) ?: return@withContext listOf(game)
        val owner = syncPreferences.getRommUserId()
        val others = platformDao.getAllPlatforms().filter { it.isVisible && core.supports(it.slug) }
            .flatMap { gameDao.getDownloadedGamesByPlatform(it.id, owner) }
            .filter { it.id != game.id && canLink(it) }
            .sortedBy { it.sortTitle }
        listOf(game) + others
    }
}
