package com.nendo.argosy.data.netplay

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.GameFileDao
import com.nendo.argosy.data.local.dao.PlatformDao
import com.nendo.argosy.data.social.NetplaySession
import com.nendo.argosy.libretro.LibretroCoreManager
import com.nendo.argosy.libretro.LibretroCoreRegistry
import com.nendo.argosy.libretro.NetplayCoreResolution
import com.nendo.argosy.libretro.NetplaySupportLevel
import com.nendo.argosy.libretro.linkplay.LinkCore
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

sealed class NetplayPreflightResult {
    data class Joinable(
        val localFilePath: String,
        val resolvedCorePath: String? = null,
        val gameId: Long,
        val variantFileId: Long? = null
    ) : NetplayPreflightResult()
    data object RomNotFound : NetplayPreflightResult()
    data object RomVersionMismatch : NetplayPreflightResult()
    data object CoreVersionMismatch : NetplayPreflightResult()
    data object CoreNotSupported : NetplayPreflightResult()
}

sealed class CoreResolveResult {
    data class Ready(val corePath: String) : CoreResolveResult()
    data class NeedsDownload(val coreId: String) : CoreResolveResult()
    data object Unsupported : CoreResolveResult()
    data object VersionMismatch : CoreResolveResult()
}

sealed class GameVerifyResult {
    data class Matched(
        val gameId: Long,
        val localPath: String,
        val variantFileId: Long? = null
    ) : GameVerifyResult()
    data class NoMatch(val gameId: Long) : GameVerifyResult()
    data class NeedsDownload(val gameId: Long) : GameVerifyResult()
}

interface RomHashProvider {
    fun computeRomHashPrefix(file: File): String?
    fun romSize(file: File): Long? = RomHashComputer.romSize(file)
}

interface CoreHashLookup {
    fun hashForCoreId(coreId: String): String?
}

