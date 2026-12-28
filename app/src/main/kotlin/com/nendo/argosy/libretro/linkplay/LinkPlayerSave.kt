package com.nendo.argosy.libretro.linkplay

import com.nendo.argosy.data.emulator.VersionFolders
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.repository.ActiveSaveDiskJudge
import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.storage.AtomicFiles
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.libretro.LaunchMode
import com.nendo.argosy.libretro.SaveStateManager
import com.nendo.argosy.util.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

/**
 * Reads the save a player starts a link match with, the one a normal launch would use.
 */
class LinkPlayerSaves @Inject constructor(
    private val activeSaves: ActiveSaveRepository,
    private val saveCache: SaveCacheManager,
    private val diskJudge: ActiveSaveDiskJudge,
    private val versionKeys: SaveVersionKeys,
    private val syncPreferences: SyncPreferencesRepository
) : LinkSaveSource {
    override suspend fun load(game: LinkPlayGame): LinkPlayerSave = withContext(Dispatchers.IO) {
        val version = versionKeys.versionOfSession(game.gameId, game.variantFileId)
        val prefs = syncPreferences.preferences.first()
        val savesDir = VersionFolders.of(File(game.savesDir), game.variantFileId).apply { mkdirs() }
        val states = SaveStateManager(
            savesDir = savesDir,
            statesDir = savesDir,
            romPath = game.romPath,
            version = version,
            activeSaveRepository = activeSaves,
            saveCacheManager = saveCache,
            diskJudge = diskJudge,
            secureSaves = prefs.secureSaves,
            ownerUserId = prefs.rommUserId,
            channelName = activeSaves.getActiveChannel(version)
        )
        val restored = states.withRtcFromDisk(states.restoreSaveForLaunchMode(LaunchMode.RESUME))
        LinkPlayerSave(states.getSramFile(), restored.sramData, states.getRtcFile(), restored.rtcData, restored.switchToHardcore)
    }
}

/**
 * A player's save as a match begins, with its clock file if the game has one.
 */
class LinkPlayerSave(
    val file: File,
    val bytes: ByteArray?,
    private val clockFile: File,
    private val clock: ByteArray?,
    val isHardcore: Boolean
) {
    val clockStart: Long? = clock?.let(LinkedSaveFormat::clockStart)

    /**
     * Keeps a clock the game changed during the match, in the kind of file the player's core uses.
     */
    fun keepClock(start: Long?, nowSeconds: Long) {
        if (clock == null || start == null || start == clockStart || clockStart == null) return
        val changed = LinkedSaveFormat.clockFile(start, clock, nowSeconds) ?: return
        runCatching { AtomicFiles.write(clockFile, changed) }.onFailure { Logger.warn(TAG, "clock not kept: ${it.message}") }
    }

    private companion object {
        const val TAG = "LinkPlayerSave"
    }
}
