package com.nendo.argosy.data.sync.snapshot

import com.nendo.argosy.data.emulator.ArchiveRomNaming
import com.nendo.argosy.data.emulator.BuiltinCoreResolver
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.LibretroStatePathResolver
import com.nendo.argosy.data.emulator.liveStateDir
import com.nendo.argosy.data.remote.romm.RomMApi
import com.nendo.argosy.data.remote.romm.RomMSnapshot
import com.nendo.argosy.data.remote.romm.RomMSnapshotState
import com.nendo.argosy.data.repository.SaveSyncApiClient
import com.nendo.argosy.data.repository.StateCacheManager
import com.nendo.argosy.data.sync.LiveStateOwners
import com.nendo.argosy.data.sync.LiveStateSlot
import com.nendo.argosy.data.sync.SaveArchiver
import com.nendo.argosy.data.sync.SaveVersion
import com.nendo.argosy.data.sync.SaveVersionKeys
import com.nendo.argosy.data.sync.StateOwnershipTracker
import com.nendo.argosy.data.sync.VersionFile
import com.nendo.argosy.libretro.LibretroStateFormat
import com.nendo.argosy.libretro.LibretroStateSlots
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.runCatchingCancellable
import dagger.Lazy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import javax.inject.Inject

/**
 * The built-in player's live states of one game, as a snapshot holds them: by core and slot. A file
 * that may be another game's is never sent, replaced or removed.
 */
