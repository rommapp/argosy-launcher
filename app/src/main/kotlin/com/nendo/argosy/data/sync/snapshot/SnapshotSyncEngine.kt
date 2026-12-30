package com.nendo.argosy.data.sync.snapshot

import android.content.Context
import com.nendo.argosy.core.notification.NotificationDuration
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.core.notification.NotificationType
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.SaveCacheDao
import com.nendo.argosy.data.local.dao.SaveSyncDao
import com.nendo.argosy.data.local.dao.SnapshotChannelDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.SaveCacheEntity
import com.nendo.argosy.data.local.entity.SigilSyncStateEntity
import com.nendo.argosy.data.local.entity.SnapshotChannelEntity
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.remote.romm.RomMApi
import com.nendo.argosy.data.remote.romm.RomMRomFile
import com.nendo.argosy.data.remote.romm.RomMSnapshot
import com.nendo.argosy.data.remote.romm.RomMSnapshotSave
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.repository.SaveDownloader
import com.nendo.argosy.data.repository.SaveSyncApiClient
import com.nendo.argosy.data.repository.SaveSyncResult
import com.nendo.argosy.data.sync.SaveArchiver
import com.nendo.argosy.data.sync.SaveBytes
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.data.sync.VersionFile
import com.nendo.argosy.data.sync.VersionFileResolver
import com.nendo.argosy.data.sync.platform.SigilCollect
import com.nendo.argosy.data.sync.platform.SigilPendingState
import com.nendo.argosy.data.sync.platform.SigilSaveHandler
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.runCatchingCancellable
import com.squareup.moshi.Moshi
import dagger.Lazy
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import android.os.Build
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

sealed class SnapshotSyncResult {
    data object NotEligible : SnapshotSyncResult()
    data object NoConnection : SnapshotSyncResult()

    /**
     * RomM answers and none of the game's files there is known to be this one.
     */
    data object NotMatched : SnapshotSyncResult()
    data object UpToDate : SnapshotSyncResult()

    /**
     * Neither this device nor the channel holds a save: no local save, nothing held, no current.
     */
    data object Empty : SnapshotSyncResult()
    data class Pushed(val snapshotId: Long) : SnapshotSyncResult()
    data class Branched(val snapshotId: Long, val channelLabel: String) : SnapshotSyncResult()
    data class Applied(val snapshotId: Long) : SnapshotSyncResult()
    data class Conflict(
        val current: RomMSnapshot?,
        val currentId: Long?,
        val localSavePath: String? = null
    ) : SnapshotSyncResult()
    data class HardcoreDowngrade(val currentId: Long?) : SnapshotSyncResult()
    data class Failed(val reason: String, val failure: SnapshotFailure? = null) : SnapshotSyncResult()
}

/**
 * A snapshot to put on this device: [snapshotId] in the channel [channelId], or that channel's
 * latest when null.
 */
data class SnapshotTarget(val channelName: String?, val channelId: String?, val snapshotId: Long?)

/**
 * A save as it travels in a push: [format] is `neutral` for a unit Sigil built and `native` for the
 * files the emulator wrote, packed the way the legacy upload packs them.
 */
data class SnapshotUnit(
    val bytes: SaveBytes,
    val name: String,
    val contentHash: String,
    val identityHash: String,
    val shape: String,
    val format: String
)

/**
 * Save sync against RomM's snapshot API for every game RomM knows, on every Argosy save channel:
 * list the channel's current, decide on the device, then push or download. A push of the built-in
 * emulator lists every live state of the running core, and any other push carries its parent's
 * states. A push with no save of its own carries its parent's save.
 */
