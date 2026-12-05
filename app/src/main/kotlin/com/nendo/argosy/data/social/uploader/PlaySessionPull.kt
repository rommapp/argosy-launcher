package com.nendo.argosy.data.social.uploader

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.PlayRecordDeletionDao
import com.nendo.argosy.data.local.dao.PlaySessionDao
import com.nendo.argosy.data.local.dao.cutoffsFor
import com.nendo.argosy.data.model.PlayRecordCutoffs
import com.nendo.argosy.data.preferences.SyncPreferencesRepository
import com.nendo.argosy.data.remote.romm.RomMApi
import com.nendo.argosy.data.remote.romm.RomMConnectionManager
import com.nendo.argosy.data.remote.romm.RomMDevice
import com.nendo.argosy.data.remote.romm.RomMPlaySession
import com.nendo.argosy.util.Logger
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "PlaySessionPull"
private const val PAGE_SIZE = 200

/**
 * Copies the other devices' play sessions, and RomM's streamed sessions, from the server. A device
 * may upload a session long after it ended, so each pull reaches back past the newest session it
 * already holds: the first pull after Argosy starts covers [STARTUP_LOOKBACK] or back to the start
 * of last month, whichever is earlier, and later pulls cover [PULL_OVERLAP] before the previous
 * pull. A device with nothing held yet is read from its first session.
 */