class SnapshotStates @Inject constructor(
    private val coreResolver: BuiltinCoreResolver,
    private val statePaths: LibretroStatePathResolver,
    private val archiver: SaveArchiver,
    private val tracker: StateOwnershipTracker,
    private val owners: LiveStateOwners,
    private val stateCache: Lazy<StateCacheManager>
) {
    class Live(val core: String, val parts: List<StatePart>) {
        val slots: Map<String, String> = parts.associate { it.slot to it.hash }
    }

    sealed class Stage {
        data object None : Stage()
        class Ready internal constructor(internal val bank: StagedBank) : Stage() {
            val summary: String get() = "kept=${bank.kept.size} written=${bank.placements.size} of ${bank.size}"
        }
        class Failed(val reason: String) : Stage()
    }

    internal class StagedBank(
        val folder: Folder,
        val kept: Set<Int>,
        val staging: File,
        val placements: List<Placement>,
        val size: Int
    ) {
        val dropped: List<File> get() = folder.own.filterKeys { it !in kept }.values.toList()
        val setAside = mutableListOf<Pair<File, File>>()
        val placed = mutableListOf<File>()
    }

    internal class Placement(val slot: Int, val target: File, val files: List<Pair<File, File>>)

    internal class Folder(
        val version: SaveVersion,
        val dir: File,
        val romBaseName: String,
        val core: String,
        val own: Map<Int, File>,
        val blocked: Set<Int>
    )

    /**
     * The live states of [file] the running core made, or null when it has no built-in states.
     */
    suspend fun live(file: VersionFile, emulatorId: String, current: RomMSnapshot?): Live? {
        val folder = folderOf(file, emulatorId) ?: return null
        val onServer = current?.let { slotsOf(it, folder.core) }.orEmpty().values.toSet()
        val otherCores = otherCoreSlots(folder)
        val parts = (folder.own - otherCores).toSortedMap().mapNotNull { (slot, state) ->
            val key = bankKey(slot) ?: return@mapNotNull null
            if (state.length() == 0L || !LibretroStateFormat.readableBy(folder.core, state)) return@mapNotNull null
            val hash = archiver.calculateContentHash(state)
            StatePart(
                core = folder.core,
                slot = key,
                file = state,
                hash = hash,
                screenshot = screenshotOf(state).takeIf { it.isFile },
                serverHasIt = hash in onServer
            )
        }
        return Live(folder.core, parts)
    }

    fun slotsOf(snapshot: RomMSnapshot, core: String): Map<String, String> =
        StateBanks.statesOf(snapshot, core).mapNotNull { (slot, state) -> state.contentHash?.let { slot to it } }.toMap()

    /**
     * Whether any live state of [file] was made by a core other than the one it runs with now.
     */
    suspend fun hasOtherCores(file: VersionFile, emulatorId: String): Boolean =
        folderOf(file, emulatorId)?.let { otherCoreSlots(it).isNotEmpty() } == true

    /**
     * Fetches what [snapshot] holds for the running core next to the live states, which stay as
     * they are until [commit].
     */
    suspend fun stage(api: RomMApi, file: VersionFile, snapshot: RomMSnapshot, emulatorId: String): Stage {
        val folder = folderOf(file, emulatorId) ?: return Stage.None
        val bank: Map<Int, RomMSnapshotState> = if (snapshot.isHardcore) {
            emptyMap()
        } else {
            StateBanks.statesOf(snapshot, folder.core).mapNotNull { (key, state) -> bankSlot(key)?.let { it to state } }.toMap()
        }
        val kept = folder.own.filter { (slot, state) ->
            val banked = bank[slot]?.contentHash
            banked != null && archiver.calculateContentHash(state) == banked
        }.keys.toMutableSet()
        val staging = File(folder.dir, "$STAGING_PREFIX${System.nanoTime()}")
        val placements = mutableListOf<Placement>()
        for ((slot, banked) in bank) {
            if (slot in kept || slot in folder.blocked) continue
            val path = banked.downloadPath ?: continue
            val target = statePaths.liveStateFile(folder.dir, folder.romBaseName, slot)
            val wanted = listOfNotNull(path to target, banked.screenshot?.downloadPath?.let { it to screenshotOf(target) })
            val fetched = mutableListOf<Pair<File, File>>()
            for ((download, destination) in wanted) {
                val temp = File(staging, destination.name)
                if (!fetchTo(api, download, temp)) {
                    staging.deleteRecursively()
                    return Stage.Failed("could not fetch $download for slot $slot of snapshot #${snapshot.id} (${folder.core})")
                }
                fetched += temp to destination
            }
            if (!LibretroStateFormat.readableBy(folder.core, fetched.first().first)) {
                Logger.warn(TAG, "Snapshot #${snapshot.id} slot $slot was saved by another core; ${folder.core} keeps its live state")
                fetched.forEach { (temp, _) -> temp.delete() }
                kept += slot
                continue
            }
            placements += Placement(slot, target, fetched)
        }
        return Stage.Ready(StagedBank(folder, kept, staging, placements, bank.size))
    }

    /**
     * Makes the live states exactly the [staged] ones. False means every live state is where it
     * was. [undo] reverses it until [discard], and [settle] makes it final.
     */
    fun commit(staged: Stage.Ready): Boolean {
        val bank = staged.bank
        if (!bank.dropped.all { stateCache.get().copyLiveStateAside(it, EmulatorRegistry.BUILTIN_ID) }) return false
        val incoming = bank.placements.flatMap { it.files }
        val outgoing = (bank.dropped.flatMap { listOf(it, screenshotOf(it)) } + incoming.map { it.second })
            .distinctBy { it.absolutePath }
            .filter { it.isFile }
        val aside = File(bank.staging, REPLACED_DIR)
        val isPlaced = outgoing.all { file ->
            val copy = File(aside, file.name)
            aside.mkdirs()
            move(file, copy).also { if (it) bank.setAside += copy to file }
        } && incoming.all { (temp, target) ->
            move(temp, target).also { if (it) bank.placed += target }
        }
        if (!isPlaced) undo(staged)
        return isPlaced
    }

    /**
     * Puts back the live states a [commit] replaced or removed. True when all of them are back.
     */
    fun undo(staged: Stage.Ready): Boolean {
        val bank = staged.bank
        bank.placed.forEach { it.delete() }
        bank.placed.clear()
        val stuck = bank.setAside.filterNot { (copy, original) -> move(copy, original) }
        stuck.forEach { (_, original) -> Logger.error(TAG, "Could not put ${original.absolutePath} back, its copy is with the displaced states") }
        bank.setAside.clear()
        return stuck.isEmpty()
    }

    /**
     * Records who the committed live states belong to.
     */
    suspend fun settle(staged: Stage.Ready) {
        val bank = staged.bank
        val targets = bank.placements.map { it.target.absolutePath }.toSet()
        bank.dropped.filterNot { it.absolutePath in targets }
            .forEach { tracker.clear(it.absolutePath, EmulatorRegistry.BUILTIN_ID) }
        bank.placements.forEach { record(bank.folder, it.slot, it.target) }
    }

    private fun move(from: File, to: File): Boolean = from.renameTo(to) || runCatching {
        from.copyTo(to, overwrite = true)
        from.delete()
        true
    }.getOrDefault(false)

    fun discard(staged: Stage) {
        (staged as? Stage.Ready)?.bank?.staging?.deleteRecursively()
    }

    /**
     * What a core change swaps in: the snapshot this device holds, when it can be read, and whether
     * the player [chose] it over a newer one.
     */
    class Held(val api: RomMApi, val snapshot: RomMSnapshot, val chose: Boolean)

    /**
     * Swaps in the running core's states after a core change: what [held] has for it, then the ones
     * this device has cached since, unless the player chose the snapshot. Without [held] the cached
     * ones alone.
     */
    suspend fun swapToRunningCore(file: VersionFile, emulatorId: String, channelName: String?, held: Held?) {
        val gameId = file.game.id
        val folder = folderOf(file, emulatorId) ?: return
        val fetched = held?.let { stage(it.api, file, it.snapshot, emulatorId) } ?: Stage.None
        val staged = fetched as? Stage.Ready
            ?: Stage.Ready(StagedBank(folder, emptySet(), File(folder.dir, STAGING_PREFIX), emptyList(), 0))
        try {
            if (!commit(staged)) {
                Logger.warn(TAG, "[SaveSync] SNAPSHOT gameId=$gameId |the states for ${folder.core} could not be moved into place")
                return
            }
            settle(staged)
        } finally {
            discard(staged)
        }
        val since = when {
            held?.chose == true -> Instant.MAX
            fetched is Stage.Ready -> held?.snapshot?.createdAt?.let(SaveSyncApiClient::parseTimestampOrNull)
            else -> null
        } ?: Instant.MIN
        val newer = stateCache.get().getStatesForCore(file.version, emulatorId, channelName, folder.core)
            .filter { it.writerCore != null && it.slotNumber !in folder.blocked && it.cachedAt.isAfter(since) }
        newer.forEach { stateCache.get().restoreState(it.id, statePaths.liveStateFile(folder.dir, folder.romBaseName, it.slotNumber).absolutePath) }
        Logger.info(TAG, "[SaveSync] SNAPSHOT gameId=$gameId |states swapped to ${folder.core}: #${held?.snapshot?.id} ${staged.summary}, cached=${newer.size}")
    }

    private suspend fun folderOf(file: VersionFile, emulatorId: String): Folder? {
        if (emulatorId != EmulatorRegistry.BUILTIN_ID) return null
        val game = file.game
        val rom = game.localPath?.let(::File) ?: return null
        val core = coreResolver.resolveCoreId(game.id, game.platformId, game.platformSlug) ?: return null
        val romBaseName = ArchiveRomNaming.liveBaseName(rom, game.platformSlug, game.isMultiDisc)
        val dir = statePaths.liveStateDir(file)
        val slots = dir.listFiles().orEmpty().filter { it.isFile }.mapNotNull { state ->
            LibretroStateSlots.parseSlotNumber(romBaseName, state.name)?.let { it to state }
        }.toMap()
        val notOwn = owners.notProvenOwn(file, emulatorId, romBaseName, dir, slots.values)
        val (blocked, own) = slots.entries.partition { it.value in notOwn }
        val version = SaveVersion(game.id, if (file.isMain) SaveVersionKeys.ofMainFile(game) else file.version.romFileId)
        return Folder(version, dir, romBaseName, core, own.associate { it.key to it.value }, blocked.map { it.key }.toSet())
    }

    private suspend fun otherCoreSlots(folder: Folder): Set<Int> = folder.own.filterValues { file ->
        val writer = tracker.recordOf(file.absolutePath, EmulatorRegistry.BUILTIN_ID)?.coreId
        writer != null && writer != EmulatorRegistry.BUILTIN_ID && writer != folder.core
    }.keys

    private suspend fun record(folder: Folder, slot: Int, file: File) = tracker.record(
        statePath = file.absolutePath,
        emulatorId = EmulatorRegistry.BUILTIN_ID,
        contentHash = null,
        slot = LiveStateSlot(folder.version.gameId, folder.version.romFileId, slot, channelName = null, folder.core)
    )

    private fun screenshotOf(state: File): File = File(state.parentFile, "${state.name}$SCREENSHOT_EXTENSION")

    private fun bankSlot(key: String): Int? =
        if (key == AUTO_SLOT) LibretroStateSlots.AUTO_SLOT else key.toIntOrNull()?.takeIf { it in 0..LibretroStateSlots.MAX_SLOT }

    private fun bankKey(slot: Int): String? = when (slot) {
        LibretroStateSlots.AUTO_SLOT -> AUTO_SLOT
        in 0..LibretroStateSlots.MAX_SLOT -> slot.toString()
        else -> null
    }

    private suspend fun fetchTo(api: RomMApi, downloadPath: String, target: File): Boolean = withContext(Dispatchers.IO) {
        val response = runCatchingCancellable { api.downloadRaw(downloadPath.trimStart('/')) }.getOrNull()
            ?.takeIf { it.isSuccessful } ?: return@withContext false
        val body = response.body() ?: return@withContext false
        val temp = File(target.parentFile, "${target.name}.part")
        runCatching {
            target.parentFile?.mkdirs()
            body.byteStream().use { input -> temp.outputStream().use { input.copyTo(it) } }
            temp.renameTo(target) || run { temp.copyTo(target, overwrite = true); temp.delete() }
        }.getOrElse { temp.delete(); false }
    }

    companion object {
        const val AUTO_SLOT = "auto"
        private const val TAG = "SnapshotStates"
        private const val SCREENSHOT_EXTENSION = ".png"
        private const val STAGING_PREFIX = ".snapshot-bank-"
        private const val REPLACED_DIR = "replaced"
    }
}
