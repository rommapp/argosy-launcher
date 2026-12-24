package com.nendo.argosy.data.sync

import com.nendo.argosy.data.emulator.VariantResolver
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.SaveCacheDao
import com.nendo.argosy.data.local.dao.SaveOwnershipDao
import com.nendo.argosy.data.local.entity.SaveOwnershipEntity
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Which saves an account switch puts on the device for the incoming account.
 */
@Singleton
class AccountSwitchIncomingSaves @Inject constructor(
    private val saveCacheDao: SaveCacheDao,
    private val saveOwnershipDao: SaveOwnershipDao,
    private val gameDao: GameDao,
    private val versionFiles: VersionFileResolver,
    private val sharedSaves: SharedVersionSaves,
    private val variantResolver: VariantResolver,
    private val artifactService: AccountSwitchArtifactService
) {
    /**
     * One save per place on the device: every emptied slot, and the newest save the account holds of
     * each version with none. Of versions that share a place, only the active one is listed.
     */
    suspend fun artifactsFor(toUserId: Long): List<AccountSwitchArtifact> {
        val fromRows = saveOwnershipDao.getInTransition()
            .filter {
                it.transitionState == SaveOwnershipEntity.STATE_CLEARED ||
                    it.transitionState == SaveOwnershipEntity.STATE_APPLYING
            }
            .mapNotNull { artifactService.artifactFor(it) }
        val fromCache = saveCacheDao.getVersionsForOwner(toUserId)
            .mapNotNull { saveCacheDao.getPlaceableForOwner(it.gameId, it.romFileId, toUserId) }
            .distinctBy { it.id }
            .filter { cache -> fromRows.none { versionFiles.areSame(it.version, cache.version) } }
            .map { cache ->
                AccountSwitchArtifact(
                    version = cache.version,
                    emulatorId = cache.emulatorId,
                    channelName = cache.channelName,
                    ownershipId = null,
                    savePath = null
                )
            }
        return (fromRows + fromCache).groupBy { it.gameId }.flatMap { (gameId, artifacts) -> onePerPlace(gameId, artifacts) }
    }

    private suspend fun onePerPlace(gameId: Long, artifacts: List<AccountSwitchArtifact>): List<AccountSwitchArtifact> {
        if (!versionFiles.hasOtherVersions(gameId)) return artifacts
        val active = activeVersionOf(gameId) ?: return artifacts
        val sharing = artifacts.map { it.emulatorId }.distinct().associateWith { sharedSaves.sharingWith(active, it) }
        val (ofActive, others) = artifacts.partition { versionFiles.areSame(it.version, active) }
        val (inActivePlace, elsewhere) = others.partition { artifact ->
            sharing.getValue(artifact.emulatorId).any { versionFiles.areSame(it, artifact.version) }
        }
        val slots = inActivePlace.filter { it.ownershipId != null }
        if (ofActive.any { it.ownershipId != null }) return ofActive + elsewhere + slots
        val slot = slots.firstOrNull() ?: return ofActive + elsewhere
        return elsewhere + slot.copy(version = active) + (slots - slot)
    }

    private suspend fun activeVersionOf(gameId: Long): SaveVersion? {
        val game = gameDao.getById(gameId) ?: return null
        val file = variantResolver.resolveVariant(game) ?: return SaveVersionKeys.mainOf(gameId)
        return SaveVersionKeys.ofRecord(gameId, SaveVersionKeys.ofFile(file))
    }
}
