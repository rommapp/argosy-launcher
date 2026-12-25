package com.nendo.argosy.data.sync.snapshot

import android.content.Context
import com.nendo.argosy.data.sync.SaveBytes
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.util.AppPaths
import com.nendo.argosy.util.Logger
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A game's save and states as they were on this device, held until RomM has them. [save] is null
 * when it was already synced. [parentSnapshotId] is the snapshot the device was on.
 */
data class HeldSnapshot(
    val ownerUserId: Long,
    val version: SaveVersion,
    val rommId: Long,
    val romPath: String?,
    val emulatorId: String,
    val channelName: String?,
    val parentSnapshotId: Long?,
    val isParentByChoice: Boolean,
    val isHardcore: Boolean,
    val save: SnapshotUnit?,
    val states: List<StatePart>
) {
    val gameId: Long get() = version.gameId
}

/**
 * Held snapshots on disk, the latest one per account and version of a game. A folder named by the
 * game alone holds the main file it names the path of. One over [LARGE_BYTES] expires [LARGE_LIFETIME] after it was
 * kept; the rest stay until [release].
 */
@Singleton
class HeldSnapshotStore @Inject constructor(@ApplicationContext private val context: Context) {
    private val root: File get() = AppPaths.stateCacheDir(context.filesDir)

    /**
     * Copies [held] here, replacing the one kept before it only once every file has landed.
     */
    @Synchronized
    fun keep(held: HeldSnapshot, now: Instant = Instant.now()): Boolean {
        val target = dirFor(held)
        val staging = File(target.parentFile, "${target.name}$STAGING_SUFFIX")
        staging.deleteRecursively()
        val isKept = runCatching {
            check(staging.mkdirs()) { "could not make ${staging.path}" }
            val save = held.save
            if (save != null) check(save.bytes.moveTo(File(staging, SAVE_FILE))) { "could not store the save" }
            held.states.forEachIndexed { index, state ->
                state.file.copyTo(File(staging, stateFile(index)))
                state.screenshot?.copyTo(File(staging, screenshotFile(index)))
            }
            File(staging, MANIFEST_FILE).writeText(manifestOf(held, now).toString())
            putInPlace(staging, target)
        }.onFailure { Logger.warn(TAG, "Snapshot of game ${held.gameId} was not kept: ${it.message}") }.isSuccess
        if (!isKept) staging.deleteRecursively()
        return isKept
    }

    /**
     * What is held for each version of [gameId].
     */
    @Synchronized
    fun heldOf(ownerUserId: Long, gameId: Long): List<HeldSnapshot> = dirsOf(ownerUserId, gameId).mapNotNull(::read)

    @Synchronized
    fun gamesOf(ownerUserId: Long): List<Long> =
        ownerDir(ownerUserId).listFiles().orEmpty().mapNotNull(::gameIdOf).distinct().sorted()

    /**
     * Drops [synced], unless a newer one was kept for that version in the meantime.
     */
    @Synchronized
    fun release(synced: HeldSnapshot) {
        dirsOf(synced.ownerUserId, synced.gameId)
            .filter { read(it)?.contents == synced.contents }
            .forEach { it.deleteRecursively() }
    }

    private val HeldSnapshot.contents: List<Any?>
        get() = listOf(
            version, channelName, parentSnapshotId, save?.contentHash, states.map { Triple(it.core, it.slot, it.hash) }
        )

    @Synchronized
    fun removeExpired(now: Instant = Instant.now()) {
        root.listFiles().orEmpty()
            .filter { AppPaths.isOwnerCacheDir(it.name) }
            .flatMap { File(it, HELD_DIR).listFiles().orEmpty().toList() }
            .filter { dir -> isExpired(dir, now) }
            .forEach { dir ->
                Logger.info(TAG, "Snapshot of game ${dir.name} is over the size limit and was kept long enough, removed unsynced")
                dir.deleteRecursively()
            }
    }

    private fun isExpired(dir: File, now: Instant): Boolean {
        val keptAt = manifestIn(dir)?.optLong(KEPT_AT)?.takeIf { it > 0 } ?: return false
        val size = dir.listFiles().orEmpty().sumOf { it.length() }
        return size > LARGE_BYTES && Duration.between(Instant.ofEpochMilli(keptAt), now) >= LARGE_LIFETIME
    }

    private fun ownerDir(ownerUserId: Long): File =
        File(root, "${AppPaths.ownerCacheSegment(ownerUserId)}$HELD_DIR").also(::finishInterruptedMoves)

    private fun finishInterruptedMoves(ownerDir: File) {
        ownerDir.listFiles().orEmpty().filter { it.name.endsWith(REPLACED_SUFFIX) }.forEach { replaced ->
            val target = File(ownerDir, replaced.name.removeSuffix(REPLACED_SUFFIX))
            if (target.exists()) replaced.deleteRecursively() else replaced.renameTo(target)
        }
    }

    private fun dirsOf(ownerUserId: Long, gameId: Long): List<File> =
        ownerDir(ownerUserId).listFiles().orEmpty()
            .filter { gameIdOf(it) == gameId }
            .sortedBy { it.name }

    private fun gameIdOf(dir: File): Long? =
        dir.name.takeUnless { it.endsWith(STAGING_SUFFIX) || it.endsWith(REPLACED_SUFFIX) }
            ?.let { SaveVersion.ofStorageName(it.substringBefore("_$OTHER_ROM_PREFIX")) }?.gameId

