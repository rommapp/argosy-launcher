package com.nendo.argosy.data.sync.snapshot

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.SnapshotChannelDao
import com.nendo.argosy.data.local.entity.SigilSyncStateEntity
import com.nendo.argosy.data.local.entity.SnapshotChannelEntity
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.remote.romm.RomMApi
import com.nendo.argosy.data.remote.romm.RomMChannel
import com.nendo.argosy.data.remote.romm.RomMChannelCreate
import com.nendo.argosy.data.remote.romm.RomMChannelUpdate
import com.nendo.argosy.data.remote.romm.RomMSave
import com.nendo.argosy.data.remote.romm.RomMSnapshot
import com.nendo.argosy.data.remote.romm.RomMSnapshotUpdate
import com.nendo.argosy.data.repository.ActiveSaveRepository
import com.nendo.argosy.data.repository.SaveSyncApiClient
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.data.sync.VersionFileResolver
import com.nendo.argosy.hardware.SaveScreenshotCapture
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.runCatchingCancellable
import com.squareup.moshi.JsonClass
import dagger.Lazy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

@JsonClass(generateAdapter = true)
data class SnapshotChannelEntry(val channel: RomMChannel, val olderClientSaves: List<RomMSave>)

@JsonClass(generateAdapter = true)
data class SnapshotLibrary(
    val romFileId: Long,
    val mine: List<SnapshotChannelEntry>,
    val community: List<SnapshotChannelEntry>,
    val backups: List<RomMSave>,
    val deviceChannelId: String?,
    val serverSaves: ServerSaveKeys? = null,
    val deviceSnapshotId: Long? = null
)

sealed interface SnapshotSaveSource {
    data class ServerSave(val saveId: Long) : SnapshotSaveSource
    data class LocalCopy(val cacheId: Long) : SnapshotSaveSource
}

enum class SnapshotFailure {
    OFFLINE,
    REFUSED,
    NOT_FOUND,
    CONFLICT,
    TOO_LARGE,
    NOT_MATCHED,
    NO_SAVE_HERE,
    NOT_PLACED,
    UNKNOWN;

    companion object {
        fun ofStatus(code: Int): SnapshotFailure = when (code) {
            404 -> NOT_FOUND
            409 -> CONFLICT
            413 -> TOO_LARGE
            in 400..499 -> REFUSED
            else -> UNKNOWN
        }
    }
}

sealed class SnapshotActionResult {
    data object Done : SnapshotActionResult()
    data object Stale : SnapshotActionResult()
    data object HardcoreDowngrade : SnapshotActionResult()
    data object Offline : SnapshotActionResult()
    data class Failed(val failure: SnapshotFailure) : SnapshotActionResult()
}

/**
 * The channel view's data and actions on RomM's snapshot API, as RomM's web UI applies them:
 * restores, forks and copies are manifest-only pushes naming a parent, and a legacy save or a
 * backup becomes a snapshot through `copy_of`. A save only this device has is sent with its bytes.
 */
