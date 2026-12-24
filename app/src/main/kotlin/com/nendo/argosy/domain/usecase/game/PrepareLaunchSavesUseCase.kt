package com.nendo.argosy.domain.usecase.game

import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.sync.CrossEmulatorSaveMigrator
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.VersionSaveHandover
import com.nendo.argosy.domain.usecase.savechannel.ActivateSaveChannelUseCase
import javax.inject.Inject

/**
 * Settles whose save is in place before a launch compares it with anything: a save two versions
 * share, then the channel asked for, then the version's save from another emulator.
 */
class PrepareLaunchSavesUseCase @Inject constructor(
    private val versionSaveHandover: VersionSaveHandover,
    private val activeSaveRepository: ActiveSaveRepository,
    private val activateSaveChannel: ActivateSaveChannelUseCase,
    private val crossEmulatorSaveMigrator: CrossEmulatorSaveMigrator
) {
    /**
     * False when the save there is still another version's, and the launch has to leave it alone.
     * [fetchOwnSave] is the one of [VersionSaveHandover.beforeLaunch].
     */
    suspend operator fun invoke(
        version: SaveVersion,
        channelName: String?,
        fetchOwnSave: suspend (String, String?) -> Boolean
    ): Boolean {
        if (versionSaveHandover.beforeLaunch(version, fetchOwnSave) == VersionSaveHandover.Outcome.FAILED) return false
        if (channelName != null && activeSaveRepository.getActiveChannel(version) != channelName) {
            activateSaveChannel(version, channelName)
        }
        crossEmulatorSaveMigrator.migrateBeforeLaunch(version)
        return true
    }
}
