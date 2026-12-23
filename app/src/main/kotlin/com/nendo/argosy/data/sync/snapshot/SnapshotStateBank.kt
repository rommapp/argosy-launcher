package com.nendo.argosy.data.sync.snapshot

import com.nendo.argosy.data.emulator.ArchiveRomNaming
import com.nendo.argosy.data.emulator.BuiltinCoreResolver
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.LibretroStatePathResolver
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.remote.romm.RomMApi
import com.nendo.argosy.data.remote.romm.RomMSnapshot
import com.nendo.argosy.data.remote.romm.RomMSnapshotState
import com.nendo.argosy.data.sync.SaveArchiver
import com.nendo.argosy.libretro.LibretroStateFormat
import com.nendo.argosy.libretro.LibretroStateSlots
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.runCatchingCancellable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

class LiveStates(val core: String, val parts: List<StatePart>) {
    val slots: Map<String, String> = parts.associate { it.slot to it.hash }
}

class StagedBank(
    val dir: File,
    val romBaseName: String,
    val kept: Set<Int>,
    val staging: File,
    val placements: List<Pair<File, File>>,
    val written: Int,
    val size: Int
)

sealed class BankStage {
    data object None : BankStage()
    class Staged(val bank: StagedBank) : BankStage()
    class Failed(val reason: String) : BankStage()
}

/**
 * The built-in player's save states as a snapshot carries them: one per slot for the core that runs
 * the game. Reads the live ones, and makes them match a snapshot's in two steps, [stage] then [commit].
 */
@Singleton
class SnapshotStateBank @Inject constructor(
    private val saveArchiver: SaveArchiver,
    private val builtinCoreResolver: BuiltinCoreResolver,
    private val statePaths: LibretroStatePathResolver
) {
    /**
     * Null when [emulatorId] is not the built-in player or no core resolves for [game].
     */
    suspend fun live(game: GameEntity, emulatorId: String, current: RomMSnapshot?): LiveStates? {
        if (emulatorId != EmulatorRegistry.BUILTIN_ID) return null
        val romBaseName = liveBaseName(game) ?: return null
        val core = coreOf(game) ?: return null
        val dir = statePaths.liveStateBaseDir(game.id)
        val onServer = current?.let { slotsOf(it, core) }.orEmpty().values.toSet()
        val parts = liveSlots(dir, romBaseName).toSortedMap().mapNotNull { (slot, file) ->
            val key = bankKey(slot) ?: return@mapNotNull null
            if (file.length() == 0L || !LibretroStateFormat.readableBy(core, file)) return@mapNotNull null
            val hash = saveArchiver.calculateContentHash(file)
            StatePart(
                core = core,
                slot = key,
                file = file,
                hash = hash,
                screenshot = File(dir, "${file.name}$STATE_SCREENSHOT_EXTENSION").takeIf { it.isFile },
                serverHasIt = hash in onServer
            )
        }
        return LiveStates(core, parts)
    }

    fun slotsOf(snapshot: RomMSnapshot, core: String): Map<String, String> =
        snapshot.states[core].orEmpty().mapNotNull { (slot, state) -> state.contentHash?.let { slot to it } }.toMap()

    /**
     * Downloads what the live states need to match [snapshot], next to them and without touching them.
     */
    suspend fun stage(api: RomMApi, game: GameEntity, snapshot: RomMSnapshot, emulatorId: String): BankStage {
        if (emulatorId != EmulatorRegistry.BUILTIN_ID) return BankStage.None
        val romBaseName = liveBaseName(game) ?: return BankStage.None
        val core = coreOf(game) ?: return BankStage.None
        val dir = statePaths.liveStateBaseDir(game.id)
        val bank: Map<Int, RomMSnapshotState> = if (snapshot.isHardcore) {
            emptyMap()
        } else {
            snapshot.states[core].orEmpty().mapNotNull { (key, state) -> bankSlot(key)?.let { it to state } }.toMap()
        }
        val kept = liveSlots(dir, romBaseName).filter { (slot, file) ->
            val banked = bank[slot]?.contentHash
            banked != null && saveArchiver.calculateContentHash(file) == banked
        }.keys.toMutableSet()
        val staging = File(dir, "$STAGING_PREFIX${System.nanoTime()}")
        val placements = mutableListOf<Pair<File, File>>()
        var written = 0
        for ((slot, banked) in bank) {
            if (slot in kept) continue
            val path = banked.downloadPath ?: continue
            val target = statePaths.liveStateFile(dir, romBaseName, slot)
            val wanted = listOfNotNull(
                path to target,
                banked.screenshot?.downloadPath?.let { it to File(dir, "${target.name}$STATE_SCREENSHOT_EXTENSION") }
            )
            val fetched = mutableListOf<Pair<File, File>>()
            for ((download, destination) in wanted) {
                val temp = File(staging, destination.name)
                if (!fetchTo(api, download, temp)) {
                    staging.deleteRecursively()
                    return BankStage.Failed("could not fetch $download for slot $slot of snapshot #${snapshot.id} ($core)")
                }
                fetched += temp to destination
            }
            if (!LibretroStateFormat.readableBy(core, fetched.first().first)) {
                Logger.warn(TAG, "Snapshot #${snapshot.id} slot $slot was saved by another core; $core keeps its live state")
                fetched.forEach { (temp, _) -> temp.delete() }
                kept += slot
                continue
            }
            placements += fetched
            written++
        }
        return BankStage.Staged(StagedBank(dir, romBaseName, kept, staging, placements, written, bank.size))
    }

    /**
     * Puts the staged states in place and removes the live ones the snapshot does not have.
     */
    fun commit(staged: StagedBank): Boolean {
        val dropped = liveSlots(staged.dir, staged.romBaseName).filterKeys { it !in staged.kept }.values
        val placed = staged.placements.all { (temp, target) ->
            temp.renameTo(target) || runCatching { temp.copyTo(target, overwrite = true); true }.getOrDefault(false)
        }
        if (!placed) return false
        val targets = staged.placements.map { (_, target) -> target.absolutePath }.toSet()
        dropped.filterNot { it.absolutePath in targets }.forEach { file ->
            file.delete()
            File(staged.dir, "${file.name}$STATE_SCREENSHOT_EXTENSION").delete()
        }
        return true
    }

    private suspend fun coreOf(game: GameEntity): String? =
        builtinCoreResolver.resolveCoreId(game.id, game.platformId, game.platformSlug)

    private fun liveBaseName(game: GameEntity): String? =
        game.localPath?.let { ArchiveRomNaming.liveBaseName(File(it), game.platformSlug) }

    private fun bankSlot(key: String): Int? =
        if (key == AUTO_SLOT) LibretroStateSlots.AUTO_SLOT else key.toIntOrNull()?.takeIf { it in 0..LibretroStateSlots.MAX_SLOT }

    private fun bankKey(slot: Int): String? = when (slot) {
        LibretroStateSlots.AUTO_SLOT -> AUTO_SLOT
        in 0..LibretroStateSlots.MAX_SLOT -> slot.toString()
        else -> null
    }

    private fun liveSlots(dir: File, romBaseName: String): Map<Int, File> =
        dir.listFiles().orEmpty().filter { it.isFile }.mapNotNull { file ->
            LibretroStateSlots.parseSlotNumber(romBaseName, file.name)?.let { it to file }
        }.toMap()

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
        private const val TAG = "SnapshotStateBank"
        private const val STATE_SCREENSHOT_EXTENSION = ".png"
        private const val STAGING_PREFIX = ".snapshot-bank-"
    }
}
