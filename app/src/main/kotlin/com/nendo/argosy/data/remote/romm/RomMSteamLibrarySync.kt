package com.nendo.argosy.data.remote.romm

import com.nendo.argosy.data.local.dao.RommSteamGameDao
import com.nendo.argosy.data.local.entity.RommSteamGameEntity
import com.nendo.argosy.util.Logger
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The library pass for RomM games without a file that carry a Steam app id. They land in
 * `romm_steam_games`, never in `games`, and run whatever the platform sync toggles say.
 */
@Singleton
class RomMSteamLibrarySync @Inject constructor(
    private val apiClient: RomMApiClient,
    private val steamGameDao: RommSteamGameDao
) {
    /**
     * Mirrors the server's Steam records into [ownerUserId]'s `romm_steam_games` rows, one per
     * Steam app id with a physical game first, and returns every game without a file the listing
     * held. Returns null and changes nothing when the server lacks physical games or any page of
     * the listing fails.
     */
    suspend fun pull(api: RomMApi, ownerUserId: Long): List<RomMRom>? {
        if (!apiClient.getCapabilities().supportsPhysicalGames) {
            Logger.debug(TAG, "pull: server has no physical games; skipped")
            return null
        }
        val listed = fetchAll(api) ?: return null
        val records = listed.filter { it.steamId != null }.sortedByDescending { it.isPhysical }.distinctBy { it.steamId }
        val stored = steamGameDao.getAll(ownerUserId).associateBy { it.rommId }
        for (rom in records) {
            val appId = rom.steamId ?: continue
            val kept = stored[rom.id]?.takeIf { it.steamAppId == appId }
            steamGameDao.put(
                RommSteamGameEntity(
                    ownerUserId = ownerUserId,
                    rommId = rom.id,
                    steamAppId = appId,
                    name = rom.name,
                    rommPlatformId = rom.platformId,
                    lastBackupChangeNumber = kept?.lastBackupChangeNumber
                )
            )
        }
        val gone = stored.keys - records.map { it.id }.toSet()
        if (gone.isNotEmpty()) steamGameDao.deleteByRommIds(ownerUserId, gone)
        Logger.info(TAG, "pull: ${records.size} Steam records, ${gone.size} removed")
        return listed
    }

    private suspend fun fetchAll(api: RomMApi): List<RomMRom>? {
        val roms = mutableListOf<RomMRom>()
        var offset = 0
        while (true) {
            val response = api.getRoms(apiClient.buildSteamRecordsQueryParams(PAGE_SIZE, offset))
            if (!response.isSuccessful) {
                Logger.warn(TAG, "pull: listing answered ${response.code()}; keeping stored records")
                return null
            }
            val page = response.body() ?: return null
            roms += page.items.filter { it.isListingOnly }
            if (page.items.size < PAGE_SIZE) break
            val total = page.total
            offset += page.items.size
            if (total != null && offset >= total) break
        }
        return roms
    }

    private companion object {
        const val TAG = "RomMSteamLibrarySync"
        const val PAGE_SIZE = 100
    }
}
