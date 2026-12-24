package com.nendo.argosy.data.sync

import android.content.Context
import android.provider.Settings
import com.nendo.argosy.data.local.dao.PlaySessionDao
import com.nendo.argosy.data.local.dao.SaveCacheDao
import com.nendo.argosy.data.local.entity.SaveCacheEntity
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.storage.FileAccessLayer
import com.nendo.argosy.data.sync.platform.PlatformSaveHandlerRegistry
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Recognises a save the player made in a session Argosy ran and that never reached the game's
 * history.
 */
@Singleton
class MissedSessionSaves @Inject constructor(
    @ApplicationContext private val context: Context,
    private val playSessionDao: PlaySessionDao,
    private val saveCacheDao: SaveCacheDao,
    private val savePathResolver: SavePathResolver,
    private val saveHandlerRegistry: PlatformSaveHandlerRegistry,
    private val saveOwnershipTracker: SaveOwnershipTracker,
    private val fileAccessLayer: FileAccessLayer
) {
    /**
     * Whether [disk], the save at [savePath], is newer than [active], in no history entry of its
     * version, and last written while this device had the game running for [ownerUserId].
     */
    suspend fun isMissed(
        savePath: String,
        emulatorId: String,
        disk: SaveCacheManager.LocalSaveProbe.Present,
        active: SaveCacheEntity,
        ownerUserId: Long?
    ): Boolean {
        val version = active.version
        if (active.isHardcore || isInHistory(version, disk, ownerUserId)) return false
        if (saveOwnershipTracker.claim(savePath, emulatorId) is SaveClaim.Foreign) return false
        val writtenAt = writtenAt(savePath, version, emulatorId) ?: return false
        if (!writtenAt.isAfter(active.cachedAt)) return false
        return playSessionDao.wasRunningAt(
            gameId = version.gameId,
            ownerUserId = ownerUserId,
            deviceId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID).orEmpty(),
            startedBy = writtenAt,
            endedAfter = writtenAt.minusMillis(CLOSING_WRITE_MS)
        )
    }

    private suspend fun isInHistory(version: SaveVersion, disk: SaveCacheManager.LocalSaveProbe.Present, ownerUserId: Long?): Boolean =
        saveCacheDao.getByGameAndHash(version.gameId, version.romFileId, ownerUserId, disk.contentHash) != null ||
            disk.identityHash?.let { saveCacheDao.getLatestByGameAndIdentity(version.gameId, version.romFileId, ownerUserId, it) } != null

    private suspend fun writtenAt(savePath: String, version: SaveVersion, emulatorId: String): Instant? {
        val within = saveHandlerRegistry.sigil.saveWithin(version, emulatorId, savePath)
        val millis = when {
            within != null -> savePathResolver.newestWriteTime(
                within.copy(files = within.files.filterNot { it.extension.equals(CLOCK_EXTENSION, ignoreCase = true) })
            )
            fileAccessLayer.isDirectory(savePath) -> savePathResolver.findNewestFileTime(savePath)
            else -> fileAccessLayer.lastModified(savePath)
        }
        return millis?.takeIf { it > 0L }?.let(Instant::ofEpochMilli)
    }

    private companion object {
        const val CLOSING_WRITE_MS = 60_000L
        const val CLOCK_EXTENSION = "rtc"
    }
}