@Singleton
class SnapshotChannelService @Inject constructor(
    private val gameDao: GameDao,
    private val channelDao: SnapshotChannelDao,
    private val activeSaveRepository: ActiveSaveRepository,
    private val syncPreferencesRepository: SyncPreferencesRepository,
    private val apiClient: Lazy<SaveSyncApiClient>,
    private val engine: SnapshotSyncEngine,
    private val pusher: SnapshotPusher,
    private val fileResolver: SnapshotFileResolver,
    private val saveScreenshots: SaveScreenshotCapture,
    private val libraryCache: SnapshotLibraryCache,
    private val localSaves: LocalSaveCopies,
    private val versionFiles: VersionFileResolver
) {
    suspend fun isAvailable(version: SaveVersion): Boolean = engine.isEligible(version)

    /**
     * The library last loaded for [version]'s own file, or null when none was.
     */
    suspend fun cached(version: SaveVersion): SnapshotLibrary? {
        val library = libraryCache.get(ownerUserId(), storedAs(version))?.takeIf { isFileOf(version, it.romFileId) } ?: return null
        val channels = (library.mine + library.community).map { it.channel }
        val device = deviceChannel(version, library.romFileId, channels)
        return library.copy(deviceChannelId = device?.channelId, deviceSnapshotId = device?.snapshotId)
    }

    suspend fun isMissingOnServer(version: SaveVersion): Boolean = withContext(Dispatchers.IO) { engine.isMissingOnServer(version) }

    suspend fun load(version: SaveVersion): SnapshotLibrary? = withContext(Dispatchers.IO) {
        val api = apiClient.get().getApi() ?: return@withContext null
        val source = versionFiles.resolve(version) ?: return@withContext null
        val rommId = source.game.rommId ?: return@withContext null
        val file = fileResolver.fileOf(api, source) ?: return@withContext null
        val channels = runCatchingCancellable { api.listChannels(listOf(file.id)) }.getOrNull()
            ?.takeIf { it.isSuccessful }?.body() ?: return@withContext null
        val saves = runCatchingCancellable { api.getSavesByRom(rommId) }.getOrNull()?.takeIf { it.isSuccessful }?.body()
            ?: return@withContext null
        val ownSaves = saves.filter { save -> channels.none { it.id == save.channelId && !it.isOwn } }
        fun entry(channel: RomMChannel) = SnapshotChannelEntry(
            channel,
            ownSaves.filter { it.channelId == channel.id && it.slot != null }.sortedByDescending { it.updatedAt }
        )
        val device = deviceChannel(version, file.id, channels)
        SnapshotLibrary(
            romFileId = file.id,
            mine = channels.filter { it.isOwn }.map(::entry),
            community = channels.filter { !it.isOwn }.map { SnapshotChannelEntry(it, emptyList()) },
            backups = ownSaves.filter { source.isMain && it.channelId == null }.sortedByDescending { it.updatedAt },
            deviceChannelId = device?.channelId,
            serverSaves = ServerSaveKeys.of(saves),
            deviceSnapshotId = device?.snapshotId
        ).also { libraryCache.put(ownerUserId(), storedAs(version), it) }
    }

    private suspend fun storedAs(version: SaveVersion): SaveVersion =
        SaveVersionKeys.ofRecord(version.gameId, version.fileIdWhen(SaveVersionKeys.ofMainFile(gameDao.getById(version.gameId))))

    private suspend fun isFileOf(version: SaveVersion, romFileId: Long): Boolean {
        val named = versionFiles.resolve(SaveVersionKeys.ofRecord(version.gameId, romFileId)) ?: return true
        return if (named.isMain) versionFiles.isMain(version) else version.romFileId == romFileId
    }

    suspend fun localCopies(version: SaveVersion, library: SnapshotLibrary): List<LocalSaveCopy> = withContext(Dispatchers.IO) {
        library.serverSaves?.let { localSaves.missingFrom(it, version) }.orEmpty()
    }

    /**
     * Every save this device keeps for [version]. [library] is null when the server gave none.
     */
    suspend fun cachedSaves(version: SaveVersion, library: SnapshotLibrary?): List<CachedSave> = withContext(Dispatchers.IO) {
        localSaves.allOf(version, library?.serverSaves)
    }

    suspend fun history(channelId: String, before: Long?): List<RomMSnapshot>? = withContext(Dispatchers.IO) {
        val api = apiClient.get().getApi() ?: return@withContext null
        runCatchingCancellable { api.listSnapshotHistory(channelId, HISTORY_PAGE, before?.toString()) }.getOrNull()
            ?.takeIf { it.isSuccessful }?.body()
    }

    /**
     * One snapshot by its ID, null when it is gone, in a channel this account cannot see, or the
     * server could not be reached. This device's held snapshot stays as it is.
     */
    suspend fun snapshot(snapshotId: Long): RomMSnapshot? = withContext(Dispatchers.IO) {
        val client = apiClient.get()
        val api = client.getApi() ?: return@withContext null
        val deviceId = client.getDeviceId() ?: return@withContext null
        runCatchingCancellable { api.getSnapshot(snapshotId, deviceId) }.getOrNull()?.takeIf { it.isSuccessful }?.body()
    }

    suspend fun fork(
        romFileId: Long,
        snapshotId: Long,
        label: String,
        approveHardcoreDowngrade: Boolean = false
    ): SnapshotActionResult =
        push(
            JSONObject()
                .put("rom_file_id", romFileId)
                .put("label", label)
                .put("expected_current_id", JSONObject.NULL)
                .put(PARENT_KEY, snapshotId),
            approveHardcoreDowngrade
        )

    suspend fun copyOver(
        snapshotId: Long,
        target: RomMChannel,
        romFileId: Long,
        approveHardcoreDowngrade: Boolean = false
    ): SnapshotActionResult =
        push(intoChannel(target, romFileId).put(PARENT_KEY, snapshotId), approveHardcoreDowngrade)

    suspend fun makeSnapshot(
        channel: RomMChannel,
        source: SnapshotSaveSource,
        romFileId: Long,
        approveHardcoreDowngrade: Boolean = false
    ): SnapshotActionResult {
        val manifest = intoChannel(channel, romFileId)
        return when (source) {
            is SnapshotSaveSource.ServerSave ->
                push(manifest.put("save", JSONObject().put("copy_of", source.saveId)), approveHardcoreDowngrade)
            is SnapshotSaveSource.LocalCopy ->
                localSaves.withUnit(source.cacheId, manifest) { push(manifest, approveHardcoreDowngrade, it) }
                    ?: SnapshotActionResult.Failed(SnapshotFailure.NOT_FOUND)
        }
    }

    suspend fun newChannel(romFileId: Long, label: String, from: SnapshotSaveSource?): SnapshotActionResult {
        val api = apiClient.get().getApi() ?: return SnapshotActionResult.Offline
        val response = runCatchingCancellable { api.postChannel(RomMChannelCreate(romFileId, label)) }.getOrElse {
            Logger.warn(TAG, "[SaveSync] SNAPSHOT | creating channel $label failed: ${it.message}")
            return SnapshotActionResult.Failed(SnapshotFailure.OFFLINE)
        }
        val channel = response.takeIf { it.isSuccessful }?.body() ?: run {
            Logger.warn(TAG, "[SaveSync] SNAPSHOT | creating channel $label answered ${response.code()}")
            return SnapshotActionResult.Failed(SnapshotFailure.ofStatus(response.code()))
        }
        return from?.let { makeSnapshot(channel, it, romFileId) } ?: SnapshotActionResult.Done
    }

    suspend fun setPinned(snapshotId: Long, pinned: Boolean): SnapshotActionResult =
        call("pin #$snapshotId") { it.updateSnapshot(snapshotId, RomMSnapshotUpdate(isPinned = pinned)).code() }

    suspend fun setPublic(snapshotId: Long, public: Boolean): SnapshotActionResult =
        call("share #$snapshotId") { it.updateSnapshot(snapshotId, RomMSnapshotUpdate(isPublic = public)).code() }

    suspend fun rename(channelId: String, label: String): SnapshotActionResult =
        call("rename $channelId") { it.updateChannel(channelId, RomMChannelUpdate(label = label)).code() }

    suspend fun setShared(channelId: String, shared: Boolean): SnapshotActionResult =
        call("share $channelId") { it.updateChannel(channelId, RomMChannelUpdate(isPublic = shared)).code() }

    suspend fun delete(channelId: String): SnapshotActionResult =
        call("delete $channelId") { it.deleteChannel(channelId).code() }

    fun argosyChannelOf(channel: RomMChannel): String? = SnapshotChannels.argosyChannelOf(channel.label)

    /**
     * Records [channelId] as the channel this device is on for the file [romFileId] of [version].
     */
    suspend fun rememberDeviceChannel(version: SaveVersion, argosyChannel: String?, channelId: String, romFileId: Long) {
        channelDao.upsert(
            SnapshotChannelEntity(
                ownerUserId = ownerUserId(),
                gameId = version.gameId,
                label = SnapshotChannels.labelOf(argosyChannel),
                channelId = channelId,
                romFileId = romFileId,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    private fun intoChannel(channel: RomMChannel, romFileId: Long): JSONObject =
        JSONObject()
            .put("rom_file_id", channel.romFileId ?: romFileId)
            .put("channel_id", channel.id)
            .put("expected_current_id", channel.currentSnapshotId ?: JSONObject.NULL)

    private suspend fun push(
        manifest: JSONObject,
        approveHardcoreDowngrade: Boolean,
        save: SnapshotUnit? = null
    ): SnapshotActionResult {
        val client = apiClient.get()
        val api = client.getApi() ?: return SnapshotActionResult.Offline
        val deviceId = client.getDeviceId() ?: return SnapshotActionResult.Offline
        if (approveHardcoreDowngrade) manifest.put("approve_hardcore_downgrade", true)
        return when (val outcome = pusher.push(api, deviceId, manifest, save)) {
            is PushOutcome.Written -> {
                manifest.optLong(PARENT_KEY, NO_PARENT).takeIf { it != NO_PARENT }
                    ?.let { saveScreenshots.carrySnapshotThumb(it, outcome.snapshot.id) }
                SnapshotActionResult.Done
            }
            is PushOutcome.Conflict -> SnapshotActionResult.Stale
            PushOutcome.HardcoreDowngrade -> SnapshotActionResult.HardcoreDowngrade
            is PushOutcome.Failed -> {
                Logger.warn(TAG, "[SaveSync] SNAPSHOT | channel push failed: ${outcome.reason}")
                SnapshotActionResult.Failed(outcome.failure)
            }
        }
    }

    private suspend fun call(action: String, block: suspend (RomMApi) -> Int): SnapshotActionResult {
        val api = apiClient.get().getApi() ?: return SnapshotActionResult.Offline
        val code = runCatchingCancellable { block(api) }.getOrElse {
            Logger.warn(TAG, "[SaveSync] SNAPSHOT | $action failed: ${it.message}")
            return SnapshotActionResult.Failed(SnapshotFailure.OFFLINE)
        }
        if (code in 200..299) return SnapshotActionResult.Done
        Logger.warn(TAG, "[SaveSync] SNAPSHOT | $action answered $code")
        return SnapshotActionResult.Failed(SnapshotFailure.ofStatus(code))
    }

    private class DeviceChannel(val channelId: String, val snapshotId: Long?)

    private suspend fun deviceChannel(version: SaveVersion, romFileId: Long, channels: List<RomMChannel>): DeviceChannel? {
        val label = SnapshotChannels.labelOf(activeSaveRepository.getActiveChannel(version))
        channelDao.get(ownerUserId(), version.gameId, romFileId, label)
            ?.takeIf { stored -> channels.any { it.id == stored.channelId } }
            ?.let { return DeviceChannel(it.channelId, it.heldSnapshotId) }
        return channels.filter { it.isOwn && it.label.equals(label, ignoreCase = true) }
            .maxByOrNull { it.current?.createdAt.orEmpty() }?.let { DeviceChannel(it.id, snapshotId = null) }
    }

    private suspend fun ownerUserId(): Long = syncPreferencesRepository.getRommUserId() ?: SigilSyncStateEntity.NO_OWNER

    companion object {
        const val HISTORY_PAGE = 20
        private const val TAG = "SnapshotChannelService"
        private const val PARENT_KEY = "parent_snapshot_id"
        private const val NO_PARENT = -1L
    }
}
