package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.local.dao.EmulatorConfigDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.libretro.LibretroCoreRegistry
import com.nendo.argosy.util.Logger
import javax.inject.Inject

/**
 * The core RetroArch runs [GameEntity] with: the game's override, else the platform default,
 * else the registry's default core for the platform. Launching and state paths both read it, so
 * a state lands in the folder of the core that wrote it.
 */
class RetroArchCoreResolver @Inject constructor(
    private val emulatorConfigDao: EmulatorConfigDao
) {
    suspend fun coreFor(game: GameEntity): String? {
        emulatorConfigDao.getByGameId(game.id)?.coreName?.let { configured ->
            val corrected = normalizeLegacyCoreName(configured, game.platformSlug)
            Logger.debug(TAG, "Core selection: game-specific override -> $corrected")
            return corrected
        }
        emulatorConfigDao.getDefaultForPlatform(game.platformId)?.coreName?.let { configured ->
            val corrected = normalizeLegacyCoreName(configured, game.platformSlug)
            Logger.debug(TAG, "Core selection: platform default -> $corrected")
            return corrected
        }
        EmulatorRegistry.getDefaultCore(game.platformSlug)?.let { defaultCore ->
            Logger.debug(TAG, "Core selection: registry default -> ${defaultCore.id}")
            return defaultCore.id
        }
        val preferredCore = EmulatorRegistry.getPreferredCore(game.platformSlug)
        Logger.debug(TAG, "Core selection: registry preferred -> $preferredCore")
        return preferredCore
    }

    private fun normalizeLegacyCoreName(coreName: String, platformSlug: String): String {
        val externalCores = EmulatorRegistry.getSelectableCores(platformSlug, isBuiltIn = false)
        if (externalCores.any { it.id == coreName }) {
            return coreName
        }

        val isBuiltinCore = LibretroCoreRegistry.getCoresForPlatform(platformSlug).any { it.coreId == coreName }
        if (isBuiltinCore) {
            val fallback = EmulatorRegistry.getDefaultSelectableCore(platformSlug, isBuiltIn = false)?.id
            if (fallback != null) {
                Logger.warn(TAG, "Core '$coreName' is a built-in core; using '$fallback' for external RetroArch")
                return fallback
            }
        }

        val match = externalCores.find { it.id.startsWith(coreName) }
        if (match != null) {
            Logger.debug(TAG, "Core name corrected: $coreName -> ${match.id}")
            return match.id
        }
        return coreName
    }

    private companion object {
        const val TAG = "GameLauncher"
    }
}