@Singleton
class NetplayPreflightChecker(
    private val gameDao: GameDao,
    private val gameFileDao: GameFileDao,
    private val coreHashLookup: CoreHashLookup,
    private val romHashProvider: RomHashProvider,
    private val coreRegistry: CoreRegistryAdapter,
    private val coreManager: LibretroCoreManager? = null,
    private val platformDao: PlatformDao? = null
) {
    @Inject constructor(
        gameDao: GameDao,
        gameFileDao: GameFileDao,
        netplayCoreHashLookup: NetplayCoreHashLookup,
        libretroCoreManager: LibretroCoreManager,
        platformDao: PlatformDao
    ) : this(
        gameDao = gameDao,
        gameFileDao = gameFileDao,
        coreHashLookup = netplayCoreHashLookup,
        romHashProvider = DefaultRomHashProvider,
        coreRegistry = DefaultCoreRegistryAdapter,
        coreManager = libretroCoreManager,
        platformDao = platformDao
    )

    private val roms = NetplayRomSearch(gameFileDao, romHashProvider)

    suspend fun check(session: NetplaySession): NetplayPreflightResult {
        android.util.Log.d("NetplayPreflight", "check: coreId=${session.coreId} igdbId=${session.gameIgdbId} romHash=${session.romHashPrefix} coreHash=${session.coreHash}")
        val coreInfo = coreRegistry.findCore(session.coreId)
            ?: run { android.util.Log.d("NetplayPreflight", "FAIL: core not found"); return NetplayPreflightResult.CoreNotSupported }
        if (!coreInfo.isPlayableIn(session)) {
            android.util.Log.d("NetplayPreflight", "FAIL: core not supported for netplay"); return NetplayPreflightResult.CoreNotSupported
        }

        val found = findRomStep(session)
        android.util.Log.d("NetplayPreflight", "rom search: ${(found as? RomSearchResult.Found)?.let { "game ${it.game.id}" } ?: found}")
        return when (found) {
            is RomSearchResult.Found -> resolveCore(session, found)
            RomSearchResult.OtherVersion -> NetplayPreflightResult.RomVersionMismatch
            RomSearchResult.NotFound -> NetplayPreflightResult.RomNotFound
        }
    }

    /**
     * The local game that holds the room's ROM, whatever it is called here. With [romSize] only files
     * of that size count.
     */
    suspend fun findRomStep(session: NetplaySession, romSize: Long? = null): RomSearchResult {
        val coreInfo = coreRegistry.findCore(session.coreId) ?: return RomSearchResult.NotFound
        val wanted = WantedRom(session.romHashPrefix, session.gameTitle, session.gameIgdbId?.toLong(), romSize)
        return roms.find(wanted, coreInfo::supportsPlatform)
    }

    private fun CoreDescriptor.isPlayableIn(session: NetplaySession): Boolean =
        if (session.entry?.isLink == true) LinkCore.of(coreId) != null else netplaySupport == NetplaySupportLevel.SUPPORTED

    suspend fun resolveCoreStep(session: NetplaySession): CoreResolveResult {
        val coreInfo = coreRegistry.findCore(session.coreId) ?: return CoreResolveResult.Unsupported
        if (!coreInfo.isPlayableIn(session)) return CoreResolveResult.Unsupported
        if (coreManager == null) return CoreResolveResult.Ready("")
        val hash = session.coreHash
        if (hash.isNullOrEmpty()) {
            return coreManager.getCorePathForCoreId(session.coreId)?.let(CoreResolveResult::Ready)
                ?: CoreResolveResult.NeedsDownload(session.coreId)
        }
        return when (val resolution = coreManager.resolveNetplayCorePath(session.coreId, hash)) {
            is NetplayCoreResolution.Matched -> CoreResolveResult.Ready(resolution.corePath)
            is NetplayCoreResolution.Updated -> CoreResolveResult.Ready(resolution.corePath)
            is NetplayCoreResolution.CompatFound -> CoreResolveResult.Ready(resolution.corePath)
            NetplayCoreResolution.Unresolvable -> CoreResolveResult.VersionMismatch
        }
    }

    /**
     * Games to offer when [findRomStep] finds nothing, to download or to try another version of.
     */
    suspend fun findCandidatesStep(session: NetplaySession): List<com.nendo.argosy.data.local.entity.GameEntity> {
        val igdbId = session.gameIgdbId?.toLong() ?: return emptyList()
        val coreInfo = coreRegistry.findCore(session.coreId) ?: return emptyList()
        val candidates = gameDao.getAllByIgdbId(igdbId)
        return candidates.filter { game ->
            val platform = platformDao?.getById(game.platformId)
            val visible = platform?.isVisible != false
            val syncEnabled = platform?.syncEnabled != false
            val platformSupported = game.platformSlug.isEmpty() || coreInfo.supportsPlatform(game.platformSlug)
            visible && syncEnabled && platformSupported
        }
    }

    suspend fun verifyGameStep(
        game: com.nendo.argosy.data.local.entity.GameEntity,
        expectedHashPrefix: String?
    ): GameVerifyResult {
        if (expectedHashPrefix.isNullOrEmpty()) {
            val legacyPath = game.localPath
            if (!legacyPath.isNullOrEmpty() && File(legacyPath).exists()) {
                return GameVerifyResult.Matched(game.id, legacyPath)
            }
            return GameVerifyResult.NeedsDownload(game.id)
        }

        val files = gameFileDao.getFilesForGame(game.id).filter { !it.localPath.isNullOrEmpty() }
        for (file in files) {
            val localPath = file.localPath ?: continue
            val existing = file.romHashPrefix
            val hash = existing ?: run {
                val computed = romHashProvider.computeRomHashPrefix(File(localPath)) ?: return@run null
                gameFileDao.updateRomHashPrefix(file.id, computed)
                computed
            } ?: continue
            if (hash.equals(expectedHashPrefix, ignoreCase = true)) {
                return GameVerifyResult.Matched(game.id, localPath, file.launchIdIn(game))
            }
        }

        if (files.isEmpty() && !game.localPath.isNullOrEmpty()) {
            val legacyFile = File(game.localPath!!)
            if (legacyFile.exists()) {
                val hash = romHashProvider.computeRomHashPrefix(legacyFile)
                if (hash != null && hash.equals(expectedHashPrefix, ignoreCase = true)) {
                    return GameVerifyResult.Matched(game.id, game.localPath!!)
                }
            } else {
                return GameVerifyResult.NeedsDownload(game.id)
            }
        }

        if (files.isEmpty() && game.localPath.isNullOrEmpty()) {
            return GameVerifyResult.NeedsDownload(game.id)
        }

        return GameVerifyResult.NoMatch(game.id)
    }

    private suspend fun resolveCore(session: NetplaySession, rom: RomSearchResult.Found): NetplayPreflightResult {
        fun joinableWith(corePath: String?) = NetplayPreflightResult.Joinable(rom.path, corePath, rom.game.id, rom.variantFileId)
        if (coreManager == null || session.coreHash.isNullOrEmpty()) return joinableWith(null)
        return when (val resolution = coreManager.resolveNetplayCorePath(session.coreId, session.coreHash)) {
            is NetplayCoreResolution.Matched -> joinableWith(resolution.corePath)
            is NetplayCoreResolution.Updated -> joinableWith(resolution.corePath)
            is NetplayCoreResolution.CompatFound -> joinableWith(resolution.corePath)
            NetplayCoreResolution.Unresolvable -> NetplayPreflightResult.CoreVersionMismatch
        }
    }
}

interface CoreRegistryAdapter {
    fun findCore(coreId: String): CoreDescriptor?
}

data class CoreDescriptor(
    val coreId: String,
    val netplaySupport: NetplaySupportLevel,
    val supportedPlatforms: Set<String>
) {
    fun supportsPlatform(platformSlug: String): Boolean {
        val canonical = com.nendo.argosy.data.platform.PlatformDefinitions.getCanonicalSlug(platformSlug)
        return supportedPlatforms.any {
            val coreCanonical = com.nendo.argosy.data.platform.PlatformDefinitions.getCanonicalSlug(it)
            coreCanonical.equals(canonical, ignoreCase = true)
        }
    }
}

object DefaultCoreRegistryAdapter : CoreRegistryAdapter {
    override fun findCore(coreId: String): CoreDescriptor? {
        val info = LibretroCoreRegistry.getCoreById(coreId) ?: return null
        return CoreDescriptor(
            coreId = info.coreId,
            netplaySupport = info.netplaySupport,
            supportedPlatforms = info.platforms
        )
    }
}

object DefaultRomHashProvider : RomHashProvider {
    override fun computeRomHashPrefix(file: File): String? =
        RomHashComputer.computeRomHashPrefix(file)
}

@Singleton
class NetplayCoreHashLookup @Inject constructor(
    private val libretroCoreManager: LibretroCoreManager,
    private val coreHashCache: CoreHashCache
) : CoreHashLookup {
    override fun hashForCoreId(coreId: String): String? {
        val path = libretroCoreManager.getCorePathForCoreId(coreId) ?: return null
        return coreHashCache.getHashForCore(path)
    }
}
