package com.nendo.argosy.data.sync.snapshot

import android.content.Context
import com.nendo.argosy.core.notification.NotificationDuration
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.core.notification.NotificationType
import com.nendo.argosy.data.emulator.ArchiveRomNaming
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.EmulatorResolver
import com.nendo.argosy.libretro.LibretroStateFormat
import com.nendo.argosy.libretro.LibretroStateSlots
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
import com.nendo.argosy.data.remote.romm.RomMSnapshotState
import com.nendo.argosy.data.repository.SaveCacheManager
import com.nendo.argosy.data.repository.SaveDownloader
import com.nendo.argosy.data.repository.SaveSyncApiClient
import com.nendo.argosy.data.repository.SaveSyncResult
import com.nendo.argosy.data.sync.SaveArchiver
import com.nendo.argosy.data.sync.SaveBytes
import com.nendo.argosy.data.sync.platform.SigilCollect
import com.nendo.argosy.data.sync.platform.SigilPendingState
import com.nendo.argosy.data.sync.platform.SigilSaveHandler
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.runCatchingCancellable
import com.squareup.moshi.Moshi
import dagger.Lazy
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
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
    private val emulatorResolver: EmulatorResolver,
    private val saveArchiver: SaveArchiver,
    private val syncPreferencesRepository: SyncPreferencesRepository,
    private val pusher: SnapshotPusher,
    private val fileResolver: SnapshotFileResolver,
    private val saveScreenshots: com.nendo.argosy.hardware.SaveScreenshotCapture,
    private val builtinCoreResolver: com.nendo.argosy.data.emulator.BuiltinCoreResolver,
    private val statePaths: com.nendo.argosy.data.emulator.LibretroStatePathResolver,
    private val emulatorStamper: SnapshotEmulatorStamper,
    private val activeSaveRepository: com.nendo.argosy.data.repository.ActiveSaveRepository,
    private val notificationManager: NotificationManager,
    private val noticeCopy: SnapshotNoticeCopy
) {
    private val locks = ConcurrentHashMap<Long, Mutex>()

    private class ChannelView(
        val api: RomMApi,
        val deviceId: String,
        val ownerUserId: Long,
        val game: GameEntity,
        val file: RomMRomFile,
        val label: String,
        val stored: SnapshotChannelEntity?,
        val current: RomMSnapshot?,
        val channelId: String,
        val isNewChannel: Boolean,
        val ownChannelLabels: List<String>
    )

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

    suspend fun isEligible(gameId: Long): Boolean =
        apiClient.get().getCapabilities().supportsSnapshots && gameDao.getById(gameId)?.rommId != null

    /**
     * Brings the channel and this device in step. [pushesStates] false leaves changed states for a
     * later sync, so a launch never waits on uploading them. [placesServerSave] false never writes
     * the server's save to this device: a save missing from disk fails, and an unchanged save
     * behind a newer current is up to date until the next sync that may place it.
     */
    suspend fun sync(
        gameId: Long,
        emulatorId: String,
        channelName: String?,
        isHardcore: Boolean = false,
        pushesStates: Boolean = true,
        placesServerSave: Boolean = true
    ): SnapshotSyncResult =
        locked(gameId) {
            val ctx = load(gameId, channelName) ?: return@locked notReady(gameId)
            val local = localSave(ctx.game, emulatorId)
            if (local is LocalSave.Unreadable) {
                if (pushesStates) pushStatesAlone(ctx, emulatorId, isHardcore, local.reason)
                return@locked SnapshotSyncResult.Failed(local.reason)
            }
            if (!placesServerSave && local is LocalSave.None) {
                Logger.warn(TAG, "[SaveSync] SNAPSHOT gameId=$gameId | no save on disk to push for $emulatorId, nothing placed")
                if (pushesStates) pushStatesAlone(ctx, emulatorId, isHardcore, NO_SAVE_ON_DISK_REASON)
                return@locked SnapshotSyncResult.Failed(NO_SAVE_ON_DISK_REASON)
            }
            syncWithoutSave(ctx, local, emulatorId, channelName, isHardcore, pushesStates)?.let { return@locked it }
            val action = SnapshotDecision.decide(held(ctx), currentPoint(ctx.current), local.hashes)
            Logger.info(TAG, "[SaveSync] SNAPSHOT gameId=$gameId channel=${ctx.label}/${ctx.channelId} held=${ctx.stored?.heldSnapshotId} current=${ctx.current?.id} | $action")
            when (action) {
                SnapshotAction.Nothing -> {
                    if (local is LocalSave.None && ctx.current == null && held(ctx) == null) {
                        return@locked SnapshotSyncResult.Empty
                    }
                    commitSigilState(local)
                    markReached(ctx, local.hashes?.contentHash)
                    if (local.hashes != null) markInStep(ctx, emulatorId)
                    val pushed = if (pushesStates) pushChangedStates(ctx, emulatorId, isHardcore) else null
                    pushed ?: SnapshotSyncResult.UpToDate
                }
                is SnapshotAction.Push -> if (
                    held(ctx) == null && ctx.current == null && isUnchangedServerPlacement(ctx.game, emulatorId, channelName)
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
        gameId: Long,
        emulatorId: String,
        channelName: String?,
        isHardcore: Boolean = false
    ): SnapshotSyncResult = locked(gameId) {
        val ctx = load(gameId, channelName) ?: return@locked notReady(gameId)
        val local = localSave(ctx.game, emulatorId)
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
        val changedByHand = live.slots - AUTO_SLOT != heldSlots - AUTO_SLOT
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

    private fun slotsOf(snapshot: RomMSnapshot, core: String): Map<String, String> =
        snapshot.states[core].orEmpty().mapNotNull { (slot, state) -> state.contentHash?.let { slot to it } }.toMap()

    /**
     * Resolves a conflict for the local save: pushed on top of the channel's current, which
     * rewrites no history.
     */
    suspend fun keepLocal(
        gameId: Long,
        emulatorId: String,
        channelName: String?,
        isHardcore: Boolean = false,
        approveHardcoreDowngrade: Boolean = false
    ): SnapshotSyncResult = locked(gameId) {
        val ctx = load(gameId, channelName) ?: return@locked notReady(gameId)
        val local = localSave(ctx.game, emulatorId)
        pushLocal(ctx, local, emulatorId, channelName, ctx.current?.id, isHardcore, approveHardcoreDowngrade, ctx.stored?.heldSnapshotId)
    }

    /**
     * Pushes the local save as the first snapshot of a new channel named for this device and day,
     * forked from the snapshot this device held on [sourceChannel]. The source channel is left as
     * the server has it.
     */
    suspend fun branch(
        gameId: Long,
        emulatorId: String,
        sourceChannel: String?,
        isHardcore: Boolean = false
    ): SnapshotSyncResult =
        locked(gameId) {
            val source = load(gameId, sourceChannel) ?: return@locked notReady(gameId)
            val label = SnapshotChannels.branchLabel(
                deviceName = "${Build.MANUFACTURER} ${Build.MODEL}",
                day = LocalDate.now(),
                taken = activeSaveRepository.registeredChannels(gameId) + source.ownChannelLabels
            )
            val ctx = load(gameId, label) ?: return@locked notReady(gameId)
            val local = localSave(ctx.game, emulatorId)
            val parent = source.stored?.heldSnapshotId ?: source.current?.id
            when (val pushed = pushLocal(ctx, local, emulatorId, label, null, isHardcore, false, parent)) {
                is SnapshotSyncResult.Pushed -> {
                    markInStep(source, emulatorId)
                    SnapshotSyncResult.Branched(pushed.snapshotId, label)
                }
                else -> pushed
            }
        }

    suspend fun revert(gameId: Long, emulatorId: String, channelName: String?): SnapshotSyncResult = locked(gameId) {
        val ctx = load(gameId, channelName) ?: return@locked notReady(gameId)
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
        gameId: Long,
        emulatorId: String,
        channelName: String?,
        cacheFile: File,
        onTopOfCurrent: Boolean,
        cacheId: Long?,
        isHardcore: Boolean = false,
        approveHardcoreDowngrade: Boolean = false
    ): SnapshotSyncResult = locked(gameId) {
        val ctx = load(gameId, channelName) ?: return@locked notReady(gameId)
        val format = cacheId?.let { saveCacheDao.getById(it) }?.saveFormat ?: SaveCacheEntity.FORMAT_NATIVE
        val unit = unitFromCache(cacheFile, format) ?: return@locked SnapshotSyncResult.Failed("cached save ${cacheFile.name} is empty")
        try {
            val unitHashes = SaveHashes(unit.contentHash, unit.identityHash)
            val onServer = listOfNotNull(held(ctx)?.save, currentPoint(ctx.current)?.save)
            if (onServer.any { unitHashes.sameSaveAs(it) }) {
                Logger.info(TAG, "[SaveSync] SNAPSHOT gameId=$gameId | cached save ${cacheFile.name} is already on the server, not pushed")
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

    suspend fun keepServer(gameId: Long, emulatorId: String, channelName: String?): SnapshotSyncResult = locked(gameId) {
        val ctx = load(gameId, channelName) ?: return@locked notReady(gameId)
        val current = ctx.current ?: return@locked SnapshotSyncResult.Empty
        apply(ctx, current.id, emulatorId, channelName)
    }

    /**
     * Places [snapshotId] on this device without changing the channel on the server. The device
     * keeps it until it is played on, and the next push names it as the parent.
     */
    suspend fun restoreLocally(
        gameId: Long,
        emulatorId: String,
        channelName: String?,
        snapshotId: Long
    ): SnapshotSyncResult = locked(gameId) {
        val ctx = load(gameId, channelName) ?: return@locked notReady(gameId)
        apply(ctx, snapshotId, emulatorId, channelName, byChoice = snapshotId != ctx.current?.id)
    }

    private suspend fun <T> locked(gameId: Long, block: suspend () -> T): T = withContext(Dispatchers.IO) {
        locks.computeIfAbsent(gameId) { Mutex() }.withLock { block() }
    }

    private suspend fun notReady(gameId: Long): SnapshotSyncResult =
        if (!isEligible(gameId)) SnapshotSyncResult.NotEligible else SnapshotSyncResult.NoConnection

    private suspend fun load(gameId: Long, channelName: String?, romPath: String? = null): ChannelView? {
        if (!isEligible(gameId)) return null
        val client = apiClient.get()
        val api = client.getApi() ?: return null
        val deviceId = client.getDeviceId() ?: return null
        val game = gameDao.getById(gameId)?.let { it.copy(localPath = romPath ?: it.localPath) } ?: return null
        val file = fileResolver.launchedFile(api, game) ?: run {
            Logger.warn(TAG, "[SaveSync] SNAPSHOT gameId=$gameId | the launched file has no RomM file record")
            return null
        }
        val label = SnapshotChannels.labelOf(channelName)
        val ownerUserId = syncPreferencesRepository.getRommUserId() ?: SigilSyncStateEntity.NO_OWNER
        val stored = channelDao.get(ownerUserId, gameId, label)?.takeIf { it.romFileId == file.id }
        val channels = runCatchingCancellable { api.listChannels(listOf(file.id)) }.getOrNull()
            ?.takeIf { it.isSuccessful }?.body() ?: return null
        val channel = channels.firstOrNull { it.id == stored?.channelId }
            ?: channels.filter { it.isOwn && it.label.equals(label, ignoreCase = true) }
                .maxByOrNull { it.current?.createdAt.orEmpty() }
        val channelId = channel?.id ?: UUID.randomUUID().toString()
        return ChannelView(
            api = api,
            deviceId = deviceId,
            ownerUserId = ownerUserId,
            game = game,
            file = file,
            label = label,
            stored = stored?.takeIf { it.channelId == channelId },
            current = channel?.current,
            channelId = channelId,
            isNewChannel = channel == null,
            ownChannelLabels = channels.filter { it.isOwn }.map { it.label }
        )
    }

    private suspend fun localSave(game: GameEntity, emulatorId: String): LocalSave =
        when (val collected = sigilSaveHandler.collectHashes(game.id, emulatorId)) {
            is SigilCollect.Found -> LocalSave.Sigil(collected)
            SigilCollect.Absent -> LocalSave.None
            is SigilCollect.Unreadable -> LocalSave.Unreadable(collected.reason)
            SigilCollect.NotRouted -> nativeSave(game, emulatorId)
        }

    private suspend fun discoverSavePath(game: GameEntity, emulatorId: String): String? {
        val client = apiClient.get()
        return client.discoverSavePath(
            emulatorId = emulatorId,
            gameTitle = game.title,
            platformSlug = game.platformSlug,
            romPath = game.localPath,
            cachedSaveId = game.saveId ?: game.titleId,
            coreName = client.resolveCoreForGame(game, emulatorId),
            emulatorPackage = emulatorResolver.getEmulatorPackageForGame(game.id, game.platformId, game.platformSlug),
            gameId = game.id
        )
    }

    private suspend fun isUnchangedServerPlacement(game: GameEntity, emulatorId: String, channelName: String?): Boolean {
        val savePath = discoverSavePath(game, emulatorId) ?: return false
        return saveCacheManager.get().isUnchangedServerPlacement(game.id, emulatorId, channelName, savePath)
    }

    private suspend fun nativeSave(game: GameEntity, emulatorId: String): LocalSave {
        val savePath = discoverSavePath(game, emulatorId) ?: return LocalSave.None
        val hash = saveCacheManager.get().calculateLocalSaveHash(savePath, game.id, emulatorId) ?: return LocalSave.None
        return LocalSave.Native(savePath, hash)
    }

    private fun held(ctx: ChannelView): SnapshotPoint? {
        val stored = ctx.stored ?: return null
        val id = stored.heldSnapshotId ?: return null
        val save = stored.heldSaveHash?.let { SaveHashes(it, stored.heldSaveIdentityHash ?: it) }
        return SnapshotPoint(id, save, stored.heldByChoice)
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
        val packed = when (val save = packLocal(ctx.game, local, emulatorId, channelName, isHardcore)) {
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
     * What this device has for the game that its last synced snapshot may not: a changed save, and
     * every live state. Works without a connection. Null when there is nothing to hold.
     */
    suspend fun collectHeld(
        game: GameEntity,
        emulatorId: String,
        channelName: String?,
        isHardcore: Boolean
    ): HeldSnapshot? = withContext(Dispatchers.IO) {
        val rommId = game.rommId ?: return@withContext null
        val owner = syncPreferencesRepository.getRommUserId() ?: SigilSyncStateEntity.NO_OWNER
        val stored = channelDao.get(owner, game.id, SnapshotChannels.labelOf(channelName))
        if (stored == null && !apiClient.get().getCapabilities().supportsSnapshots) return@withContext null
        val local = localSave(game, emulatorId)
        val synced = stored?.heldSaveHash?.let { SaveHashes(it, stored.heldSaveIdentityHash ?: it) }
        val isSaveSynced = synced != null && local.hashes?.sameSaveAs(synced) == true
        val packed = if (isSaveSynced) PackedSave.Nothing else packLocal(game, local, emulatorId, channelName, isHardcore)
        if (packed is PackedSave.Failed) {
            Logger.warn(TAG, "[SaveSync] SNAPSHOT gameId=${game.id} | the save is not held: ${packed.reason}")
        }
        val save = (packed as? PackedSave.Packed)?.unit
        val states = if (isHardcore) emptyList() else liveStates(game, emulatorId, null)?.parts.orEmpty()
        if (save == null && states.isEmpty()) return@withContext null
        HeldSnapshot(
            ownerUserId = owner,
            gameId = game.id,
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
    suspend fun pushHeld(held: HeldSnapshot): Boolean = locked(held.gameId) {
        val ctx = load(held.gameId, held.channelName, held.romPath) ?: return@locked false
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
            taken = activeSaveRepository.registeredChannels(held.gameId) + ctx.ownChannelLabels
        )
        val own = load(held.gameId, label, held.romPath) ?: return@locked false
        val pushed = sendHeld(own, held, held.parentSnapshotId)
        if (pushed !is SnapshotSyncResult.Pushed) {
            Logger.warn(TAG, "[SaveSync] SNAPSHOT gameId=${held.gameId} | held snapshot not sent to $label: $pushed")
            return@locked false
        }
        activeSaveRepository.registerChannel(held.gameId, label)
        clearPushedDirtyFlags(ctx)
        markReached(ctx, held.save?.contentHash)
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
        game: GameEntity,
        local: LocalSave,
        emulatorId: String,
        channelName: String?,
        isHardcore: Boolean
    ): PackedSave = when (local) {
        is LocalSave.Sigil -> packSigil(game, local, emulatorId)
        is LocalSave.Native -> packNative(game.id, emulatorId, channelName, local.savePath, isHardcore)
        is LocalSave.Unreadable -> PackedSave.Failed(local.reason)
        LocalSave.None -> PackedSave.Nothing
    }

    private suspend fun packSigil(game: GameEntity, local: LocalSave.Sigil, emulatorId: String): PackedSave {
        val found = when (val collected = sigilSaveHandler.collect(game.id, emulatorId)) {
            is SigilCollect.Found -> collected
            is SigilCollect.Unreadable -> return PackedSave.Failed(collected.reason)
            else -> return PackedSave.Failed("the save left ${local.path} before it was pushed")
        }
        val bytes = found.bytes ?: return PackedSave.Failed("the save at ${local.path} was not collected")
        val name = SigilSaveHandler.pushName(game.platformSlug, found)
        val unit = SnapshotUnit(bytes, name, found.contentHash, found.identityHash, found.shape, SaveCacheEntity.FORMAT_NEUTRAL)
        return PackedSave.Packed(unit, pending = found.pending)
    }

    private suspend fun packNative(
        gameId: Long,
        emulatorId: String,
        channelName: String?,
        savePath: String,
        isHardcore: Boolean
    ): PackedSave {
        val cache = saveCacheManager.get()
        val failed = PackedSave.Failed("could not pack the save at $savePath")
        val cacheId = when (val cached = cache.cacheCurrentSave(gameId, emulatorId, savePath, channelName, isHardcore = isHardcore)) {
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

    private class LiveStates(val core: String, val parts: List<StatePart>) {
        val slots: Map<String, String> = parts.associate { it.slot to it.hash }
    }

    private suspend fun liveStates(ctx: ChannelView, emulatorId: String): LiveStates? =
        liveStates(ctx.game, emulatorId, ctx.current)

    private suspend fun liveStates(game: GameEntity, emulatorId: String, current: RomMSnapshot?): LiveStates? {
        if (emulatorId != EmulatorRegistry.BUILTIN_ID) return null
        val romBaseName = liveBaseName(game) ?: return null
        val core = builtinCoreResolver.resolveCoreId(game.id, game.platformId, game.platformSlug)
            ?: return null
        val dir = statePaths.liveStateBaseDir(game.id)
        val onServer = current?.let { slotsOf(it, core) }.orEmpty().values.toSet()
        val parts = liveSlots(dir, romBaseName).toSortedMap().mapNotNull { (slot, file) ->
            val key = bankKey(slot) ?: return@mapNotNull null
            if (file.length() == 0L || !LibretroStateFormat.readableBy(core, file)) return@mapNotNull null
            val hash = saveArchiver.calculateContentHash(file)
            StatePart(
                core = core,
                slot = key,
                file = file,
                hash = hash,
                screenshot = File(dir, "${file.name}$STATE_SCREENSHOT_EXTENSION").takeIf { it.isFile },
                serverHasIt = hash in onServer
            )
        }
        return LiveStates(core, parts)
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
        live: LiveStates? = null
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
        syncPreferencesRepository.tooLargeSaveHash(ctx.game.id) == contentHash

    private fun tooLarge(ctx: ChannelView): SnapshotSyncResult.Failed {
        Logger.info(TAG, "[SaveSync] SNAPSHOT gameId=${ctx.game.id} | the server refused this save as too large, not sent again until it changes")
        return SnapshotSyncResult.Failed(TOO_LARGE_REASON, SnapshotFailure.TOO_LARGE)
    }

    private suspend fun recordTooLarge(ctx: ChannelView, unit: SnapshotUnit, pushed: SnapshotSyncResult) {
        when {
            pushed is SnapshotSyncResult.Failed && pushed.failure == SnapshotFailure.TOO_LARGE -> {
                syncPreferencesRepository.setTooLargeSaveHash(ctx.game.id, unit.contentHash)
                Logger.warn(TAG, "[SaveSync] SNAPSHOT gameId=${ctx.game.id} | the server refused a save of ${unit.bytes.size} bytes as too large")
                notificationManager.show(
                    title = NotificationText.Res(noticeCopy.saveTooLargeTitle, listOf(ctx.game.title)),
                    subtitle = NotificationText.Res(noticeCopy.saveTooLargeSubtitle),
                    type = NotificationType.WARNING,
                    duration = NotificationDuration.LONG,
                    key = "save-too-large-${ctx.game.id}"
                )
            }
            pushed is SnapshotSyncResult.Pushed -> syncPreferencesRepository.setTooLargeSaveHash(ctx.game.id, null)
        }
    }

    private suspend fun recordPushStatus(ctx: ChannelView, source: PushSource, pushed: SnapshotSyncResult) {
        when {
            pushed !is SnapshotSyncResult.Pushed -> markUploadPending(ctx, source.emulatorId)
            source.isSaveOnDisk -> markInStep(ctx, source.emulatorId, Instant.now())
            isNewestCached(ctx, source.cacheId) -> markInStep(ctx, source.emulatorId)
        }
    }

    private suspend fun isNewestCached(ctx: ChannelView, cacheId: Long?): Boolean =
        cacheId != null && cacheId == saveCacheDao.getNewestIdInChannelForOwner(
            ctx.game.id, cacheOwnerOf(ctx), SnapshotChannels.argosyChannelOf(ctx.label)
        )

    private fun syncKeyOf(ctx: ChannelView): String =
        SaveSyncApiClient.syncKeyOf(SnapshotChannels.argosyChannelOf(ctx.label))

    private suspend fun markInStep(ctx: ChannelView, emulatorId: String, syncedAt: Instant? = null) =
        saveSyncDao.markInStep(ctx.game.id, emulatorId, syncKeyOf(ctx), cacheOwnerOf(ctx), syncedAt)

    private suspend fun markUploadPending(ctx: ChannelView, emulatorId: String) =
        saveSyncDao.markUploadPending(ctx.game.id, emulatorId, syncKeyOf(ctx), cacheOwnerOf(ctx))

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
                put("states", JSONObject().apply {
                    states.groupBy { it.core }.forEach { (core, slots) ->
                        put(core, JSONObject().apply { slots.forEach { put(it.slot, it.hash) } })
                    }
                })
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
        val screenshot = if (unit == null) null else saveScreenshots.recentFor(ctx.game.id)
        val saveServerHasIt = unit != null && ctx.current?.save?.contentHash == unit.contentHash
        return when (val outcome = pusher.push(ctx.api, ctx.deviceId, manifest, unit, screenshot, states, saveServerHasIt)) {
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
                source.cacheId?.takeIf { source.isSaveOnDisk }?.let { activeSaveRepository.activateCache(ctx.game.id, it) }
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

    private suspend fun apply(
        ctx: ChannelView,
        snapshotId: Long,
        emulatorId: String,
        channelName: String?,
        byChoice: Boolean = false
    ): SnapshotSyncResult {
        val snapshot = runCatchingCancellable { ctx.api.getSnapshot(snapshotId, ctx.deviceId, hold = true) }
            .getOrNull()?.takeIf { it.isSuccessful }?.body()
            ?: return SnapshotSyncResult.Failed("could not read snapshot #$snapshotId")
        val staged = when (val stage = stageBank(ctx, snapshot, emulatorId)) {
            BankStage.None -> null
            is BankStage.Failed -> return SnapshotSyncResult.Failed(stage.reason)
            is BankStage.Staged -> stage.bank
        }
        val save = snapshot.save
        try {
            if (save != null) {
                val placed = saveDownloader.get().downloadSave(
                    gameId = ctx.game.id,
                    emulatorId = emulatorId,
                    channelName = channelName,
                    knownServerSaveId = save.id,
                    fromSnapshot = true
                )
                when (placed) {
                    is SaveSyncResult.Success -> Unit
                    is SaveSyncResult.Error -> return SnapshotSyncResult.Failed(placed.message)
                    else -> return SnapshotSyncResult.Failed("save ${save.id} was not placed: ${placed::class.simpleName}")
                }
            }
            if (staged != null && !commitBank(staged)) {
                return SnapshotSyncResult.Failed("the states of snapshot #${snapshot.id} could not be moved into place")
            }
        } finally {
            staged?.staging?.deleteRecursively()
        }
        staged?.let {
            Logger.info(TAG, "[SaveSync] SNAPSHOT gameId=${ctx.game.id} | bank of #${snapshot.id}: kept=${it.kept.size} written=${it.written} of ${it.size}")
        }
        save?.let { activatePlacedSave(ctx, it.id) }
        record(ctx, snapshot.id, snapshot.digest, save?.hashes(), byChoice)
        Logger.info(TAG, "[SaveSync] SNAPSHOT gameId=${ctx.game.id} | applied #${snapshot.id} from ${ctx.label}/${ctx.channelId}")
        return SnapshotSyncResult.Applied(snapshot.id)
    }

    private suspend fun activatePlacedSave(ctx: ChannelView, serverSaveId: Long) {
        val owner = syncPreferencesRepository.getRommUserId()
        val row = saveCacheDao.getByGameAndOwner(ctx.game.id, owner).firstOrNull { it.rommSaveId == serverSaveId }
        if (row == null) {
            Logger.warn(TAG, "[SaveSync] SNAPSHOT gameId=${ctx.game.id} | no cache row holds save $serverSaveId to make active")
            return
        }
        val activated = activeSaveRepository.activateCache(ctx.game.id, row.id)
        Logger.info(TAG, "[SaveSync] SNAPSHOT gameId=${ctx.game.id} | active cache id=${row.id} for save $serverSaveId (ok=$activated)")
    }

    private fun liveBaseName(game: GameEntity): String? =
        game.localPath?.let { ArchiveRomNaming.liveBaseName(File(it), game.platformSlug, game.isMultiDisc) }

    private fun bankSlot(key: String): Int? =
        if (key == AUTO_SLOT) LibretroStateSlots.AUTO_SLOT else key.toIntOrNull()?.takeIf { it in 0..LibretroStateSlots.MAX_SLOT }

    private fun bankKey(slot: Int): String? = when (slot) {
        LibretroStateSlots.AUTO_SLOT -> AUTO_SLOT
        in 0..LibretroStateSlots.MAX_SLOT -> slot.toString()
        else -> null
    }

    private class StagedBank(
        val dir: File,
        val romBaseName: String,
        val kept: Set<Int>,
        val staging: File,
        val placements: List<Pair<File, File>>,
        val written: Int,
        val size: Int
    )

    private sealed class BankStage {
        data object None : BankStage()
        class Staged(val bank: StagedBank) : BankStage()
        class Failed(val reason: String) : BankStage()
    }

    private fun liveSlots(dir: File, romBaseName: String): Map<Int, File> =
        dir.listFiles().orEmpty().filter { it.isFile }.mapNotNull { file ->
            LibretroStateSlots.parseSlotNumber(romBaseName, file.name)?.let { it to file }
        }.toMap()

    private suspend fun stageBank(ctx: ChannelView, snapshot: RomMSnapshot, emulatorId: String): BankStage {
        if (emulatorId != EmulatorRegistry.BUILTIN_ID) return BankStage.None
        val romBaseName = liveBaseName(ctx.game) ?: return BankStage.None
        val core = builtinCoreResolver.resolveCoreId(ctx.game.id, ctx.game.platformId, ctx.game.platformSlug)
            ?: return BankStage.None
        val dir = statePaths.liveStateBaseDir(ctx.game.id)
        val bank: Map<Int, RomMSnapshotState> = if (snapshot.isHardcore) {
            emptyMap()
        } else {
            snapshot.states[core].orEmpty().mapNotNull { (key, state) -> bankSlot(key)?.let { it to state } }.toMap()
        }
        val kept = liveSlots(dir, romBaseName).filter { (slot, file) ->
            val banked = bank[slot]?.contentHash
            banked != null && saveArchiver.calculateContentHash(file) == banked
        }.keys.toMutableSet()
        val staging = File(dir, "$STAGING_PREFIX${System.nanoTime()}")
        val placements = mutableListOf<Pair<File, File>>()
        var written = 0
        for ((slot, banked) in bank) {
            if (slot in kept) continue
            val path = banked.downloadPath ?: continue
            val target = statePaths.liveStateFile(dir, romBaseName, slot)
            val wanted = listOfNotNull(
                path to target,
                banked.screenshot?.downloadPath?.let { it to File(dir, "${target.name}$STATE_SCREENSHOT_EXTENSION") }
            )
            val fetched = mutableListOf<Pair<File, File>>()
            for ((download, destination) in wanted) {
                val temp = File(staging, destination.name)
                if (!fetchTo(ctx.api, download, temp)) {
                    staging.deleteRecursively()
                    return BankStage.Failed("could not fetch $download for slot $slot of snapshot #${snapshot.id} ($core)")
                }
                fetched += temp to destination
            }
            if (!LibretroStateFormat.readableBy(core, fetched.first().first)) {
                Logger.warn(TAG, "Snapshot #${snapshot.id} slot $slot was saved by another core; $core keeps its live state")
                fetched.forEach { (temp, _) -> temp.delete() }
                kept += slot
                continue
            }
            placements += fetched
            written++
        }
        return BankStage.Staged(StagedBank(dir, romBaseName, kept, staging, placements, written, bank.size))
    }

    private fun commitBank(staged: StagedBank): Boolean {
        val dropped = liveSlots(staged.dir, staged.romBaseName).filterKeys { it !in staged.kept }.values
        val placed = staged.placements.all { (temp, target) ->
            temp.renameTo(target) || runCatching { temp.copyTo(target, overwrite = true); true }.getOrDefault(false)
        }
        if (!placed) return false
        val targets = staged.placements.map { (_, target) -> target.absolutePath }.toSet()
        dropped.filterNot { it.absolutePath in targets }.forEach { file ->
            file.delete()
            File(staged.dir, "${file.name}$STATE_SCREENSHOT_EXTENSION").delete()
        }
        return true
    }

    private suspend fun fetchTo(api: RomMApi, downloadPath: String, target: File): Boolean = withContext(Dispatchers.IO) {
        val response = runCatchingCancellable { api.downloadRaw(downloadPath.trimStart('/')) }.getOrNull()
            ?.takeIf { it.isSuccessful } ?: return@withContext false
        val body = response.body() ?: return@withContext false
        val temp = File(target.parentFile, "${target.name}.part")
        runCatching {
            target.parentFile?.mkdirs()
            body.byteStream().use { input -> temp.outputStream().use { input.copyTo(it) } }
            temp.renameTo(target) || run { temp.copyTo(target, overwrite = true); temp.delete() }
        }.getOrElse { temp.delete(); false }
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
                saveCacheDao.clearDirtyFlagForNoChannel(ctx.game.id, owner)
            } else {
                saveCacheDao.clearDirtyFlagForChannel(ctx.game.id, owner, channel, NO_CACHE_ID)
            }
        }
    }

    private suspend fun markReached(ctx: ChannelView, contentHash: String?, cacheId: Long? = null) {
        val owner = cacheOwnerOf(ctx)
        val matching = contentHash?.let { hash ->
            cacheChannelsOf(ctx).flatMap { saveCacheDao.getAllByGameChannelAndHash(ctx.game.id, owner, it, hash) }.map { it.id }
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
        private const val AUTO_SLOT = "auto"
        private const val STATE_SCREENSHOT_EXTENSION = ".png"
        private const val STAGING_PREFIX = ".snapshot-bank-"
        private const val NO_CACHE_ID = -1L
        private const val TOO_LARGE_REASON = "the server refused this save as too large"
        private const val NO_SAVE_ON_DISK_REASON = "no save on disk to push"
    }
}
