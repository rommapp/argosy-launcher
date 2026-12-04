package com.nendo.argosy.data.metadata

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.LocalFileRow
import com.nendo.argosy.data.repository.PlatformGameCounts
import com.nendo.argosy.data.storage.FileAccessLayer
import com.nendo.argosy.data.storage.StorageVolumeHealth
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One pass worth of file verdicts. [isGenuinelyAbsent] is true only for a missing file on a volume
 * that answers as mounted and listable.
 */
interface LocalPathProbe {
    fun isFolderReadable(path: String): Boolean
    fun exists(path: String): Boolean
    fun isGenuinelyAbsent(path: String): Boolean
}

interface LocalFileRows {
    suspend fun all(): List<LocalFileRow>
    suspend fun setFilePresent(rows: List<LocalFileRow>, present: Boolean)
}

/**
 * Flags `LOCAL_ONLY` games whose file is gone through `games.hasFileOnDisk` and clears the flag
 * when the file is back at its path. Writes nothing when the rom folder cannot be read or when
 * every local game comes up missing.
 */
@Singleton
class LocalFileAudit internal constructor(
    private val rows: LocalFileRows,
    private val newProbe: () -> LocalPathProbe,
    private val fileDispatcher: CoroutineDispatcher
) {
    @Inject constructor(
        gameDao: GameDao,
        counts: PlatformGameCounts,
        volumeHealth: StorageVolumeHealth,
        fileAccessLayer: FileAccessLayer
    ) : this(
        RoomLocalFileRows(gameDao, counts),
        { VolumeLocalPathProbe(volumeHealth, fileAccessLayer) },
        Dispatchers.IO
    )

    private class Verdicts(val present: List<LocalFileRow>, val absent: List<LocalFileRow>, val total: Int)

    suspend fun check(romFolder: String): MissingCheckResult {
        val verdicts = withContext(fileDispatcher) { verdicts(romFolder) }
            ?: return MissingCheckResult(MissingCheckOutcome.FOLDER_UNREACHABLE)
        if (verdicts.total > 0 && verdicts.absent.size == verdicts.total) {
            return MissingCheckResult(MissingCheckOutcome.ALL_MISSING)
        }
        val toFlag = verdicts.absent.filter { it.hasFileOnDisk }
        val toRestore = verdicts.present.filter { !it.hasFileOnDisk }
        if (toFlag.isNotEmpty()) rows.setFilePresent(toFlag, present = false)
        if (toRestore.isNotEmpty()) rows.setFilePresent(toRestore, present = true)
        return MissingCheckResult(MissingCheckOutcome.CHECKED, flagged = toFlag.size, restored = toRestore.size)
    }

    private suspend fun verdicts(romFolder: String): Verdicts? {
        val probe = newProbe()
        if (!probe.isFolderReadable(romFolder)) return null
        val games = rows.all()
        val present = mutableListOf<LocalFileRow>()
        val absent = mutableListOf<LocalFileRow>()
        games.forEach { row ->
            val path = row.localPath
            when {
                path == null -> absent += row
                probe.exists(path) -> present += row
                probe.isGenuinelyAbsent(path) -> absent += row
            }
        }
        return Verdicts(present, absent, games.size)
    }
}

private class RoomLocalFileRows(
    private val gameDao: GameDao,
    private val counts: PlatformGameCounts
) : LocalFileRows {
    override suspend fun all(): List<LocalFileRow> = withContext(Dispatchers.IO) { gameDao.getLocalFileRows() }

    override suspend fun setFilePresent(rows: List<LocalFileRow>, present: Boolean) {
        withContext(Dispatchers.IO) {
            rows.map { it.id }.chunked(ID_CHUNK).forEach { gameDao.setLocalFilePresent(it, present) }
        }
        counts.refresh(rows.map { it.platformId }.toSet())
    }

    private companion object {
        const val ID_CHUNK = 500
    }
}

private class VolumeLocalPathProbe(
    volumeHealth: StorageVolumeHealth,
    private val fileAccessLayer: FileAccessLayer
) : LocalPathProbe {
    private val probe = volumeHealth.newProbe()

    override fun isFolderReadable(path: String): Boolean =
        probe.isVolumeReadable(path) && fileAccessLayer.isDirectory(path)

    override fun exists(path: String): Boolean = fileAccessLayer.exists(path)

    override fun isGenuinelyAbsent(path: String): Boolean = probe.isGenuinelyAbsent(path)
}
