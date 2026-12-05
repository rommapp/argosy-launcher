package com.nendo.argosy.data.remote.romm

import com.nendo.argosy.data.local.dao.RommSteamGameDao
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.local.entity.RommSteamGameEntity
import com.nendo.argosy.data.model.GameSource
import com.nendo.argosy.data.steam.SteamAuthManager
import com.nendo.argosy.util.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Gives each installed Steam game that has no `romm_steam_games` record a physical RomM record on
 * the `win` platform keyed by its Steam app id, and stores that record. A physical game on `win`
 * with the Steam game's exact name and no Steam id is claimed. The record is stored once the
 * server holds the game, before its Steam id is set. Runs only while RomM is connected and a Steam
 * account is signed in; a request made while one is running is dropped.
 */
@Singleton
class RomMSteamRecords @Inject constructor(
    private val connectionManager: RomMConnectionManager,
    private val apiClient: RomMApiClient,
    private val steamGameDao: RommSteamGameDao,
    private val steamAuthManager: SteamAuthManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val running = Mutex()

    fun request(games: List<GameEntity>) {
        if (games.isEmpty()) return
        scope.launch { ensure(games) }
    }

    suspend fun ensure(games: List<GameEntity>) = withContext(Dispatchers.IO) {
        if (!running.tryLock()) return@withContext
        try {
            val api = connectionManager.getApi()
                ?.takeIf { connectionManager.isConnected() && steamAuthManager.getActiveAccount() != null }
                ?: return@withContext
            val winPlatform = WinPlatform(api)
            for (game in games) {
                if (game.source != GameSource.STEAM) continue
                val appId = game.steamAppId ?: continue
                if (steamGameDao.getBySteamAppId(appId) != null) continue
                try {
                    ensureOne(api, appId, game.title, winPlatform)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Logger.warn(TAG, "ensure: ${game.title} ($appId) left for the next scan: ${e.message}")
                }
            }
        } finally {
            running.unlock()
        }
    }

    private suspend fun ensureOne(api: RomMApi, appId: Long, title: String, winPlatform: WinPlatform) {
        when (val found = lookup(api, appId)) {
            Lookup.Failed -> Unit
            is Lookup.Found -> if (found.rom.isPhysical) {
                record(found.rom, appId)
            } else {
                Logger.warn(TAG, "ensure: rom ${found.rom.id} carries Steam app $appId but is not a physical game")
            }
            Lookup.Missing -> {
                val platformId = winPlatform.id() ?: return
                val rom = findByName(api, platformId, title) ?: create(api, platformId, appId, title) ?: return
                claim(api, rom, appId)
            }
        }
    }

    private sealed interface Lookup {
        data class Found(val rom: RomMRom) : Lookup
        data object Missing : Lookup
        data object Failed : Lookup
    }

    private suspend fun lookup(api: RomMApi, appId: Long): Lookup {
        val response = api.getRomBySteamId(appId)
        return when {
            response.isSuccessful -> response.body()?.let { Lookup.Found(it) } ?: Lookup.Failed
            response.code() == HTTP_NOT_FOUND -> Lookup.Missing
            else -> {
                Logger.warn(TAG, "lookup: Steam app $appId answered ${response.code()}")
                Lookup.Failed
            }
        }
    }

    private suspend fun create(api: RomMApi, platformId: Long, appId: Long, title: String): RomMRom? {
        val response = api.createPhysicalRom(
            RomMPhysicalRomCreate(platformId, title, listOf(STEAM_METADATA_PROVIDER))
        )
        if (response.isSuccessful) return response.body()
        if (response.code() == HTTP_CONFLICT) {
            return findByName(api, platformId, title) ?: run {
                Logger.warn(TAG, "create: $title ($appId) already exists on $WIN_SLUG and no physical game by that name was found")
                null
            }
        }
        Logger.warn(TAG, "create: $title ($appId) answered ${response.code()}")
        return null
    }

    private suspend fun findByName(api: RomMApi, platformId: Long, title: String): RomMRom? {
        val response = api.getRoms(apiClient.buildPhysicalSearchQueryParams(platformId, title))
        val page = response.body()?.takeIf { response.isSuccessful } ?: run {
            Logger.warn(TAG, "findByName: search for $title answered ${response.code()}")
            return null
        }
        return page.items.firstOrNull { it.isPhysical && it.platformId == platformId && it.name == title }
    }

    private suspend fun claim(api: RomMApi, rom: RomMRom, appId: Long) {
        when (rom.steamId) {
            appId -> record(rom, appId)
            null -> {
                record(rom, appId)
                setSteamId(api, rom.id, appId)?.let { record(it, appId) }
            }
            else -> Logger.warn(TAG, "claim: rom ${rom.id} (${rom.name}) already carries Steam app ${rom.steamId}, not $appId")
        }
    }

    private suspend fun setSteamId(api: RomMApi, rommId: Long, appId: Long): RomMRom? {
        val response = api.setRomSteamId(rommId, appId.toString().toRequestBody(TEXT_PLAIN))
        return response.body()?.takeIf { response.isSuccessful } ?: run {
            Logger.warn(TAG, "setSteamId: rom $rommId answered ${response.code()}; the record waits for the next library pass")
            null
        }
    }

    private suspend fun record(rom: RomMRom, appId: Long) {
        steamGameDao.put(
            RommSteamGameEntity(
                rommId = rom.id,
                steamAppId = appId,
                name = rom.name,
                rommPlatformId = rom.platformId,
                lastBackupChangeNumber = steamGameDao.getBySteamAppId(appId)
                    ?.takeIf { it.rommId == rom.id }?.lastBackupChangeNumber
            )
        )
    }

    private class WinPlatform(private val api: RomMApi) {
        private var resolved = false
        private var platformId: Long? = null

        suspend fun id(): Long? {
            if (!resolved) {
                val platforms = api.getPlatforms().takeIf { it.isSuccessful }?.body() ?: return null
                platformId = platforms.firstOrNull { it.slug == WIN_SLUG }?.id
                resolved = true
                if (platformId == null) Logger.warn(TAG, "create: RomM has no $WIN_SLUG platform; no records made")
            }
            return platformId
        }
    }

    private companion object {
        const val TAG = "RomMSteamRecords"
        const val WIN_SLUG = "win"
        const val HTTP_NOT_FOUND = 404
        const val HTTP_CONFLICT = 409
        val TEXT_PLAIN = "text/plain".toMediaType()
    }
}