@Singleton
class PlaySessionPull internal constructor(
    private val playSessionDao: PlaySessionDao,
    private val playRecordDeletionDao: PlayRecordDeletionDao,
    private val gameDao: GameDao,
    private val syncPreferencesRepository: SyncPreferencesRepository,
    private val connectionManager: RomMConnectionManager,
    private val remotePlayTimeFolder: RemotePlayTimeFolder,
    private val clock: () -> Instant,
    private val zone: () -> ZoneId
) {
    @Inject constructor(
        playSessionDao: PlaySessionDao,
        playRecordDeletionDao: PlayRecordDeletionDao,
        gameDao: GameDao,
        syncPreferencesRepository: SyncPreferencesRepository,
        connectionManager: RomMConnectionManager,
        remotePlayTimeFolder: RemotePlayTimeFolder
    ) : this(
        playSessionDao,
        playRecordDeletionDao,
        gameDao,
        syncPreferencesRepository,
        connectionManager,
        remotePlayTimeFolder,
        { Instant.now() },
        { ZoneId.systemDefault() }
    )

    @Volatile
    private var startupPullDone = false

    val awaitsStartupPull: Boolean
        get() = !startupPullDone

    data class Summary(
        val added: Int,
        val devices: Int,
        val stoppedBy: String? = null
    )

    private val runMutex = Mutex()

    val canPull: Boolean
        get() = connectionManager.getCapabilities().supportsPlaySessionIngest &&
            connectionManager.isConnected()

    suspend fun run(): Summary = runMutex.withLock {
        val ownerUserId = syncPreferencesRepository.getRommUserId() ?: return Summary(0, 0, "No account")
        try {
            pullFor(ownerUserId)
        } finally {
            remotePlayTimeFolder.fold(ownerUserId)
        }
    }

    private suspend fun pullFor(ownerUserId: Long): Summary {
        if (!canPull) return Summary(0, 0, "Capability or connection unavailable")
        val api = connectionManager.getApi() ?: return Summary(0, 0, "No api")
        val thisDeviceId = connectionManager.getDeviceId()
        val cutoffs = playRecordDeletionDao.cutoffsFor(ownerUserId)
        val previousPull = syncPreferencesRepository.getRommPlaySessionLastPull()
        val floor = pullFloor(previousPull.takeIf { startupPullDone }, clock(), zone())

        val devices = try {
            val response = api.getDevices()
            if (!response.isSuccessful) return Summary(0, 0, "Devices returned ${response.code()}")
            response.body().orEmpty()
        } catch (e: Exception) {
            Logger.error(TAG, "run: devices failed", e)
            return Summary(0, 0, e.message ?: "Network failure")
        }

        val romCache = HashMap<Long, PulledGameRef>()
        var added = 0
        var devicesDone = 0
        for (device in devices) {
            if (device.id == thisDeviceId) continue
            val since = playSessionDao.getLatestRommStartForDevice(device.id, ownerUserId)
                ?.let { newestHeld -> minOf(newestHeld, floor) }
            var offset = 0
            while (true) {
                val page = try {
                    val response = api.getPlaySessions(
                        deviceId = device.id,
                        startAfter = since?.toString(),
                        limit = PAGE_SIZE,
                        offset = offset
                    )
                    if (!response.isSuccessful) {
                        return Summary(added, devicesDone, "Play sessions returned ${response.code()}")
                    }
                    response.body().orEmpty()
                } catch (e: Exception) {
                    Logger.error(TAG, "run: page failed | device=${device.id} offset=$offset", e)
                    return Summary(added, devicesDone, e.message ?: "Network failure")
                }
                if (page.isEmpty()) break
                added += insertMissing(page, device, ownerUserId, cutoffs) { romId ->
                    romCache.getOrPut(romId) { resolveGame(api, romId) }
                }
                if (page.size < PAGE_SIZE) break
                offset += page.size
            }
            devicesDone++
        }
        val streamingSince = streamingFloor(
            newestStream = playSessionDao.getLatestRommStartForDevice(ROMM_STREAMING_DEVICE_ID, ownerUserId),
            lastPull = previousPull,
            floor = floor
        )
        var streamingOffset = 0
        val pullsStreams = connectionManager.getCapabilities().supportsStreaming
        while (pullsStreams) {
            val page = try {
                val response = api.getPlaySessions(
                    deviceId = null,
                    startAfter = streamingSince?.toString(),
                    limit = PAGE_SIZE,
                    offset = streamingOffset
                )
                if (!response.isSuccessful) {
                    return Summary(added, devicesDone, "Play sessions returned ${response.code()}")
                }
                response.body().orEmpty()
            } catch (e: Exception) {
                Logger.error(TAG, "run: streaming page failed | offset=$streamingOffset", e)
                return Summary(added, devicesDone, e.message ?: "Network failure")
            }
            if (page.isEmpty()) break
            val deviceless = page.filter { it.deviceId == null }
            if (deviceless.isNotEmpty()) {
                added += insertMissing(deviceless, STREAMING_DEVICE, ownerUserId, cutoffs) { romId ->
                    romCache.getOrPut(romId) { resolveGame(api, romId) }
                }
            }
            if (page.size < PAGE_SIZE) break
            streamingOffset += page.size
        }
        syncPreferencesRepository.setRommPlaySessionLastPull(clock())
        startupPullDone = true
        Logger.info(TAG, "run: added=$added devices=$devicesDone floor=$floor")
        return Summary(added, devicesDone)
    }

    internal suspend fun insertMissing(
        page: List<RomMPlaySession>,
        device: RomMDevice,
        ownerUserId: Long,
        cutoffs: PlayRecordCutoffs,
        resolveGame: suspend (Long) -> PulledGameRef
    ): Int {
        val held = playSessionDao.getHeldRommSessionIds(page.map { it.id }).toSet()
        var added = 0
        var alreadyHeld = 0
        var noRom = 0
        var unmappable = 0
        var deleted = 0
        for (remote in page) {
            if (remote.id in held) {
                alreadyHeld++
                continue
            }
            val romId = remote.romId
            if (romId == null) {
                noRom++
                continue
            }
            val entity = PlaySessionRemoteMapper.toEntity(remote, device, ownerUserId, resolveGame(romId))
            if (entity == null) {
                unmappable++
                continue
            }
            if (cutoffs.blocks(entity.gameId, entity.startTime)) {
                deleted++
                continue
            }
            playSessionDao.insert(entity)
            added++
        }
        if (added < page.size) {
            Logger.info(
                TAG,
                "insertMissing: device=${device.id} page=${page.size} added=$added held=$alreadyHeld " +
                    "noRom=$noRom unmappable=$unmappable deleted=$deleted sample=${page.firstOrNull()?.startTime}"
            )
        }
        return added
    }

    private suspend fun resolveGame(api: RomMApi, romId: Long): PulledGameRef {
        gameDao.getByRommId(romId)?.let { game ->
            return PulledGameRef(
                gameId = game.id,
                igdbId = game.igdbId,
                title = game.title,
                platformSlug = game.platformSlug
            )
        }
        val rom = try {
            api.getRom(romId).takeIf { it.isSuccessful }?.body()
        } catch (e: Exception) {
            Logger.debug(TAG, "resolveGame: rom $romId lookup failed | ${e.message}")
            null
        } ?: return PulledGameRef.unresolved(romId)
        return PulledGameRef(
            gameId = -romId,
            igdbId = rom.igdbId,
            title = rom.name,
            platformSlug = rom.platformSlug
        )
    }

    companion object {
        internal val STARTUP_LOOKBACK: Duration = Duration.ofDays(30)
        internal val PULL_OVERLAP: Duration = Duration.ofDays(7)

        internal fun pullFloor(previousPullThisProcess: Instant?, now: Instant, zone: ZoneId): Instant {
            if (previousPullThisProcess != null) return previousPullThisProcess.minus(PULL_OVERLAP)
            val startOfLastMonth = YearMonth.from(now.atZone(zone)).minusMonths(1)
                .atDay(1).atStartOfDay(zone).toInstant()
            return minOf(now.minus(STARTUP_LOOKBACK), startOfLastMonth)
        }

        internal fun streamingFloor(newestStream: Instant?, lastPull: Instant?, floor: Instant): Instant? {
            if (newestStream == null && lastPull == null) return null
            return listOfNotNull(newestStream, floor).min()
        }

        /**
         * The device id stored on sessions RomM records without a device, which is how it logs
         * emulator streaming. A literal token: the UI maps it to a label and never shows it.
         */
        const val ROMM_STREAMING_DEVICE_ID = "romm-streaming"

        private val STREAMING_DEVICE = RomMDevice(
            id = ROMM_STREAMING_DEVICE_ID,
            name = null,
            platform = null,
            client = null,
            clientVersion = null
        )
    }
}
