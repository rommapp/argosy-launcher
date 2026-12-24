package com.nendo.argosy.ui.screens.common

import com.nendo.argosy.data.emulator.GameLauncher
import com.nendo.argosy.data.emulator.VariantResolver
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.model.VariantCategory
import com.nendo.argosy.data.repository.GameRepository
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.SaveVersionKeys
import javax.inject.Inject

/**
 * Which of a game's files a launch plays: the active version, or one the player named. A null
 * [Picked.variantFileId] names the main file.
 */
sealed interface LaunchVersion {
    data object Active : LaunchVersion
    data class Picked(val variantFileId: Long?) : LaunchVersion
}

class LaunchVersions @Inject constructor(
    private val variantResolver: VariantResolver,
    private val gameLauncher: GameLauncher,
    private val gameRepository: GameRepository,
    private val saveVersionKeys: SaveVersionKeys
) {
    /**
     * The version whose saves a launch of [variantFileId] works with.
     */
    suspend fun saveVersionOf(gameId: Long, variantFileId: Long?): SaveVersion = saveVersionKeys.versionOfSession(gameId, variantFileId)

    /**
     * The `game_files` row [version] stands for, null for the main file.
     */
    suspend fun variantFileIdFor(game: GameEntity, version: LaunchVersion): Long? = when (version) {
        LaunchVersion.Active -> variantResolver.resolveVariant(game)?.id
        is LaunchVersion.Picked -> version.variantFileId
    }

    /**
     * The question to ask before [request] starts, null when a version is already settled or fewer
     * than two are downloaded.
     */
    suspend fun questionFor(game: GameEntity, request: LaunchRequest, variantFileId: Long?): VariantPickerState? {
        if (variantFileId != null || request.version != LaunchVersion.Active) return null
        val downloaded = gameLauncher.versionOptions(game).orEmpty()
            .filter { it.isDownloaded }
            .sortedBy { VariantCategory.fromKey(it.category).sortOrder }
        return if (downloaded.size > 1) VariantPickerState(request.gameId, downloaded, request) else null
    }

    /**
     * Makes a picked version the active one when its running copy comes back without a new start.
     */
    suspend fun remember(gameId: Long, version: LaunchVersion) {
        if (version is LaunchVersion.Picked) gameRepository.setLastPlayedVersion(gameId, version.variantFileId)
    }
}
