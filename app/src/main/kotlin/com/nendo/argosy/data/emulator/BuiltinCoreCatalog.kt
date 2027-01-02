package com.nendo.argosy.data.emulator

import com.nendo.argosy.data.local.dao.CoreVersionDao
import com.nendo.argosy.data.local.dao.CoreVersionHistoryDao
import com.nendo.argosy.data.local.entity.CoreVersionEntity
import com.nendo.argosy.data.local.entity.CoreVersionHistoryEntity
import com.nendo.argosy.data.repository.PlatformRepository
import com.nendo.argosy.libretro.InstalledCores
import com.nendo.argosy.libretro.LibretroCoreManager
import com.nendo.argosy.libretro.LibretroCoreRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import javax.inject.Inject

/**
 * A downloaded build of a core. [version] is the server's date stamp or a release name, [newer] the
 * build an update would bring, and [skipped] the one the player went back from. [keptBytes] is what
 * all the kept copies take, a copy of the installed build included.
 */
data class DownloadedCore(
    val info: LibretroCoreRegistry.CoreInfo,
    val sizeBytes: Long,
    val version: String? = null,
    val newer: String? = null,
    val skipped: String? = null,
    val isDamaged: Boolean = false,
    val older: List<CoreVersionHistoryEntity> = emptyList(),
    val keptBytes: Long = 0L
) {
    val totalBytes: Long get() = sizeBytes + keptBytes
}

data class PlatformCores(
    val platform: CorePlatform,
    val name: String,
    val cores: List<LibretroCoreRegistry.CoreInfo>,
    val inUseId: String?,
    val defaultId: String?,
    val isPicked: Boolean = false,
    val missingBios: Map<String, MissingBios> = emptyMap()
) {
    val inUse: LibretroCoreRegistry.CoreInfo? get() = cores.find { it.coreId == inUseId }
}

data class BuiltinCores(
    val platforms: List<PlatformCores> = emptyList(),
    val downloaded: List<DownloadedCore> = emptyList(),
    val installedIds: Set<String> = emptySet(),
    val lastCheckedAt: Instant? = null
) {
    val updates: List<DownloadedCore> get() = downloaded.filter { it.newer != null }

    fun downloadedCore(coreId: String): DownloadedCore? = downloaded.find { it.info.coreId == coreId }

    fun platformsUsing(coreId: String): List<PlatformCores> = platforms.filter { it.inUseId == coreId }
}

/**
 * Reads which built-in cores are downloaded and which one each platform uses.
 */
class BuiltinCoreCatalog @Inject constructor(
    private val platforms: PlatformRepository,
    private val resolver: BuiltinCoreResolver,
    private val biosFiles: BuiltinBiosFiles,
    private val installedCores: InstalledCores,
    private val coreVersionDao: CoreVersionDao,
    private val coreVersionHistoryDao: CoreVersionHistoryDao
) {
    suspend fun load(): BuiltinCores = withContext(Dispatchers.IO) {
        val versions = coreVersionDao.getAll().associateBy { it.coreId }
        val history = coreVersionHistoryDao.getAll().groupBy { it.coreId }
        val downloaded = installedCores.downloaded()
            .map { it.asDownloaded(versions[it.coreId], history[it.coreId].orEmpty()) }
            .sortedBy { it.info.displayName.lowercase() }
        BuiltinCores(
            platforms = platforms.getSyncEnabledPlatforms()
                .filter { LibretroCoreRegistry.isPlatformSupported(it.slug) }
                .distinctBy { it.slug }
                .map { coresOf(CorePlatform(it.id, it.slug), it.name) },
            downloaded = downloaded,
            installedIds = installedCores.all().map { it.coreId }.toSet(),
            lastCheckedAt = downloaded.mapNotNull { versions[it.info.coreId]?.lastCheckedAt }.maxOrNull()
        )
    }

    private fun LibretroCoreRegistry.CoreInfo.asDownloaded(
        row: CoreVersionEntity?,
        history: List<CoreVersionHistoryEntity>
    ) = DownloadedCore(
        info = this,
        sizeBytes = installedCores.fileOf(this).length(),
        version = row?.installedVersion,
        newer = row?.let { LibretroCoreManager.pendingUpdateOf(it)?.latestVersion },
        skipped = row?.blockedVersion?.takeIf { it != row.installedVersion },
        isDamaged = row?.corrupt == true,
        older = history.filter { it.version != row?.installedVersion },
        keptBytes = history.sumOf { it.size }
    )

    private suspend fun coresOf(platform: CorePlatform, name: String): PlatformCores {
        val cores = LibretroCoreRegistry.getCoresForPlatform(platform.slug)
        val resolution = resolver.resolve(gameId = null, platform.id, platform.slug)
        return PlatformCores(
            platform = platform,
            name = name,
            cores = cores,
            inUseId = resolution.coreId,
            defaultId = resolver.defaultCoreFor(platform.slug)?.coreId,
            isPicked = resolution.isPicked,
            missingBios = cores.mapNotNull { core -> biosFiles.missingFor(platform.slug, core)?.let { core.coreId to it } }.toMap()
        )
    }
}
