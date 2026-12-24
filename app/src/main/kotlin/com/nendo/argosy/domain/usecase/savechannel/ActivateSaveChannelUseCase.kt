package com.nendo.argosy.domain.usecase.savechannel

import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.domain.usecase.state.RestoreCachedStatesUseCase
import javax.inject.Inject

/**
 * Points one version of a game at a save channel, and replaces its live states with that channel's.
 */
class ActivateSaveChannelUseCase @Inject constructor(
    private val activeSaveRepository: ActiveSaveRepository,
    private val restoreCachedStatesUseCase: RestoreCachedStatesUseCase,
    private val contextResolver: SaveChannelContextResolver
) {
    suspend operator fun invoke(
        version: SaveVersion,
        channelName: String?,
        coreId: String? = null
    ): Boolean {
        val activated = activeSaveRepository.activateChannel(version, channelName)
        val context = contextResolver.resolve(version.gameId, coreId)
        if (context.movesStates) {
            restoreCachedStatesUseCase(
                version = version,
                channelName = channelName,
                emulatorPackage = context.emulatorPackage!!,
                coreId = context.coreId
            )
        }
        return activated
    }
}
