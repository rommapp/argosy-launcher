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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "PlaySessionPull"
private const val PAGE_SIZE = 200

/**
 * Copies the other devices' play sessions, and RomM's streamed sessions, from the server, never
 * reaching further back than the start of last month except for a device seen for the first time,
 * which is read from its first session.
 *
 * A full pull, the first after Argosy starts and every one asked for with `full`, reads every
 * session from the start of last month in one listing, the only listing a device's client token
 * can see other devices through, and notes which devices it found. Other pulls ask each of those
 * devices for what started after the newest session held for it, and leave streamed sessions and
 * newly appeared devices to the next full pull.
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

    @Volatile
    var lastFullPullAt: Instant? = null
        private set

    private val knownDevices: MutableSet<String> = ConcurrentHashMap.newKeySet()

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

    suspend fun run(full: Boolean = false): Summary = runMutex.withLock {
        val ownerUserId = syncPreferencesRepository.getRommUserId() ?: return Summary(0, 0, "No account")
        try {
            pullFor(ownerUserId, full || !startupPullDone)
        } finally {
            remotePlayTimeFolder.fold(ownerUserId)
        }
    }

    private class Stopped(val reason: String) : Exception(reason)

    private suspend fun pullFor(ownerUserId: Long, full: Boolean): Summary {
        if (!canPull) return Summary(0, 0, "Capability or connection unavailable")
        val api = connectionManager.getApi() ?: return Summary(0, 0, "No api")
        val thisDeviceId = connectionManager.getDeviceId()
        val cutoffs = playRecordDeletionDao.cutoffsFor(ownerUserId)
        val floor = startOfLastMonth(clock(), zone())

        val romCache = HashMap<Long, PulledGameRef>()
        val resolve: suspend (Long) -> PulledGameRef = { romId -> romCache.getOrPut(romId) { resolveGame(api, romId) } }
        val tally = Tally()
        try {
            if (full) {
                pullEverything(api, thisDeviceId, ownerUserId, cutoffs, floor, resolve, tally)
            } else {
                pullKnownDevices(api, ownerUserId, cutoffs, floor, resolve, tally)
            }
        } catch (e: Stopped) {
            return Summary(tally.added, tally.devices, e.reason)
        }
        syncPreferencesRepository.setRommPlaySessionLastPull(clock())
        if (full) {
            startupPullDone = true
            lastFullPullAt = clock()
        }
        Logger.info(TAG, "run: full=$full added=${tally.added} devices=${tally.devices} floor=$floor")
        return Summary(tally.added, tally.devices)
    }

    private class Tally(var added: Int = 0, var devices: Int = 0)

    private suspend fun pullEverything(
        api: RomMApi,
        thisDeviceId: String?,
        ownerUserId: Long,
        cutoffs: PlayRecordCutoffs,
        floor: Instant,
        resolve: suspend (Long) -> PulledGameRef,
        tally: Tally
    ) {
        val keepsStreams = connectionManager.getCapabilities().supportsStreaming
        val found = LinkedHashSet<String>()
        val firstSeen = mutableListOf<String>()
        readPages(api, deviceId = null, since = floor) { page ->
            page.filter { it.deviceId != thisDeviceId }.groupBy { it.deviceId }.forEach { (deviceId, rows) ->
                if (deviceId == null) {
                    if (keepsStreams) tally.added += insertMissing(rows, STREAMING_DEVICE, ownerUserId, cutoffs, resolve)
                    return@forEach
                }
                if (found.add(deviceId) &&
                    playSessionDao.getLatestRommStartForDevice(deviceId, ownerUserId) == null
                ) {
                    firstSeen += deviceId
                }
                tally.added += insertMissing(rows, deviceNamed(deviceId), ownerUserId, cutoffs, resolve)
            }
        }
        for (deviceId in firstSeen) {
            readPages(api, deviceId = deviceId, since = null) { page ->
                tally.added += insertMissing(page, deviceNamed(deviceId), ownerUserId, cutoffs, resolve)
            }
        }
        knownDevices.addAll(found)
        tally.devices = found.size
    }

    private suspend fun pullKnownDevices(
        api: RomMApi,
        ownerUserId: Long,
        cutoffs: PlayRecordCutoffs,
        floor: Instant,
        resolve: suspend (Long) -> PulledGameRef,
        tally: Tally
    ) {
        for (deviceId in knownDevices.toList()) {
            val since = playSessionDao.getLatestRommStartForDevice(deviceId, ownerUserId)
                ?.let { newestHeld -> maxOf(newestHeld, floor) }
                ?: floor
            readPages(api, deviceId = deviceId, since = since) { page ->
                tally.added += insertMissing(page, deviceNamed(deviceId), ownerUserId, cutoffs, resolve)
            }
            tally.devices++
        }
    }

    private suspend fun readPages(
        api: RomMApi,
        deviceId: String?,
        since: Instant?,
        onPage: suspend (List<RomMPlaySession>) -> Unit
    ) {
        var offset = 0
        while (true) {
            val page = try {
                val response = api.getPlaySessions(
                    deviceId = deviceId,
                    startAfter = since?.toString(),
                    limit = PAGE_SIZE,
                    offset = offset
                )
                if (!response.isSuccessful) throw Stopped("Play sessions returned ${response.code()}")
                response.body().orEmpty()
            } catch (e: Stopped) {
                throw e
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.error(TAG, "run: page failed | device=$deviceId offset=$offset", e)
                throw Stopped(e.message ?: "Network failure")
            }
            if (page.isEmpty()) return
            onPage(page)
            if (page.size < PAGE_SIZE) return
            offset += page.size
        }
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
        internal fun startOfLastMonth(now: Instant, zone: ZoneId): Instant =
            YearMonth.from(now.atZone(zone)).minusMonths(1).atDay(1).atStartOfDay(zone).toInstant()

        private fun deviceNamed(id: String) = RomMDevice(
            id = id,
            name = null,
            platform = null,
            client = null,
            clientVersion = null
        )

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