    private fun dirFor(held: HeldSnapshot): File {
        val gameName = SaveVersionKeys.mainOf(held.gameId).storageName
        val gameDir = File(ownerDir(held.ownerUserId), gameName)
        val isSameRom = held.romPath != null && read(gameDir)?.romPath == held.romPath
        if (isSameRom) return gameDir
        if (held.version.romFileId != SaveVersionKeys.MAIN_FILE) return File(gameDir.parentFile, held.version.storageName)
        return generateSequence(1) { it + 1 }
            .map { File(gameDir.parentFile, "${gameName}_$OTHER_ROM_PREFIX$it") }
            .let { others -> sequenceOf(gameDir) + others }
            .first { !it.exists() || read(it)?.romPath == held.romPath }
    }

    private fun stateFile(index: Int) = "state-$index"

    private fun screenshotFile(index: Int) = "state-$index.png"

    private fun manifestIn(dir: File): JSONObject? =
        File(dir, MANIFEST_FILE).takeIf { it.isFile }?.let { runCatching { JSONObject(it.readText()) }.getOrNull() }

    private fun manifestOf(held: HeldSnapshot, now: Instant) = JSONObject().apply {
        put(KEPT_AT, now.toEpochMilli())
        put("owner", held.ownerUserId)
        put("game", held.gameId)
        put("rom_file", held.version.romFileId)
        put("romm_id", held.rommId)
        putOpt("rom_path", held.romPath)
        put("emulator", held.emulatorId)
        putOpt("channel", held.channelName)
        putOpt("parent", held.parentSnapshotId)
        put("parent_by_choice", held.isParentByChoice)
        put("hardcore", held.isHardcore)
        held.save?.let { save ->
            put("save", JSONObject().apply {
                put("name", save.name)
                put("hash", save.contentHash)
                put("identity", save.identityHash)
                put("shape", save.shape)
                put("format", save.format)
            })
        }
        put("states", JSONArray().apply {
            held.states.forEach { state ->
                put(JSONObject().apply {
                    put("core", state.core)
                    put("slot", state.slot)
                    put("hash", state.hash)
                })
            }
        })
    }

    private fun read(dir: File): HeldSnapshot? {
        val manifest = manifestIn(dir) ?: return null
        return runCatching {
            HeldSnapshot(
                ownerUserId = manifest.getLong("owner"),
                version = SaveVersionKeys.ofRecord(
                    manifest.getLong("game"), manifest.optLong("rom_file", SaveVersionKeys.MAIN_FILE)
                ),
                rommId = manifest.getLong("romm_id"),
                romPath = manifest.textOrNull("rom_path"),
                emulatorId = manifest.getString("emulator"),
                channelName = manifest.textOrNull("channel"),
                parentSnapshotId = if (manifest.has("parent")) manifest.getLong("parent") else null,
                isParentByChoice = manifest.getBoolean("parent_by_choice"),
                isHardcore = manifest.getBoolean("hardcore"),
                save = manifest.optJSONObject("save")?.let { save ->
                    SnapshotUnit(
                        bytes = SaveBytes.Stored(File(dir, SAVE_FILE)),
                        name = save.getString("name"),
                        contentHash = save.getString("hash"),
                        identityHash = save.getString("identity"),
                        shape = save.getString("shape"),
                        format = save.getString("format")
                    )
                },
                states = manifest.getJSONArray("states").let { states ->
                    (0 until states.length()).map { index ->
                        val state = states.getJSONObject(index)
                        StatePart(
                            core = state.getString("core"),
                            slot = state.getString("slot"),
                            file = File(dir, stateFile(index)),
                            hash = state.getString("hash"),
                            screenshot = File(dir, screenshotFile(index)).takeIf { it.isFile },
                            serverHasIt = false
                        )
                    }
                }
            )
        }.onFailure { Logger.warn(TAG, "Held snapshot ${dir.name} could not be read: ${it.message}") }.getOrNull()
    }

    private fun JSONObject.textOrNull(name: String): String? = if (has(name)) getString(name) else null

    companion object {
        const val LARGE_BYTES = 100L * 1024 * 1024
        val LARGE_LIFETIME: Duration = Duration.ofHours(72)
        private const val TAG = "HeldSnapshotStore"
        private const val HELD_DIR = "held"
        private const val STAGING_SUFFIX = ".tmp"
        private const val REPLACED_SUFFIX = ".replaced"
        private const val OTHER_ROM_PREFIX = "rom"
        private const val MANIFEST_FILE = "snapshot.json"
        private const val SAVE_FILE = "save"
        private const val KEPT_AT = "kept_at"

        internal fun putInPlace(staging: File, target: File, move: (File, File) -> Boolean = File::renameTo) {
            val replaced = File(target.parentFile, "${target.name}$REPLACED_SUFFIX")
            if (target.exists()) {
                replaced.deleteRecursively()
                check(move(target, replaced)) { "could not move ${target.path} aside" }
            }
            if (!move(staging, target)) {
                if (replaced.exists()) move(replaced, target)
                error("could not move ${staging.path} into place")
            }
            replaced.deleteRecursively()
        }
    }
}
