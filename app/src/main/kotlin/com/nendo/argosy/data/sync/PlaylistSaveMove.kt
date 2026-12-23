package com.nendo.argosy.data.sync

import com.nendo.argosy.data.emulator.DiscNames
import com.nendo.argosy.data.emulator.EmulatorRegistry
import com.nendo.argosy.data.emulator.LibretroStatePathResolver
import com.nendo.argosy.data.emulator.M3uManager
import com.nendo.argosy.data.local.entity.GameEntity
import com.nendo.argosy.data.repository.StateCacheManager
import com.nendo.argosy.data.storage.FileAccessLayer
import com.nendo.argosy.data.storage.isProvenAbsent
import com.nendo.argosy.util.Logger
import dagger.Lazy
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlaylistSaveMove @Inject constructor(
    private val statePaths: LibretroStatePathResolver,
    private val stateCacheManager: Lazy<StateCacheManager>,
    private val playedSaveKeeper: PlayedSaveKeeper,
    private val fal: FileAccessLayer
) {
    /**
     * The first disc of a set that [DiscNames] recognizes and the `(Disc N)` tag alone does not.
     */
    fun firstDiscOf(playlist: File): File? {
        val discs = M3uManager.parseAllDiscs(playlist)
        val names = discs.map { it.name }
        val isTagged = names.mapNotNull { DISC_TAG.find(it)?.value?.lowercase() }.distinct().size >= 2
        return discs.firstOrNull()?.takeIf { DiscNames.isSet(names) && !isTagged }
    }

    /**
     * Copies [firstDisc]'s saves under [saveRoot] and its states to [playlist]'s name. A save or
     * state it replaces is kept first, and the next sync asks which save to keep. Throws when a
     * folder can't be read or a file can't be kept or copied.
     */
    suspend fun carry(game: GameEntity, playlist: File, firstDisc: File, saveRoot: String) {
        val disc = firstDisc.nameWithoutExtension
        val target = playlist.nameWithoutExtension
        val saves = renamed(savePathsIn(saveRoot), "$disc.", "$target.")
        val states = renamed(statePathsIn(statePaths.liveStateBaseDir(game.id)), "$disc.state", "$target.state")
        val replaced = saves.filter { (from, to) -> !fal.isProvenAbsent(to) && !holdSameBytes(from, to) }.values
        replaced.forEach { path -> check(playedSaveKeeper.protect(game, path)) { "could not back up $path" } }
        if (replaced.isNotEmpty()) playedSaveKeeper.forgetSynced(game)

        states.forEach { (from, to) -> placeState(File(from), File(to)) }
        check(saves.all { (from, to) -> fal.copyFile(from, to) }) { "could not copy ${saves.keys}" }
        if (replaced.isNotEmpty()) {
            playedSaveKeeper.activate(game, saves.values.firstOrNull { it.endsWith(SAVE_EXTENSION) } ?: saves.values.first())
        }
        if (saves.isNotEmpty() || states.isNotEmpty()) {
            Logger.info(TAG, "[SaveSync] MIGRATE | gameId=${game.id} first disc's saves carried to the playlist's name | $saves states=${states.size} asks=${replaced.isNotEmpty()}")
        }
    }

    private fun savePathsIn(root: String): List<String> {
        val entries = fal.listFiles(root) ?: emptyList<Nothing>().also { check(fal.isProvenAbsent(root)) { "could not read $root" } }
        return entries.filter { it.isFile }.map { it.path }
    }

    private fun statePathsIn(root: File): List<String> {
        val entries = root.listFiles() ?: emptyArray<File>().also { check(!root.exists()) { "could not read $root" } }
        return entries.filter { it.isFile }.map { it.path }.sorted()
    }

    private fun renamed(paths: List<String>, from: String, to: String): Map<String, String> =
        paths.filter { File(it).name.startsWith(from) }
            .associateWith { "${File(it).parent}/$to${File(it).name.removePrefix(from)}" }

    private fun placeState(from: File, to: File) {
        val isSideFile = SIDE_FILE_EXTENSIONS.any { to.name.endsWith(it) }
        if (to.isFile && !isSideFile && !from.readBytes().contentEquals(to.readBytes())) {
            setAside(to)
            File("${to.path}$SAVE_RECORD_EXTENSION").takeIf { it.isFile }?.let(::setAside)
        }
        from.copyTo(to, overwrite = true)
    }

    private fun setAside(state: File) =
        check(stateCacheManager.get().displaceLiveState(state, EmulatorRegistry.BUILTIN_ID)) { "could not move ${state.name} aside" }

    private fun holdSameBytes(first: String, second: String): Boolean {
        val bytes = fal.readBytes(first) ?: return false
        return fal.readBytes(second)?.contentEquals(bytes) == true
    }

    private companion object {
        const val TAG = "PlaylistSaveMove"
        const val SAVE_EXTENSION = ".srm"
        const val SAVE_RECORD_EXTENSION = ".sram"
        val SIDE_FILE_EXTENSIONS = listOf(".png", SAVE_RECORD_EXTENSION)
        val DISC_TAG = Regex("\\(Disc \\d+\\)", RegexOption.IGNORE_CASE)
    }
}
