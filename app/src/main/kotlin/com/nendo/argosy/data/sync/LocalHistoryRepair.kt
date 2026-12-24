package com.nendo.argosy.data.sync

import android.content.Context
import com.nendo.argosy.data.local.dao.SaveCacheDao
import com.nendo.argosy.data.local.dao.SaveOwnershipDao
import com.nendo.argosy.data.local.dao.StateCacheDao
import com.nendo.argosy.data.local.dao.StateOwnershipDao
import com.nendo.argosy.data.local.entity.SaveCacheEntity
import com.nendo.argosy.data.local.entity.StateCacheEntity
import com.nendo.argosy.util.AppPaths
import com.nendo.argosy.util.Logger
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "LocalHistoryRepair"

data class LocalHistoryRepairResult(
    val savesMoved: Int,
    val savesKeptOwned: Int,
    val statesMoved: Int,
    val statesKeptOwned: Int,
    val statesSuperseded: Int,
    val ownershipReleased: Int,
    val saveFlagsCleared: Int,
    val stateFlagsCleared: Int
)

/**
 * Moves every account-owned cache row of a game that is not server-backed to the device: copy,
 * verify, repoint the row, then delete the account-scoped copy. A row any step fails for stays
 * owned. Idempotent.
 */
@Singleton
class LocalHistoryRepair @Inject constructor(
    @ApplicationContext private val context: Context,
    private val saveCacheDao: SaveCacheDao,
    private val stateCacheDao: StateCacheDao,
    private val saveOwnershipDao: SaveOwnershipDao,
    private val stateOwnershipDao: StateOwnershipDao
) {
    private val mutex = Mutex()

    private val saveRoot: File get() = AppPaths.saveCacheDir(context.filesDir)
    private val stateRoot: File get() = AppPaths.stateCacheDir(context.filesDir)

    suspend fun run(): LocalHistoryRepairResult = mutex.withLock {
        withContext(Dispatchers.IO) {
            var savesMoved = 0
            var savesKept = 0
            val touched = mutableSetOf<SaveVersion>()
            for (row in saveCacheDao.getOwnedLocalRows()) {
                if (moveSave(row)) {
                    savesMoved++
                    touched += SaveVersionKeys.ofRecord(row.gameId, row.romFileId)
                } else {
                    savesKept++
                }
            }
            touched.forEach { settleActive(it) }

            var statesMoved = 0
            var statesKept = 0
            var statesSuperseded = 0
            for (row in stateCacheDao.getOwnedLocalRows()) {
                when (moveState(row)) {
                    StateMove.MOVED -> statesMoved++
                    StateMove.SUPERSEDED -> statesSuperseded++
                    StateMove.KEPT -> statesKept++
                }
            }

            val released = saveOwnershipDao.releaseLocalToDevice() + stateOwnershipDao.releaseLocalToDevice()
            val saveFlags = saveCacheDao.clearDirtyFlagsOffServer()
            val stateFlags = stateCacheDao.clearPendingOffServer()

            LocalHistoryRepairResult(
                savesMoved = savesMoved,
                savesKeptOwned = savesKept,
                statesMoved = statesMoved,
                statesKeptOwned = statesKept,
                statesSuperseded = statesSuperseded,
                ownershipReleased = released,
                saveFlagsCleared = saveFlags,
                stateFlagsCleared = stateFlags
            ).also { result ->
                if (result != NOTHING_DONE) Logger.info(TAG, "Local history repaired | $result")
            }
        }
    }

    private suspend fun moveSave(row: SaveCacheEntity): Boolean {
        val owner = row.ownerUserId ?: return false
        if (!row.cachePath.startsWith(AppPaths.ownerCacheSegment(owner))) {
            return saveCacheDao.moveToDeviceScope(row.id, row.cachePath) > 0
        }
        val target = deviceScopedPath(saveRoot, row.cachePath, owner) ?: return false
        val copy = copyVerified(saveRoot, row.cachePath, target) ?: return false
        if (saveCacheDao.moveToDeviceScope(row.id, target) == 0) {
            undoCopy(saveRoot, target, copy)
            return false
        }
        deleteWithEmptyParent(File(saveRoot, row.cachePath))
        return true
    }

    private suspend fun settleActive(version: SaveVersion) {
        val (gameId, romFileId) = version
        val active = saveCacheDao.getByGameAndOwner(gameId, romFileId, null).filter { it.isActive }
        if (active.size <= 1) return
        val keep = active.maxBy { it.cachedAt }
        saveCacheDao.setActiveRow(gameId, romFileId, null, keep.id)
    }

    private enum class StateMove { MOVED, SUPERSEDED, KEPT }

    private suspend fun moveState(row: StateCacheEntity): StateMove {
        val owner = row.ownerUserId ?: return StateMove.KEPT
        val rivals = stateCacheDao.getDeviceScopedSlotRows(
            row.gameId, row.romFileId, row.emulatorId, row.slotNumber, row.channelName, row.coreId, excludeId = row.id
        )
        val newestRival = rivals.maxByOrNull { it.cachedAt }
        if (newestRival != null && newestRival.cachedAt.isAfter(row.cachedAt)) {
            deleteStateRow(row)
            return StateMove.SUPERSEDED
        }

        val segment = AppPaths.ownerCacheSegment(owner)
        if (!row.cachePath.startsWith(segment) && row.screenshotPath?.startsWith(segment) != true) {
            if (stateCacheDao.moveToDeviceScope(row.id, row.cachePath, row.screenshotPath) == 0) return StateMove.KEPT
            rivals.forEach { deleteStateRow(it, setOfNotNull(row.cachePath, row.screenshotPath)) }
            return StateMove.MOVED
        }
        val target = deviceScopedPath(stateRoot, row.cachePath, owner) ?: return StateMove.KEPT
        val copy = copyVerified(stateRoot, row.cachePath, target) ?: return StateMove.KEPT
        val shot = row.screenshotPath?.takeIf { File(stateRoot, it).isFile }
        val shotTarget = shot?.let { deviceScopedPath(stateRoot, it, owner) }
        val shotCopy = if (shot != null && shotTarget != null) copyVerified(stateRoot, shot, shotTarget) else null
        if (shot != null && shotCopy == null) {
            undoCopy(stateRoot, target, copy)
            return StateMove.KEPT
        }
        val movedShot = shotTarget.takeIf { shotCopy != null }
        if (stateCacheDao.moveToDeviceScope(row.id, target, movedShot) == 0) {
            undoCopy(stateRoot, target, copy)
            movedShot?.let { undoCopy(stateRoot, it, shotCopy) }
            return StateMove.KEPT
        }
        deleteWithEmptyParent(File(stateRoot, row.cachePath))
        shot?.let { deleteWithEmptyParent(File(stateRoot, it)) }
        val kept = setOfNotNull(target, movedShot)
        rivals.forEach { deleteStateRow(it, kept) }
        return StateMove.MOVED
    }

    private suspend fun deleteStateRow(row: StateCacheEntity, kept: Set<String> = emptySet()) {
        stateCacheDao.deleteById(row.id)
        listOfNotNull(row.cachePath, row.screenshotPath)
            .filterNot { it in kept }
            .forEach { deleteWithEmptyParent(File(stateRoot, it)) }
    }

    private fun deviceScopedPath(root: File, cachePath: String, owner: Long): String? {
        val segment = AppPaths.ownerCacheSegment(owner)
        if (!cachePath.startsWith(segment)) return null
        val stripped = cachePath.removePrefix(segment)
        val source = File(root, cachePath)
        val candidate = File(root, stripped)
        if (!candidate.exists() || sameBytes(source, candidate)) return stripped
        val parent = stripped.substringBeforeLast('/', "")
        val name = stripped.substringAfterLast('/')
        val moved = if (parent.isEmpty()) "${MOVED_DIR_PREFIX}$owner/$name" else "$parent/${MOVED_DIR_PREFIX}$owner/$name"
        return moved.takeIf { !File(root, it).exists() || sameBytes(source, File(root, it)) }
    }

    private enum class Copy { CREATED, ALREADY_THERE }

    private fun copyVerified(root: File, from: String, to: String): Copy? {
        val source = File(root, from)
        val target = File(root, to)
        if (!source.isFile) return null
        if (target.exists()) return Copy.ALREADY_THERE.takeIf { sameBytes(source, target) }
        return try {
            target.parentFile?.mkdirs()
            source.copyTo(target)
            if (sameBytes(source, target)) {
                Copy.CREATED
            } else {
                target.delete()
                Logger.warn(TAG, "Copy of $from did not verify; leaving it where it is")
                null
            }
        } catch (e: IOException) {
            target.delete()
            Logger.warn(TAG, "Could not copy $from to $to: ${e.message}")
            null
        }
    }

    private fun undoCopy(root: File, path: String, copy: Copy?) {
        if (copy == Copy.CREATED) File(root, path).delete()
    }

    private fun sameBytes(a: File, b: File): Boolean =
        a.isFile && b.isFile && a.length() == b.length() && digest(a).contentEquals(digest(b))

    private fun digest(file: File): ByteArray {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                md.update(buffer, 0, read)
            }
        }
        return md.digest()
    }

    private fun deleteWithEmptyParent(file: File) {
        file.delete()
        file.parentFile?.takeIf { it.listFiles()?.isEmpty() == true }?.delete()
    }

    private companion object {
        const val BUFFER_SIZE = 8192
        const val MOVED_DIR_PREFIX = "from_u"
        val NOTHING_DONE = LocalHistoryRepairResult(0, 0, 0, 0, 0, 0, 0, 0)
    }
}
