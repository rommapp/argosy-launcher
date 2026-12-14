package com.nendo.argosy.data.sync.steam

import com.nendo.argosy.data.local.entity.RommSteamGameEntity
import com.nendo.argosy.data.local.entity.SaveCacheEntity
import com.nendo.argosy.data.remote.romm.RomMApi
import com.nendo.argosy.data.remote.romm.RomMChannel
import com.nendo.argosy.data.remote.romm.RomMChannelCreate
import com.nendo.argosy.data.remote.romm.RomMConnectionManager
import com.nendo.argosy.data.sync.SaveArchiver
import com.nendo.argosy.data.sync.SaveBytes
import com.nendo.argosy.data.sync.platform.SigilSaveHandler
import com.nendo.argosy.data.sync.snapshot.PushOutcome
import com.nendo.argosy.data.sync.snapshot.SnapshotChannels
import com.nendo.argosy.data.sync.snapshot.SnapshotEmulatorStamp
import com.nendo.argosy.data.sync.snapshot.SnapshotFailure
import com.nendo.argosy.data.sync.snapshot.SnapshotPusher
import com.nendo.argosy.data.sync.snapshot.SnapshotUnit
import com.nendo.argosy.util.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Sends one Steam Cloud backup to RomM for a `romm_steam_games` record: a snapshot on the
 * physical game's default channel when the server takes snapshots and accepts `rom_id` channels,
 * a legacy save named with the backup time on any other server. Returns true once the server
 * holds it.
 */