@Singleton
class SnapshotSyncEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val gameDao: GameDao,
    private val channelDao: SnapshotChannelDao,
    private val saveCacheDao: SaveCacheDao,
    private val saveSyncDao: SaveSyncDao,
    private val sigilSaveHandler: SigilSaveHandler,
    private val saveCacheManager: Lazy<SaveCacheManager>,
    private val saveDownloader: Lazy<SaveDownloader>,
    private val apiClient: Lazy<SaveSyncApiClient>,
    private val saveArchiver: SaveArchiver,
    private val syncPreferencesRepository: SyncPreferencesRepository,
    private val pusher: SnapshotPusher,
    private val fileResolver: SnapshotFileResolver,
    private val saveScreenshots: com.nendo.argosy.hardware.SaveScreenshotCapture,
    private val snapshotStates: SnapshotStates,
    private val emulatorStamper: SnapshotEmulatorStamper,
    private val activeSaveRepository: com.nendo.argosy.data.repository.ActiveSaveRepository,
    private val notificationManager: NotificationManager,
    private val noticeCopy: SnapshotNoticeCopy,
    private val versionFiles: VersionFileResolver,
    private val deviceSaves: DeviceSaves
) {
    private val locks = ConcurrentHashMap<Long, Mutex>()

    private class ChannelView(
        val api: RomMApi,
        val deviceId: String,
        val ownerUserId: Long,
        val source: VersionFile,
        val version: SaveVersion,
        val file: RomMRomFile,
        val label: String,
        val stored: SnapshotChannelEntity?,
        val current: RomMSnapshot?,
        val channelId: String,
        val isNewChannel: Boolean,
        val ownChannelLabels: List<String>
    ) {
        val game: GameEntity get() = source.game

        val storedAs: SaveVersion = SaveVersionKeys.ofRecord(version.gameId, file.id)
    }

    private sealed class LocalSave {
        data object None : LocalSave()
        data class Unreadable(val reason: String) : LocalSave()
        data class Sigil(val unit: SigilCollect.Found) : LocalSave()
        data class Native(val savePath: String, val contentHash: String) : LocalSave()

        val hashes: SaveHashes?
            get() = when (this) {
                is Sigil -> SaveHashes(unit.contentHash, unit.identityHash)
                is Native -> SaveHashes(contentHash, contentHash)
                else -> null
            }

        val path: String?
            get() = when (this) {
                is Sigil -> unit.root
                is Native -> savePath
                else -> null
            }

        val pending: SigilPendingState?
            get() = (this as? Sigil)?.unit?.pending
    }

    /**
     * Whether the server keeps snapshots and has a file for [version].
     */
    suspend fun isEligible(version: SaveVersion): Boolean =
        !version.isUnknownToRomM && apiClient.get().getCapabilities().supportsSnapshots &&
            gameDao.getById(version.gameId)?.rommId != null

    /**
     * Brings the channel and this device in step. [pushesStates] false leaves changed states for a
     * later sync, so a launch never waits on uploading them. [placesServerSave] false never writes
     * the server's save to this device: a save missing from disk fails, and an unchanged save
     * behind a newer current is up to date until the next sync that may place it.
     */
    suspend fun sync(
        version: SaveVersion,
        emulatorId: String,
        channelName: String?,
        isHardcore: Boolean = false,
        pushesStates: Boolean = true,
        placesServerSave: Boolean = true
    ): SnapshotSyncResult =
        locked(version) {
            val gameId = version.gameId
            val ctx = load(version, channelName) ?: return@locked notReady(version)
            val local = localSave(ctx.source, emulatorId)
            if (local is LocalSave.Unreadable) {
                if (pushesStates) pushStatesAlone(ctx, emulatorId, isHardcore, local.reason)
                return@locked SnapshotSyncResult.Failed(local.reason)
            }
            if (!placesServerSave && local is LocalSave.None) {
                Logger.warn(TAG, "[SaveSync] SNAPSHOT gameId=$gameId | no save on disk to push for $emulatorId, nothing placed")
                if (pushesStates) pushStatesAlone(ctx, emulatorId, isHardcore, NO_SAVE_ON_DISK_REASON)
                return@locked SnapshotSyncResult.Failed(NO_SAVE_ON_DISK_REASON, SnapshotFailure.NO_SAVE_HERE)
            }
            syncWithoutSave(ctx, local, emulatorId, channelName, isHardcore, pushesStates)?.let { return@locked it }
            val held = heldOnThisCard(ctx, local, emulatorId)
            val action = SnapshotDecision.decide(held, currentPoint(ctx.current), local.hashes)
            Logger.info(TAG, "[SaveSync] SNAPSHOT gameId=$gameId channel=${ctx.label}/${ctx.channelId} held=${ctx.stored?.heldSnapshotId} current=${ctx.current?.id} | $action")
            when (action) {
                SnapshotAction.Nothing -> {
                    if (local is LocalSave.None && ctx.current == null && held(ctx) == null) {
                        return@locked SnapshotSyncResult.Empty
                    }
                    commitSigilState(local)
                    markReached(ctx, local.hashes?.contentHash)
                    if (local.hashes != null) {
                        markInStep(ctx, emulatorId)
                        sigilSaveHandler.rememberCard(version, emulatorId)
                    }
                    val pushed = if (pushesStates) pushChangedStates(ctx, emulatorId, isHardcore) else null
                    pushed ?: SnapshotSyncResult.UpToDate
                }
                is SnapshotAction.Push -> if (
                    held(ctx) == null && ctx.current == null && isUnchangedServerPlacement(ctx.source, emulatorId, channelName)
                ) {
                    Logger.info(TAG, "[SaveSync] SNAPSHOT gameId=$gameId | the save is still the server save placed here, not pushed")
                    markInStep(ctx, emulatorId)
                    SnapshotSyncResult.UpToDate
                } else {
                    val pushed = pushLocal(ctx, local, emulatorId, channelName, action.expectedCurrentId, isHardcore, false, action.parentSnapshotId)
                    if (pushed is SnapshotSyncResult.Failed && pushesStates) pushStatesAlone(ctx, emulatorId, isHardcore, pushed.reason)
                    pushed
                }
                is SnapshotAction.Adopt -> {
                    val result = adopt(ctx, ctx.current ?: return@locked SnapshotSyncResult.UpToDate)
                    commitSigilState(local)
                    markReached(ctx, local.hashes?.contentHash)
                    markInStep(ctx, emulatorId)
                    sigilSaveHandler.rememberCard(version, emulatorId)
                    result
                }
                is SnapshotAction.Download -> if (placesServerSave) {
                    apply(ctx, action.snapshotId, emulatorId, channelName)
                } else {
                    Logger.info(TAG, "[SaveSync] SNAPSHOT gameId=$gameId | save unchanged behind #${action.snapshotId}, left for the next launch")
                    SnapshotSyncResult.UpToDate
                }
                is SnapshotAction.Conflict -> {
                    markUploadPending(ctx, emulatorId)
                    SnapshotSyncResult.Conflict(ctx.current, action.currentId, local.path)
                }
            }
        }

    /**
     * Pushes states that changed while the save did not, or that belong to a game with no save. With
     * a save present the auto state alone makes no snapshot, and a save that is itself out of step
     * is left for [sync]. A save that cannot be read or that the server refused as too large never
     * holds its states back: they go alone on top of the held save.
     */
    suspend fun syncStates(
        version: SaveVersion,
        emulatorId: String,
        channelName: String?,
        isHardcore: Boolean = false
    ): SnapshotSyncResult = locked(version) {
        val ctx = load(version, channelName) ?: return@locked notReady(version)
        val local = localSave(ctx.source, emulatorId)
        if (local is LocalSave.Unreadable) {
            return@locked pushStatesAlone(ctx, emulatorId, isHardcore, local.reason) ?: SnapshotSyncResult.Failed(local.reason)
        }
        syncWithoutSave(ctx, local, emulatorId, channelName, isHardcore, pushesStates = true)?.let { return@locked it }
        val hashes = local.hashes ?: return@locked SnapshotSyncResult.UpToDate
        val action = SnapshotDecision.decide(held(ctx), currentPoint(ctx.current), hashes)
        when {
            action == SnapshotAction.Nothing -> pushChangedStates(ctx, emulatorId, isHardcore)
            action is SnapshotAction.Push && refusedAsTooLarge(ctx, hashes.contentHash) ->
                pushStatesAlone(ctx, emulatorId, isHardcore, TOO_LARGE_REASON)
            else -> null
        } ?: SnapshotSyncResult.UpToDate
    }

    private suspend fun syncWithoutSave(
        ctx: ChannelView,
        local: LocalSave,
        emulatorId: String,
        channelName: String?,
        isHardcore: Boolean,
        pushesStates: Boolean
    ): SnapshotSyncResult? {
        val held = held(ctx)
        if (local !is LocalSave.None || held?.save != null) return null
        val live = liveStates(ctx, emulatorId) ?: return null
        val unchanged = if (ctx.current == null && held == null) SnapshotSyncResult.Empty else SnapshotSyncResult.UpToDate
        if (isHardcore) return unchanged
        val current = ctx.current?.let { StatesPoint(it.id, slotsOf(it, live.core), hasSave = it.save != null) }
        val heldStates = held?.let { StatesPoint(it.id, heldSlots(ctx, it.id, live.core), byChoice = it.byChoice) }
        val action = SnapshotDecision.decideStates(heldStates, current, live.slots)
        Logger.info(TAG, "[SaveSync] SNAPSHOT gameId=${ctx.game.id} channel=${ctx.label}/${ctx.channelId} held=${held?.id} current=${ctx.current?.id} states=${live.slots.keys} no save | $action")
        return when (action) {
            SnapshotAction.Nothing -> unchanged
            is SnapshotAction.Push -> if (pushesStates) {
                push(ctx, null, PushSource(emulatorId), action.expectedCurrentId, false, false, action.parentSnapshotId, live)
            } else {
                unchanged
            }
            is SnapshotAction.Adopt -> ctx.current?.let { adopt(ctx, it) } ?: unchanged
            is SnapshotAction.Download -> apply(
                ctx, action.snapshotId, emulatorId, channelName, byChoice = action.snapshotId != ctx.current?.id
            )
            is SnapshotAction.Conflict -> SnapshotSyncResult.Conflict(ctx.current, action.currentId)
        }
    }

    private suspend fun pushChangedStates(ctx: ChannelView, emulatorId: String, isHardcore: Boolean): SnapshotSyncResult? {
        val held = held(ctx) ?: return null
        val current = ctx.current ?: return null
        if (isHardcore || current.isHardcore || (held.id != current.id && !held.byChoice)) return null
        val live = liveStates(ctx, emulatorId)?.takeIf { it.slots.isNotEmpty() } ?: return null
        val heldSlots = heldSlots(ctx, held.id, live.core) ?: return null
        val changedByHand = live.slots - SnapshotStates.AUTO_SLOT != heldSlots - SnapshotStates.AUTO_SLOT
        if (!changedByHand) return null
        return push(ctx, null, PushSource(emulatorId), current.id, false, false, held.id, live)
    }

    private suspend fun pushStatesAlone(
        ctx: ChannelView,
        emulatorId: String,
        isHardcore: Boolean,
        saveHeldBack: String
    ): SnapshotSyncResult? {
        val held = held(ctx)
        val current = ctx.current
        if (isHardcore || current?.isHardcore == true || (held == null) != (current == null)) return null
        if (held != null && held.id != current?.id && !held.byChoice) return null
        val live = liveStates(ctx, emulatorId)?.takeIf { it.slots.isNotEmpty() } ?: return null
        val baseline = if (held == null) emptyMap<String, String>() else heldSlots(ctx, held.id, live.core) ?: return null
        if (live.slots == baseline) return null
        Logger.info(TAG, "[SaveSync] SNAPSHOT gameId=${ctx.game.id} | the save is not sent ($saveHeldBack), its states go alone")
        return push(ctx, null, PushSource(emulatorId), current?.id, false, false, held?.id, live)
    }

    private suspend fun snapshotOf(ctx: ChannelView, id: Long): RomMSnapshot? =
        ctx.current?.takeIf { it.id == id }
            ?: runCatchingCancellable { ctx.api.getSnapshot(id, ctx.deviceId) }.getOrNull()?.takeIf { it.isSuccessful }?.body()

    private suspend fun heldSlots(ctx: ChannelView, heldId: Long, core: String): Map<String, String>? =
        snapshotOf(ctx, heldId)?.let { slotsOf(it, core) }

    private fun slotsOf(snapshot: RomMSnapshot, core: String): Map<String, String> = snapshotStates.slotsOf(snapshot, core)

    /**
     * Resolves a conflict for the local save: pushed on top of the channel's current, which
     * rewrites no history.
     */
    suspend fun keepLocal(
        version: SaveVersion,
        emulatorId: String,
        channelName: String?,
        isHardcore: Boolean = false,
        approveHardcoreDowngrade: Boolean = false
    ): SnapshotSyncResult = locked(version) {
        val ctx = load(version, channelName) ?: return@locked notReady(version)
        val local = localSave(ctx.source, emulatorId)
        pushLocal(ctx, local, emulatorId, channelName, ctx.current?.id, isHardcore, approveHardcoreDowngrade, ctx.stored?.heldSnapshotId)
    }

    /**
     * Pushes the local save as the first snapshot of a new channel named for this device and day,
     * forked from the snapshot this device held on [sourceChannel]. The source channel is left as
     * the server has it.
     */
    suspend fun branch(
        version: SaveVersion,
        emulatorId: String,
        sourceChannel: String?,
        isHardcore: Boolean = false
    ): SnapshotSyncResult =
        locked(version) {
            val source = load(version, sourceChannel) ?: return@locked notReady(version)
            val label = SnapshotChannels.branchLabel(
                deviceName = "${Build.MANUFACTURER} ${Build.MODEL}",
                day = LocalDate.now(),
                taken = activeSaveRepository.registeredChannels(version) + source.ownChannelLabels
            )
            val ctx = load(version, label) ?: return@locked notReady(version)
            val local = localSave(ctx.source, emulatorId)
            val parent = source.stored?.heldSnapshotId ?: source.current?.id
            when (val pushed = pushLocal(ctx, local, emulatorId, label, null, isHardcore, false, parent)) {
                is SnapshotSyncResult.Pushed -> {
                    markInStep(source, emulatorId)
                    SnapshotSyncResult.Branched(pushed.snapshotId, label)
                }
                else -> pushed
            }
        }

    suspend fun revert(version: SaveVersion, emulatorId: String, channelName: String?): SnapshotSyncResult = locked(version) {
        val ctx = load(version, channelName) ?: return@locked notReady(version)
        val held = ctx.stored?.heldSnapshotId ?: ctx.current?.id ?: return@locked SnapshotSyncResult.UpToDate
        apply(ctx, held, emulatorId, channelName, byChoice = held != ctx.current?.id)
    }

    /**
     * Pushes one cached save from an offline chain. The first push of a chain the user chose to
     * keep goes on top of the channel's current ([onTopOfCurrent]); every later one expects the
     * snapshot the push before it made, so the chain lands in order or stops at the first conflict.
     * The push carries the format recorded on cache row [cacheId], and marks that row synced once
     * it lands. A cached save that is the held or current snapshot's save pushes nothing.
     */
    suspend fun pushCached(
        version: SaveVersion,
        emulatorId: String,
        channelName: String?,
        cacheFile: File,
        onTopOfCurrent: Boolean,
        cacheId: Long?,
        isHardcore: Boolean = false,
        approveHardcoreDowngrade: Boolean = false
    ): SnapshotSyncResult = locked(version) {
        val ctx = load(version, channelName) ?: return@locked notReady(version)
        val format = cacheId?.let { saveCacheDao.getById(it) }?.saveFormat ?: SaveCacheEntity.FORMAT_NATIVE
        val unit = unitFromCache(cacheFile, format) ?: return@locked SnapshotSyncResult.Failed("cached save ${cacheFile.name} is empty")
        try {
            val unitHashes = SaveHashes(unit.contentHash, unit.identityHash)
            val onServer = listOfNotNull(held(ctx)?.save, currentPoint(ctx.current)?.save)
            if (onServer.any { unitHashes.sameSaveAs(it) }) {
                Logger.info(TAG, "[SaveSync] SNAPSHOT gameId=${version.gameId} | cached save ${cacheFile.name} is already on the server, not pushed")
                markReached(ctx, unit.contentHash, cacheId)
                if (isNewestCached(ctx, cacheId)) markInStep(ctx, emulatorId)
                return@locked SnapshotSyncResult.UpToDate
            }
            val expected = if (onTopOfCurrent) ctx.current?.id else ctx.stored?.heldSnapshotId ?: ctx.current?.id
            push(ctx, unit, PushSource(emulatorId, cacheId = cacheId), expected, isHardcore, approveHardcoreDowngrade, ctx.stored?.heldSnapshotId)
        } finally {
            unit.bytes.release()
        }
    }

    suspend fun keepServer(version: SaveVersion, emulatorId: String, channelName: String?): SnapshotSyncResult = locked(version) {
        val ctx = load(version, channelName) ?: return@locked notReady(version)
        val current = ctx.current ?: return@locked SnapshotSyncResult.Empty
        apply(ctx, current.id, emulatorId, channelName)
    }

    /**
     * Fetches the save of the channel's current snapshot into the save cache. The save on disk, the
     * active save and the held snapshot stay as they are.
     */
    suspend fun cacheCurrent(version: SaveVersion, channelName: String?): Boolean = locked(version) {
        val ctx = load(version, channelName) ?: return@locked false
        val save = ctx.current?.save ?: return@locked false
        saveDownloader.get().downloadToCache(save.id, ctx.version, syncKeyOf(ctx), activate = false, fromSnapshot = true) != null
    }

    /**
     * Puts [target] and its channel on this device without changing the channel on the server. The
     * device keeps the snapshot until it is played on, and the next push names it as the parent.
     * [moveChannel] makes the named channel the version's active one. When it answers false, or any
     * other step fails, everything goes back, and it is asked to return to the channel before.
     */
    suspend fun switchTo(
        version: SaveVersion,
        emulatorId: String,
        target: SnapshotTarget,
        moveChannel: suspend (String?) -> Boolean
    ): SnapshotSyncResult = locked(version) {
        val ctx = load(version, target.channelName, target.channelId) ?: return@locked notReady(version)
        val snapshotId = target.snapshotId ?: ctx.current?.id ?: return@locked SnapshotSyncResult.Empty
        apply(ctx, snapshotId, emulatorId, target.channelName, byChoice = snapshotId != ctx.current?.id, moveChannel = moveChannel)
    }

    private suspend fun <T> locked(version: SaveVersion, block: suspend () -> T): T = withContext(Dispatchers.IO) {
        locks.computeIfAbsent(version.gameId) { Mutex() }.withLock { block() }
    }

    private suspend fun notReady(version: SaveVersion): SnapshotSyncResult = when {
        !isEligible(version) -> SnapshotSyncResult.NotEligible
        !isMissingOnServer(version) -> SnapshotSyncResult.NoConnection
        versionFiles.isMain(version) -> SnapshotSyncResult.NotMatched
        else -> SnapshotSyncResult.NotEligible
    }

    /**
     * Whether RomM answers for [version]'s game and has no file known to be [version]'s.
     */
    suspend fun isMissingOnServer(version: SaveVersion): Boolean {
        val api = apiClient.get().getApi() ?: return false
        val file = versionFiles.resolve(version) ?: return !versionFiles.isMain(version)
        return fileResolver.isMissingOnServer(api, file)
    }

    private suspend fun load(version: SaveVersion, channelName: String?, channelId: String? = null): ChannelView? {
        if (!isEligible(version)) return null
        return versionFiles.resolve(version)?.let { source -> load(source, channelName, channelId) { source.isMain } }
    }

    private suspend fun loadHeld(held: HeldSnapshot, channelName: String?): ChannelView? {
        if (!isEligible(held.version)) return null
        val source = versionFiles.resolveHeld(held.version, held.romPath) ?: return null
        val game = gameDao.getById(held.gameId) ?: return null
        return load(source, channelName, channelId = null) { file ->
            source.isMain && when (game.mainRomFileId) {
                SaveVersionKeys.MAIN_FILE -> game.localPath == null || game.localPath == source.romPath
                else -> game.mainRomFileId == file.id
            }
        }
    }

    private suspend fun load(
        source: VersionFile,
        channelName: String?,
        channelId: String?,
        isMain: (RomMRomFile) -> Boolean
    ): ChannelView? {
        val gameId = source.game.id
        val client = apiClient.get()
        val api = client.getApi() ?: return null
        val deviceId = client.getDeviceId() ?: return null
        val file = fileResolver.fileOf(api, source) ?: run {
            Logger.warn(TAG, "[SaveSync] SNAPSHOT gameId=$gameId | ${source.version} has no RomM file record")
            return null
        }
        val label = SnapshotChannels.labelOf(channelName)
        val ownerUserId = syncPreferencesRepository.getRommUserId() ?: SigilSyncStateEntity.NO_OWNER
        val stored = channelDao.get(ownerUserId, gameId, file.id, label)
        val channels = runCatchingCancellable { api.listChannels(listOf(file.id)) }.getOrNull()
            ?.takeIf { it.isSuccessful }?.body() ?: return null
        val channel = channels.firstOrNull { it.id == (channelId ?: stored?.channelId) }
            ?: channels.filter { it.isOwn && it.label.equals(label, ignoreCase = true) }
                .maxByOrNull { it.current?.createdAt.orEmpty() }
        val foundId = channel?.id ?: UUID.randomUUID().toString()
        return ChannelView(
            api = api,
            deviceId = deviceId,
            ownerUserId = ownerUserId,
            source = source,
            version = if (isMain(file)) SaveVersionKeys.mainOf(gameId) else SaveVersionKeys.ofRecord(gameId, file.id),
            file = file,
            label = label,
            stored = stored?.takeIf { it.channelId == foundId },
            current = channel?.current,
            channelId = foundId,
            isNewChannel = channel == null,
            ownChannelLabels = channels.filter { it.isOwn }.map { it.label }
        )
    }

    private suspend fun localSave(file: VersionFile, emulatorId: String): LocalSave =
        when (val collected = sigilSaveHandler.collectHashes(file.version, emulatorId)) {
            is SigilCollect.Found -> LocalSave.Sigil(collected)
            SigilCollect.Absent -> LocalSave.None
            is SigilCollect.Unreadable -> LocalSave.Unreadable(collected.reason)
            SigilCollect.NotRouted -> nativeSave(file, emulatorId)
        }

    private suspend fun isUnchangedServerPlacement(file: VersionFile, emulatorId: String, channelName: String?): Boolean {
        val savePath = deviceSaves.discoverSavePath(file, emulatorId) ?: return false
        return saveCacheManager.get().isUnchangedServerPlacement(file.version, emulatorId, channelName, savePath)
    }

    private suspend fun nativeSave(file: VersionFile, emulatorId: String): LocalSave {
        val savePath = deviceSaves.discoverSavePath(file, emulatorId) ?: return LocalSave.None
        val hash = saveCacheManager.get().calculateLocalSaveHash(savePath, file.version, emulatorId) ?: return LocalSave.None
        return LocalSave.Native(savePath, hash)
    }

    private fun held(ctx: ChannelView): SnapshotPoint? {
        val stored = ctx.stored ?: return null
        val id = stored.heldSnapshotId ?: return null
        val save = stored.heldSaveHash?.let { SaveHashes(it, stored.heldSaveIdentityHash ?: it) }
        return SnapshotPoint(id, save, stored.heldByChoice)
    }

    private suspend fun heldOnThisCard(ctx: ChannelView, local: LocalSave, emulatorId: String): SnapshotPoint? {
        val held = held(ctx) ?: return null
        val mine = local.hashes ?: return held
        val heldSave = held.save ?: return held
        if (mine.sameSaveAs(heldSave)) return held
        if (isCachedAs(ctx, heldSave.contentHash, mine.identityHash)) {
            return held.copy(save = heldSave.copy(identityHash = mine.identityHash))
        }
        if (!sigilSaveHandler.isOnAnotherCard(ctx.version, emulatorId)) return held
        Logger.info(TAG, "[SaveSync] SNAPSHOT gameId=${ctx.game.id} | the save here is on another memory card than #${held.id} was, not taken for progress on it")
        return null
    }

    private suspend fun isCachedAs(ctx: ChannelView, contentHash: String, identityHash: String): Boolean =
        cacheChannelsOf(ctx).any { channel ->
            saveCacheDao.getAllByGameChannelAndHash(ctx.version.gameId, ctx.version.romFileId, cacheOwnerOf(ctx), channel, contentHash)
                .any { it.identityHash == identityHash }
        }

    private fun currentPoint(current: RomMSnapshot?): SnapshotPoint? = current?.let { snapshot ->
        SnapshotPoint(snapshot.id, snapshot.save?.hashes())
    }

    private suspend fun pushLocal(
        ctx: ChannelView,
        local: LocalSave,
        emulatorId: String,
        channelName: String?,
        expectedCurrentId: Long?,
        isHardcore: Boolean,
        approveHardcoreDowngrade: Boolean,
        parentSnapshotId: Long? = null
    ): SnapshotSyncResult {
        local.hashes?.contentHash?.let { hash ->
            if (refusedAsTooLarge(ctx, hash)) return tooLarge(ctx)
        }
        if (local is LocalSave.None) {
            val live = liveStates(ctx, emulatorId)?.takeIf { it.slots.isNotEmpty() && !isHardcore }
                ?: return SnapshotSyncResult.Failed("no local save to push")
            val parent = ctx.current?.takeIf { it.save != null }?.id ?: parentSnapshotId ?: ctx.current?.id
            return push(ctx, null, PushSource(emulatorId), expectedCurrentId, false, approveHardcoreDowngrade, parent, live)
        }
        val packed = when (val save = packLocal(ctx.source, local, emulatorId, channelName, isHardcore)) {
            is PackedSave.Packed -> save
            is PackedSave.Failed -> return SnapshotSyncResult.Failed(save.reason)
            PackedSave.Nothing -> {
                Logger.info(TAG, "[SaveSync] SNAPSHOT gameId=${ctx.game.id} | no save for the game at ${local.path}, nothing pushed")
                return SnapshotSyncResult.UpToDate
            }
        }
        val source = PushSource(emulatorId, local.path, packed.pending, packed.cacheId, isSaveOnDisk = true)
        return try {
            push(ctx, packed.unit, source, expectedCurrentId, isHardcore, approveHardcoreDowngrade, parentSnapshotId)
        } finally {
            packed.unit.bytes.release()
        }
    }

    /**
     * What this device has for [file] that its last synced snapshot may not: a changed save, unless
     * [ownsSave] says the one here is another version's, and every live state. Works without a
     * connection. Null when there is nothing to hold.
     */
    suspend fun collectHeld(
        file: VersionFile,
        emulatorId: String,
        channelName: String?,
        isHardcore: Boolean,
        ownsSave: Boolean = true
    ): HeldSnapshot? = withContext(Dispatchers.IO) {
        val game = file.game
        val rommId = game.rommId ?: return@withContext null
        val owner = syncPreferencesRepository.getRommUserId() ?: SigilSyncStateEntity.NO_OWNER
        val stored = channelDao.getForEveryFile(owner, game.id, SnapshotChannels.labelOf(channelName)).ofVersion(file)
        if (stored == null && !apiClient.get().getCapabilities().supportsSnapshots) return@withContext null
        val isSaveItsOwn = ownsSave && !sigilSaveHandler.isOnAnotherCard(file.version, emulatorId)
        val local = if (isSaveItsOwn) localSave(file, emulatorId) else LocalSave.None
        val synced = stored?.heldSaveHash?.let { SaveHashes(it, stored.heldSaveIdentityHash ?: it) }
        val isSaveSynced = synced != null && local.hashes?.sameSaveAs(synced) == true
        val packed = if (isSaveSynced) PackedSave.Nothing else packLocal(file, local, emulatorId, channelName, isHardcore)
        if (packed is PackedSave.Failed) {
            Logger.warn(TAG, "[SaveSync] SNAPSHOT gameId=${game.id} | the save is not held: ${packed.reason}")
        }
        val save = (packed as? PackedSave.Packed)?.unit
        val states = if (isHardcore) emptyList() else snapshotStates.live(file, emulatorId, null)?.parts.orEmpty()
        if (save == null && states.isEmpty()) return@withContext null
        HeldSnapshot(
            ownerUserId = owner,
            version = SaveVersionKeys.ofRecord(game.id, file.version.fileIdWhen(SaveVersionKeys.ofMainFile(game))),
            rommId = rommId,
            romPath = game.localPath,
            emulatorId = emulatorId,
            channelName = channelName,
            parentSnapshotId = stored?.heldSnapshotId,
            isParentByChoice = stored?.heldByChoice == true,
            isHardcore = isHardcore,
            save = save,
            states = states
        )
    }

    /**
     * Sends a [held] snapshot unless the server already has all of it. It goes on top of the
     * channel it was played on, or into a channel of its own when that one or this device has moved
     * on. True once the server has the save and every state.
     */
    suspend fun pushHeld(held: HeldSnapshot): Boolean = locked(held.version) {
        val ctx = loadHeld(held, held.channelName) ?: return@locked false
        if (ctx.ownerUserId != held.ownerUserId || ctx.game.rommId != held.rommId) return@locked false
        val parent = held.parentSnapshotId?.let { snapshotOf(ctx, it) }
        if (held.isIn(ctx.current) || held.isIn(parent)) {
            markReached(ctx, held.save?.contentHash)
            return@locked true
        }
        if (held.goesOnTop(ctx.current, parent, ctx.stored?.heldSnapshotId)) {
            when (val pushed = sendHeld(ctx, held, held.parentSnapshotId ?: ctx.current?.id)) {
                is SnapshotSyncResult.Pushed -> return@locked true
                is SnapshotSyncResult.Conflict, is SnapshotSyncResult.HardcoreDowngrade -> Unit
                else -> {
                    Logger.warn(TAG, "[SaveSync] SNAPSHOT gameId=${held.gameId} | held snapshot not sent: $pushed")
                    return@locked false
                }
            }
        }
        val label = SnapshotChannels.branchLabel(
            deviceName = "${Build.MANUFACTURER} ${Build.MODEL}",
            day = LocalDate.now(),
            taken = activeSaveRepository.registeredChannels(ctx.version) + ctx.ownChannelLabels
        )
        val own = loadHeld(held, label) ?: return@locked false
        val pushed = sendHeld(own, held, held.parentSnapshotId)
        if (pushed !is SnapshotSyncResult.Pushed) {
            Logger.warn(TAG, "[SaveSync] SNAPSHOT gameId=${held.gameId} | held snapshot not sent to $label: $pushed")
            return@locked false
        }
        activeSaveRepository.registerChannel(ctx.version, label)
        if (held.save != null) {
            clearPushedDirtyFlags(ctx)
            markReached(ctx, held.save.contentHash)
        }
        true
    }

    private suspend fun sendHeld(ctx: ChannelView, held: HeldSnapshot, parentSnapshotId: Long?): SnapshotSyncResult {
        val save = held.save
        if (save != null && refusedAsTooLarge(ctx, save.contentHash)) return tooLarge(ctx)
        val states = held.states.map { part ->
            part.copy(serverHasIt = ctx.current?.let { part.hash in slotsOf(it, part.core).values } == true)
        }
        val pushed = send(
            ctx, save, PushSource(held.emulatorId), ctx.current?.id, held.isHardcore, false, parentSnapshotId, states
        )
        if (save != null) recordTooLarge(ctx, save, pushed)
        return pushed
    }

    private fun HeldSnapshot.isIn(snapshot: RomMSnapshot?): Boolean {
        if (snapshot == null) return false
        val hasSave = save == null || isSaveOf(snapshot)
        return hasSave && states.all { slotsOf(snapshot, it.core)[it.slot] == it.hash }
    }

    private fun HeldSnapshot.isSaveOf(snapshot: RomMSnapshot): Boolean {
        val mine = save?.let { SaveHashes(it.contentHash, it.identityHash) } ?: return false
        return snapshot.save?.hashes()?.sameSaveAs(mine) == true
    }

    private fun HeldSnapshot.goesOnTop(current: RomMSnapshot?, parent: RomMSnapshot?, deviceHolds: Long?): Boolean {
        val isDeviceWhereItWas = deviceHolds == parentSnapshotId
        if (isDeviceWhereItWas && (current == null || current.id == parentSnapshotId || isParentByChoice)) return true
        if (current == null || !isSaveOf(current)) return false
        return states.groupBy { it.core }.all { (core, parts) ->
            val mine = parts.associate { it.slot to it.hash }
            val before = parent?.let { slotsOf(it, core) }.orEmpty()
            slotsOf(current, core).all { (slot, hash) -> mine[slot] == hash || before[slot] == hash }
        }
    }

    private sealed interface PackedSave {
        class Packed(val unit: SnapshotUnit, val cacheId: Long? = null, val pending: SigilPendingState? = null) : PackedSave
        data object Nothing : PackedSave
        class Failed(val reason: String) : PackedSave
    }

    private suspend fun packLocal(
        file: VersionFile,
        local: LocalSave,
        emulatorId: String,
        channelName: String?,
        isHardcore: Boolean
    ): PackedSave = when (local) {
        is LocalSave.Sigil -> packSigil(file, local, emulatorId)
        is LocalSave.Native -> packNative(file.version, emulatorId, channelName, local.savePath, isHardcore)
        is LocalSave.Unreadable -> PackedSave.Failed(local.reason)
        LocalSave.None -> PackedSave.Nothing
    }

    private suspend fun packSigil(file: VersionFile, local: LocalSave.Sigil, emulatorId: String): PackedSave {
        val found = when (val collected = sigilSaveHandler.collect(file.version, emulatorId)) {
            is SigilCollect.Found -> collected
            is SigilCollect.Unreadable -> return PackedSave.Failed(collected.reason)
            else -> return PackedSave.Failed("the save left ${local.path} before it was pushed")
        }
        val bytes = found.bytes ?: return PackedSave.Failed("the save at ${local.path} was not collected")
        val name = SigilSaveHandler.pushName(file.game.platformSlug, found)
        val unit = SnapshotUnit(bytes, name, found.contentHash, found.identityHash, found.shape, SaveCacheEntity.FORMAT_NEUTRAL)
        return PackedSave.Packed(unit, pending = found.pending)
    }

    private suspend fun packNative(
        version: SaveVersion,
        emulatorId: String,
        channelName: String?,
        savePath: String,
        isHardcore: Boolean
    ): PackedSave {
        val cache = saveCacheManager.get()
        val failed = PackedSave.Failed("could not pack the save at $savePath")
        val cacheId = when (val cached = cache.cacheCurrentSave(version, emulatorId, savePath, channelName, isHardcore = isHardcore)) {
            is SaveCacheManager.CacheResult.Created -> cached.cacheId
            is SaveCacheManager.CacheResult.Duplicate -> cached.cacheId
            SaveCacheManager.CacheResult.Absent -> return PackedSave.Nothing
            SaveCacheManager.CacheResult.Failed -> return failed
        }
        val entity = cache.getCacheById(cacheId) ?: return failed
        val unit = unitFromCache(cache.getCacheFile(entity), SaveCacheEntity.FORMAT_NATIVE) ?: return failed
        return PackedSave.Packed(unit, cacheId)
    }

    suspend fun unitFromHistory(row: SaveCacheEntity): SnapshotUnit? = withContext(Dispatchers.IO) {
        unitFromCache(saveCacheManager.get().getCacheFile(row), row.saveFormat ?: SaveCacheEntity.FORMAT_NATIVE)
    }

    private fun unitFromCache(file: File, format: String): SnapshotUnit? {
        if (!file.isFile || file.length() == 0L) return null
        if (!saveArchiver.hasHardcoreTrailer(file)) {
            val hash = saveArchiver.calculateContentHash(file)
            return SnapshotUnit(SaveBytes.Stored(file), file.name, hash, hash, SigilSaveHandler.unitShape(file), format)
        }
        val data = saveArchiver.readBytesWithoutTrailer(file)?.takeIf { it.isNotEmpty() } ?: return null
        val stripped = File(context.cacheDir, "snapshot_unit_${System.nanoTime()}").apply { writeBytes(data) }
        val hash = saveArchiver.calculateContentHash(stripped)
        val shape = SigilSaveHandler.unitShape(stripped)
        return SnapshotUnit(SaveBytes.Temporary(stripped), file.name, hash, hash, shape, format)
    }

    private suspend fun liveStates(ctx: ChannelView, emulatorId: String): SnapshotStates.Live? =
        snapshotStates.live(ctx.source, emulatorId, ctx.current)

    /**
     * After a core change, replaces the version's live states with the ones the running core has in
     * the snapshot this device holds and in this device's cache.
     */
    suspend fun swapStatesToRunningCore(version: SaveVersion, emulatorId: String, channelName: String?) = locked(version) {
        val file = versionFiles.resolve(version) ?: return@locked
        if (!snapshotStates.hasOtherCores(file, emulatorId)) return@locked
        val held = load(version, channelName)?.let { ctx ->
            (ctx.stored?.heldSnapshotId ?: ctx.current?.id)?.let { snapshotOf(ctx, it) }
                ?.let { SnapshotStates.Held(ctx.api, it, chose = ctx.stored?.heldByChoice == true) }
        }
        snapshotStates.swapToRunningCore(file, emulatorId, channelName, held)
    }

    private class PushSource(
        val emulatorId: String,
        val localSavePath: String? = null,
        val sigilState: SigilPendingState? = null,
        val cacheId: Long? = null,
        val isSaveOnDisk: Boolean = false
    )

    private suspend fun push(
        ctx: ChannelView,
        unit: SnapshotUnit?,
        source: PushSource,
        expectedCurrentId: Long?,
        isHardcore: Boolean,
        approveHardcoreDowngrade: Boolean,
        parentSnapshotId: Long? = null,
        live: SnapshotStates.Live? = null
    ): SnapshotSyncResult {
        if (unit != null && refusedAsTooLarge(ctx, unit.contentHash)) return tooLarge(ctx)
        val states = if (isHardcore) emptyList() else (live ?: liveStates(ctx, source.emulatorId))?.parts.orEmpty()
        val full = send(ctx, unit, source, expectedCurrentId, isHardcore, approveHardcoreDowngrade, parentSnapshotId, states)
        val pushed = if (full is SnapshotSyncResult.Failed && unit != null && states.isNotEmpty()) {
            Logger.warn(TAG, "[SaveSync] SNAPSHOT gameId=${ctx.game.id} | push with ${states.size} states failed, sending the save alone | ${full.reason}")
            send(ctx, unit, source, expectedCurrentId, isHardcore, approveHardcoreDowngrade, parentSnapshotId, emptyList())
        } else {
            full
        }
        if (unit != null) {
            recordPushStatus(ctx, source, pushed)
            recordTooLarge(ctx, unit, pushed)
        }
        return pushed
    }

    private suspend fun refusedAsTooLarge(ctx: ChannelView, contentHash: String): Boolean =
        listOf(ctx.storedAs, ctx.version).any { syncPreferencesRepository.tooLargeSaveHash(it) == contentHash }

    private suspend fun forgetTooLarge(ctx: ChannelView) =
        listOf(ctx.storedAs, ctx.version).distinct().forEach { syncPreferencesRepository.setTooLargeSaveHash(it, null) }

    private fun screenshotFor(ctx: ChannelView): File? =
        saveScreenshots.recentFor(ctx.storedAs)
            ?: ctx.version.takeIf { ctx.game.mainRomFileId == SaveVersionKeys.MAIN_FILE }?.let { saveScreenshots.recentFor(it) }

    private fun tooLarge(ctx: ChannelView): SnapshotSyncResult.Failed {
        Logger.info(TAG, "[SaveSync] SNAPSHOT gameId=${ctx.game.id} | the server refused this save as too large, not sent again until it changes")
        return SnapshotSyncResult.Failed(TOO_LARGE_REASON, SnapshotFailure.TOO_LARGE)
    }

    private suspend fun recordTooLarge(ctx: ChannelView, unit: SnapshotUnit, pushed: SnapshotSyncResult) {
        when {
            pushed is SnapshotSyncResult.Failed && pushed.failure == SnapshotFailure.TOO_LARGE -> {
                syncPreferencesRepository.setTooLargeSaveHash(ctx.storedAs, unit.contentHash)
                Logger.warn(TAG, "[SaveSync] SNAPSHOT gameId=${ctx.game.id} | the server refused a save of ${unit.bytes.size} bytes as too large")
                notificationManager.show(
                    title = NotificationText.Res(noticeCopy.saveTooLargeTitle, listOf(ctx.game.title)),
                    subtitle = NotificationText.Res(noticeCopy.saveTooLargeSubtitle),
                    type = NotificationType.WARNING,
                    duration = NotificationDuration.LONG,
                    key = "save-too-large-${ctx.game.id}"
                )
            }
            pushed is SnapshotSyncResult.Pushed -> forgetTooLarge(ctx)
        }
    }

    private suspend fun recordPushStatus(ctx: ChannelView, source: PushSource, pushed: SnapshotSyncResult) {
        when {
            pushed !is SnapshotSyncResult.Pushed -> markUploadPending(ctx, source.emulatorId)
            source.isSaveOnDisk -> {
                markInStep(ctx, source.emulatorId, Instant.now())
                sigilSaveHandler.rememberCard(ctx.version, source.emulatorId)
            }
            isNewestCached(ctx, source.cacheId) -> markInStep(ctx, source.emulatorId)
        }
    }

    private suspend fun isNewestCached(ctx: ChannelView, cacheId: Long?): Boolean =
        cacheId != null && cacheId == saveCacheDao.getNewestIdInChannelForOwner(
            ctx.version.gameId, ctx.version.romFileId, cacheOwnerOf(ctx), SnapshotChannels.argosyChannelOf(ctx.label)
        )

    private fun syncKeyOf(ctx: ChannelView): String =
        SaveSyncApiClient.syncKeyOf(SnapshotChannels.argosyChannelOf(ctx.label))

    private suspend fun markInStep(ctx: ChannelView, emulatorId: String, syncedAt: Instant? = null) =
        saveSyncDao.markInStep(ctx.version.gameId, ctx.version.romFileId, emulatorId, syncKeyOf(ctx), cacheOwnerOf(ctx), syncedAt)

    private suspend fun markUploadPending(ctx: ChannelView, emulatorId: String) =
        saveSyncDao.markUploadPending(ctx.version.gameId, ctx.version.romFileId, emulatorId, syncKeyOf(ctx), cacheOwnerOf(ctx))

    private suspend fun send(
        ctx: ChannelView,
        unit: SnapshotUnit?,
        source: PushSource,
        expectedCurrentId: Long?,
        isHardcore: Boolean,
        approveHardcoreDowngrade: Boolean,
        parentSnapshotId: Long?,
        states: List<StatePart>
    ): SnapshotSyncResult {
        val manifest = JSONObject().apply {
            if (states.isNotEmpty()) {
                val parent = (parentSnapshotId ?: expectedCurrentId)
                    ?.takeIf { states.any { StateBanks.hasOwnServerName(it.core) } }
                    ?.let { snapshotOf(ctx, it) }
                put("states", JSONObject(StateBanks.manifestOf(states, parent)))
            }
            put("rom_file_id", ctx.file.id)
            put("channel_id", ctx.channelId)
            if (ctx.isNewChannel) put("label", ctx.label)
            put("expected_current_id", expectedCurrentId ?: JSONObject.NULL)
            parentSnapshotId?.let { put("parent_snapshot_id", it) }
            if (unit != null) {
                put("save", JSONObject().apply {
                    put("hash", unit.contentHash)
                    put("shape", unit.shape)
                    put("format", unit.format)
                })
            }
            put("is_hardcore", isHardcore)
            if (approveHardcoreDowngrade) put("approve_hardcore_downgrade", true)
        }
        emulatorStamper.stampFor(ctx.game, source.emulatorId).writeTo(manifest)
        val screenshot = if (unit == null) null else screenshotFor(ctx)
        val saveServerHasIt = unit != null && ctx.current?.save?.contentHash == unit.contentHash
        val named = states.map { it.copy(core = StateBanks.serverCoreOf(it.core)) }
        return when (val outcome = pusher.push(ctx.api, ctx.deviceId, manifest, unit, screenshot, named, saveServerHasIt)) {
            is PushOutcome.Written -> {
                (screenshot ?: states.firstNotNullOfOrNull { it.screenshot })
                    ?.let { saveScreenshots.keepForSnapshot(outcome.snapshot.id, it) }
                screenshot?.delete()
                val save = unit?.let { SaveHashes(it.contentHash, it.identityHash) }
                    ?: held(ctx)?.takeIf { it.id == parentSnapshotId }?.save
                    ?: outcome.snapshot.save?.hashes()
                record(ctx, outcome.snapshot.id, outcome.snapshot.digest, save)
                if (unit != null) {
                    clearPushedDirtyFlags(ctx)
                    markReached(ctx, unit.contentHash, source.cacheId)
                }
                source.cacheId?.takeIf { source.isSaveOnDisk }?.let { activeSaveRepository.activateCache(ctx.version, it) }
                source.sigilState?.let { sigilSaveHandler.commit(it) }
                Logger.info(TAG, "[SaveSync] SNAPSHOT gameId=${ctx.game.id} | pushed #${outcome.snapshot.id} (${unit?.format ?: "no save"}, states=${states.map { it.slot }}) on ${ctx.label}/${ctx.channelId} expecting $expectedCurrentId")
                SnapshotSyncResult.Pushed(outcome.snapshot.id)
            }
            PushOutcome.HardcoreDowngrade -> SnapshotSyncResult.HardcoreDowngrade(expectedCurrentId)
            is PushOutcome.Conflict -> {
                Logger.info(TAG, "[SaveSync] SNAPSHOT gameId=${ctx.game.id} | push refused, current=${outcome.currentId}")
                SnapshotSyncResult.Conflict(null, outcome.currentId, source.localSavePath)
            }
            is PushOutcome.Failed -> SnapshotSyncResult.Failed(outcome.reason, outcome.failure)
        }
    }

    private suspend fun commitSigilState(local: LocalSave) {
        local.pending?.let { sigilSaveHandler.commit(it) }
    }

    private suspend fun adopt(ctx: ChannelView, current: RomMSnapshot): SnapshotSyncResult {
        record(ctx, current.id, current.digest, current.save?.hashes())
        report(ctx, current.id)
        return SnapshotSyncResult.Applied(current.id)
    }

    private class Incoming(
        val snapshot: RomMSnapshot,
        val states: SnapshotStates.Stage.Ready?,
        val emulatorId: String,
        val channelName: String?,
        val byChoice: Boolean,
        val moveChannel: (suspend (String?) -> Boolean)?
    )

    private suspend fun apply(
        ctx: ChannelView,
        snapshotId: Long,
        emulatorId: String,
        channelName: String?,
        byChoice: Boolean = false,
        moveChannel: (suspend (String?) -> Boolean)? = null
    ): SnapshotSyncResult {
        val snapshot = runCatchingCancellable { ctx.api.getSnapshot(snapshotId, ctx.deviceId, hold = true) }
            .getOrNull()?.takeIf { it.isSuccessful }?.body()
            ?: return SnapshotSyncResult.Failed("could not read snapshot #$snapshotId", SnapshotFailure.NOT_PLACED)
        val staged = when (val stage = snapshotStates.stage(ctx.api, ctx.source, snapshot, emulatorId)) {
            SnapshotStates.Stage.None -> null
            is SnapshotStates.Stage.Failed -> return notApplied(ctx, stage.reason)
            is SnapshotStates.Stage.Ready -> stage
        }
        return try {
            withContext(NonCancellable) {
                applyWholeOrNotAtAll(ctx, Incoming(snapshot, staged, emulatorId, channelName, byChoice, moveChannel))
            }
        } finally {
            staged?.let { snapshotStates.discard(it) }
        }
    }

    private suspend fun applyWholeOrNotAtAll(ctx: ChannelView, incoming: Incoming): SnapshotSyncResult {
        val before = deviceSaves.checkpoint(ctx.version, ctx.source, incoming.emulatorId, incoming.channelName)
            ?: return notApplied(ctx, "the save on this device could not be kept, nothing was applied")
        val failure = try {
            place(ctx, incoming)
        } catch (e: Exception) {
            Logger.error(TAG, "[SaveSync] SNAPSHOT gameId=${ctx.game.id} | applying #${incoming.snapshot.id} threw", e)
            e.message ?: "applying #${incoming.snapshot.id} failed"
        }
        if (failure == null) {
            Logger.info(TAG, "[SaveSync] SNAPSHOT gameId=${ctx.game.id} | applied #${incoming.snapshot.id} from ${ctx.label}/${ctx.channelId}")
            return SnapshotSyncResult.Applied(incoming.snapshot.id)
        }
        undo(ctx, incoming, before)
        return notApplied(ctx, failure)
    }

    private suspend fun undo(ctx: ChannelView, incoming: Incoming, before: DeviceSaves.Checkpoint) {
        val steps = listOf<suspend () -> Boolean>(
            { incoming.states?.let { snapshotStates.undo(it) } ?: true },
            { incoming.moveChannel?.invoke(before.active.channelName) ?: true },
            { deviceSaves.goBack(before) }
        )
        val isBack = steps.map { step -> runCatching { step() }.onFailure { Logger.error(TAG, "undo step failed", it) }.getOrDefault(false) }
        Logger.warn(TAG, "[SaveSync] SNAPSHOT gameId=${ctx.game.id} | #${incoming.snapshot.id} was not applied, states, channel and save back=$isBack")
    }

    private suspend fun notApplied(ctx: ChannelView, reason: String): SnapshotSyncResult.Failed {
        ctx.stored?.heldSnapshotId?.let { report(ctx, it) }
        return SnapshotSyncResult.Failed(reason, SnapshotFailure.NOT_PLACED)
    }

    private suspend fun place(ctx: ChannelView, incoming: Incoming): String? {
        val snapshot = incoming.snapshot
        val save = snapshot.save
        if (save != null) {
            val placed = saveDownloader.get().downloadSave(
                version = ctx.version,
                emulatorId = incoming.emulatorId,
                channelName = incoming.channelName,
                knownServerSaveId = save.id,
                fromSnapshot = true
            )
            when (placed) {
                is SaveSyncResult.Success -> Unit
                is SaveSyncResult.Error -> return placed.message
                else -> return "save ${save.id} was not placed: ${placed::class.simpleName}"
            }
        }
        incoming.states?.let { states ->
            if (!snapshotStates.commit(states)) return "the states of snapshot #${snapshot.id} could not be moved into place"
            Logger.info(TAG, "[SaveSync] SNAPSHOT gameId=${ctx.game.id} | bank of #${snapshot.id}: ${states.summary}")
        }
        if (incoming.moveChannel?.invoke(incoming.channelName) == false) return "this device could not be moved to ${ctx.label}"
        val isActive = save == null || activatePlacedSave(ctx, save)
        if (!isActive && incoming.moveChannel != null) return "save ${save?.id} could not be made the active one"
        incoming.states?.let { snapshotStates.settle(it) }
        val placedHashes = save?.hashes()?.let { asPlacedHere(ctx, incoming.emulatorId, it) }
        record(ctx, snapshot.id, snapshot.digest, placedHashes, incoming.byChoice)
        if (save != null) sigilSaveHandler.rememberCard(ctx.version, incoming.emulatorId)
        return null
    }

    private suspend fun asPlacedHere(ctx: ChannelView, emulatorId: String, server: SaveHashes): SaveHashes =
        localSave(ctx.source, emulatorId).hashes?.let { server.copy(identityHash = it.identityHash) } ?: server

    private suspend fun activatePlacedSave(ctx: ChannelView, save: RomMSnapshotSave): Boolean {
        val rows = saveCacheDao.getByGameAndOwner(ctx.version.gameId, ctx.version.romFileId, syncPreferencesRepository.getRommUserId())
        val row = rows.firstOrNull { it.rommSaveId == save.id }
            ?: rows.firstOrNull {
                !it.isRollback && save.contentHash != null && it.contentHash == save.contentHash &&
                    SnapshotChannels.labelOf(it.channelName).equals(ctx.label, ignoreCase = true)
            }
        if (row == null) {
            Logger.warn(TAG, "[SaveSync] SNAPSHOT gameId=${ctx.game.id} | no cache row holds save ${save.id} to make active")
            return false
        }
        val activated = activeSaveRepository.activateCache(ctx.version, row.id)
        Logger.info(TAG, "[SaveSync] SNAPSHOT gameId=${ctx.game.id} | active cache id=${row.id} for save ${save.id} (ok=$activated)")
        return activated
    }

    private fun RomMSnapshotSave.hashes(): SaveHashes? = contentHash?.let { content ->
        SaveHashes(content, identityHash.takeUnless { format == SaveCacheEntity.FORMAT_NATIVE } ?: content)
    }

    private suspend fun record(ctx: ChannelView, snapshotId: Long, digest: String, save: SaveHashes?, byChoice: Boolean = false) {
        channelDao.upsert(
            SnapshotChannelEntity(
                ownerUserId = ctx.ownerUserId,
                gameId = ctx.game.id,
                label = ctx.label,
                channelId = ctx.channelId,
                romFileId = ctx.file.id,
                heldSnapshotId = snapshotId,
                heldDigest = digest,
                heldSaveHash = save?.contentHash,
                heldSaveIdentityHash = save?.identityHash,
                heldByChoice = byChoice,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    private fun cacheOwnerOf(ctx: ChannelView): Long? = ctx.ownerUserId.takeUnless { it == SigilSyncStateEntity.NO_OWNER }

    private fun cacheChannelsOf(ctx: ChannelView): List<String?> =
        if (SnapshotChannels.isDefaultLabel(ctx.label)) listOf(null, SaveSyncApiClient.AUTOSAVE_SLOT_NAME) else listOf(ctx.label)

    private suspend fun clearPushedDirtyFlags(ctx: ChannelView) {
        val owner = cacheOwnerOf(ctx)
        cacheChannelsOf(ctx).forEach { channel ->
            if (channel == null) {
                saveCacheDao.clearDirtyFlagForNoChannel(ctx.version.gameId, ctx.version.romFileId, owner)
            } else {
                saveCacheDao.clearDirtyFlagForChannel(ctx.version.gameId, ctx.version.romFileId, owner, channel, NO_CACHE_ID)
            }
        }
    }

    private suspend fun markReached(ctx: ChannelView, contentHash: String?, cacheId: Long? = null) {
        val owner = cacheOwnerOf(ctx)
        val matching = contentHash?.let { hash ->
            val (gameId, romFileId) = ctx.version
            cacheChannelsOf(ctx).flatMap { saveCacheDao.getAllByGameChannelAndHash(gameId, romFileId, owner, it, hash) }.map { it.id }
        }.orEmpty()
        val now = Instant.now()
        (matching + listOfNotNull(cacheId)).distinct().forEach { saveCacheDao.markSynced(it, now) }
    }

    private suspend fun report(ctx: ChannelView, snapshotId: Long) {
        val failure = runCatchingCancellable { ctx.api.getSnapshot(snapshotId, ctx.deviceId, hold = true) }.fold(
            onSuccess = { response -> "HTTP ${response.code()}".takeUnless { response.isSuccessful } },
            onFailure = { it.message }
        ) ?: return
        Logger.warn(TAG, "[SaveSync] SNAPSHOT gameId=${ctx.game.id} | report of #$snapshotId failed: $failure")
    }

    companion object {
        private const val TAG = "SnapshotSyncEngine"
        private const val NO_CACHE_ID = -1L
        private const val TOO_LARGE_REASON = "the server refused this save as too large"
        private const val NO_SAVE_ON_DISK_REASON = "no save on disk to push"
    }
}