@Singleton
class SteamSaveBackupUploader @Inject constructor(
    private val connectionManager: RomMConnectionManager,
    private val pusher: SnapshotPusher,
    private val saveArchiver: SaveArchiver
) {
    suspend fun upload(record: RommSteamGameEntity, backup: File, cachedAt: Instant): Boolean = withContext(Dispatchers.IO) {
        val api = connectionManager.getApi()?.takeIf { connectionManager.isConnected() } ?: run {
            Logger.info(TAG, "upload: RomM is not connected; ${record.name} waits for the next check")
            return@withContext false
        }
        if (connectionManager.getCapabilities().supportsSnapshots && !connectionManager.physicalChannelsRejected()) {
            when (pushSnapshot(api, record, backup)) {
                SnapshotAttempt.PUSHED -> return@withContext true
                SnapshotAttempt.FAILED -> return@withContext false
                SnapshotAttempt.REJECTED -> {
                    Logger.info(TAG, "upload: the server refuses channels keyed by rom_id; using legacy saves from now on")
                    connectionManager.setPhysicalChannelsRejected(true)
                }
            }
        }
        uploadLegacy(api, record, backup, cachedAt)
    }

    private enum class SnapshotAttempt { PUSHED, REJECTED, FAILED }

    private sealed interface ChannelLookup {
        data class Found(val channel: RomMChannel) : ChannelLookup
        data object Rejected : ChannelLookup
        data object Failed : ChannelLookup
    }

    private suspend fun pushSnapshot(api: RomMApi, record: RommSteamGameEntity, backup: File): SnapshotAttempt {
        val deviceId = connectionManager.getDeviceId() ?: run {
            Logger.warn(TAG, "snapshot: no device id for ${record.name}")
            return SnapshotAttempt.FAILED
        }
        val channel = when (val lookup = channelFor(api, record.rommId)) {
            is ChannelLookup.Found -> lookup.channel
            ChannelLookup.Rejected -> return SnapshotAttempt.REJECTED
            ChannelLookup.Failed -> return SnapshotAttempt.FAILED
        }
        val hash = saveArchiver.calculateContentHash(backup)
        val unit = SnapshotUnit(
            bytes = SaveBytes.Stored(backup),
            name = backup.name,
            contentHash = hash,
            identityHash = hash,
            shape = SigilSaveHandler.unitShape(backup),
            format = SaveCacheEntity.FORMAT_NATIVE
        )
        var expectedCurrentId = channel.currentSnapshotId
        repeat(PUSH_ATTEMPTS) {
            val manifest = manifestFor(record.rommId, channel.id, expectedCurrentId, unit)
            when (val outcome = pusher.push(api, deviceId, manifest, unit)) {
                is PushOutcome.Written -> {
                    Logger.info(TAG, "snapshot: ${record.name} pushed #${outcome.snapshot.id} on ${channel.id}")
                    return SnapshotAttempt.PUSHED
                }
                is PushOutcome.Conflict -> expectedCurrentId = outcome.currentId
                PushOutcome.HardcoreDowngrade -> {
                    Logger.warn(TAG, "snapshot: ${record.name} refused as a hardcore downgrade on ${channel.id}")
                    return SnapshotAttempt.FAILED
                }
                is PushOutcome.Failed -> {
                    Logger.warn(TAG, "snapshot: ${record.name} ${outcome.reason}")
                    return if (namesRomFileId(outcome)) SnapshotAttempt.REJECTED else SnapshotAttempt.FAILED
                }
            }
        }
        Logger.warn(TAG, "snapshot: ${record.name} kept conflicting with ${channel.id}")
        return SnapshotAttempt.FAILED
    }

    private fun manifestFor(romId: Long, channelId: String, expectedCurrentId: Long?, unit: SnapshotUnit): JSONObject =
        JSONObject().apply {
            put("rom_id", romId)
            put("channel_id", channelId)
            put("expected_current_id", expectedCurrentId ?: JSONObject.NULL)
            put("save", JSONObject().apply {
                put("hash", unit.contentHash)
                put("shape", unit.shape)
                put("format", unit.format)
            })
            put("is_hardcore", false)
            SnapshotEmulatorStamp(STEAM_CLOUD_EMULATOR, null, null, null).writeTo(this)
        }

    private suspend fun channelFor(api: RomMApi, romId: Long): ChannelLookup {
        val listed = try {
            api.listPhysicalGameChannels(listOf(romId))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.warn(TAG, "channel: listing for rom $romId failed: ${e.message}")
            return ChannelLookup.Failed
        }
        val channels = listed.body()?.takeIf { listed.isSuccessful } ?: run {
            return if (refusesRomId(listed.code(), listed.errorBody()?.string())) {
                ChannelLookup.Rejected
            } else {
                Logger.warn(TAG, "channel: listing for rom $romId answered ${listed.code()}")
                ChannelLookup.Failed
            }
        }
        channels.firstOrNull { it.isOwn && it.romId == romId && SnapshotChannels.isDefaultLabel(it.label) }
            ?.let { return ChannelLookup.Found(it) }
        val created = try {
            api.postChannel(RomMChannelCreate.forPhysicalGame(romId, SnapshotChannels.DEFAULT_LABEL))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.warn(TAG, "channel: creating for rom $romId failed: ${e.message}")
            return ChannelLookup.Failed
        }
        created.body()?.takeIf { created.isSuccessful }?.let { return ChannelLookup.Found(it) }
        if (refusesRomId(created.code(), created.errorBody()?.string())) return ChannelLookup.Rejected
        Logger.warn(TAG, "channel: creating for rom $romId answered ${created.code()}")
        return ChannelLookup.Failed
    }

    private fun refusesRomId(code: Int, body: String?): Boolean =
        code == HTTP_UNPROCESSABLE && body?.contains(ROM_FILE_ID_FIELD) == true

    private fun namesRomFileId(outcome: PushOutcome.Failed): Boolean =
        outcome.failure == SnapshotFailure.REFUSED &&
            outcome.reason.contains(HTTP_UNPROCESSABLE.toString()) &&
            outcome.reason.contains(ROM_FILE_ID_FIELD)

    private suspend fun uploadLegacy(api: RomMApi, record: RommSteamGameEntity, backup: File, cachedAt: Instant): Boolean {
        val fileName = "$STEAM_CLOUD_EMULATOR-${record.steamAppId}-${FILE_STAMP.format(cachedAt)}.zip"
        val part = MultipartBody.Part.createFormData(SAVE_FILE_PART, fileName, backup.asRequestBody(OCTET_STREAM))
        val response = try {
            api.uploadSave(romId = record.rommId, emulator = STEAM_CLOUD_EMULATOR, autocleanup = false, saveFile = part)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.warn(TAG, "legacy: ${record.name} upload failed: ${e.message}")
            return false
        }
        if (!response.isSuccessful) {
            Logger.warn(TAG, "legacy: ${record.name} upload answered ${response.code()}")
            return false
        }
        Logger.info(TAG, "legacy: ${record.name} uploaded as $fileName (save ${response.body()?.id})")
        return true
    }

    companion object {
        const val STEAM_CLOUD_EMULATOR = "steam-cloud"
        private const val TAG = "SteamSaveBackupUploader"
        private const val PUSH_ATTEMPTS = 2
        private const val HTTP_UNPROCESSABLE = 422
        private const val ROM_FILE_ID_FIELD = "rom_file_id"
        private const val SAVE_FILE_PART = "saveFile"
        private val OCTET_STREAM = "application/octet-stream".toMediaType()
        private val FILE_STAMP = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss").withZone(ZoneOffset.UTC)
    }
}
