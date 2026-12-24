package com.nendo.argosy.data.emulator

import android.content.Context
import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.GameFileDao
import com.nendo.argosy.data.local.dao.PlatformDao
import com.nendo.argosy.data.local.dao.SaveOwnershipDao
import com.nendo.argosy.data.local.entity.PlatformEntity
import com.nendo.argosy.data.platform.PlatformDefinitions
import com.nendo.argosy.util.AppPaths
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.runCatchingCancellable
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The built-in player's default battery save folders, one per platform under the libretro saves
 * root.
 */
@Singleton
class BuiltinSaveFolders @Inject constructor(
    @ApplicationContext private val context: Context,
    private val platformDao: PlatformDao,
    private val gameDao: GameDao,
    private val gameFileDao: GameFileDao,
    private val saveOwnershipDao: SaveOwnershipDao,
    private val savePaths: BuiltinSavePathRows
) {
    private val mutex = Mutex()

    val root: File get() = AppPaths.libretroSavesDir(context.filesDir)
    private val settledMarks: File get() = File(root.parentFile, SETTLED_FOLDER)

    /**
     * The platform's folder. The first call for a platform with games brings in its saves from the
     * root: a save only it can own moves, and one that names no platform is copied.
     */
    suspend fun folderFor(platformId: Long): File = withContext(Dispatchers.IO) {
        val platform = platformDao.getById(platformId) ?: return@withContext root
        val folder = File(root, platform.slug)
        mutex.withLock {
            val mark = File(settledMarks, platform.slug)
            if (mark.exists() || gameDao.countDownloadedByPlatform(platformId) == 0) return@withLock
            runCatchingCancellable {
                settle(platform, folder)
                settledMarks.mkdirs()
                mark.createNewFile()
            }.onFailure { Logger.error(TAG, "Could not bring in the saves of ${platform.slug}, trying again next time", it) }
        }
        folder
    }

    suspend fun platformIdOf(platformSlug: String): Long? = platformDao.getBySlug(platformSlug)?.id

    /**
     * Moves every platform's saves into [destination], which has no platform folders. When two
     * platforms have a save with the same name, the newest goes and the other stays where it is.
     */
    suspend fun moveAllInto(destination: File) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val platformOfName = mutableMapOf<String, String>()
            val platforms = platformDao.getAllPlatforms()
            val slugs = platforms.map { it.slug }.toSet()
            val files = root.walkTopDown().filter { it.isFile }.map { file ->
                val relative = file.relativeTo(root).path
                val platform = relative.substringBefore('/', "").takeIf { it in slugs }.orEmpty()
                SavedFile(file, platform, relative.removePrefix("$platform/").replaceFirst("$SET_ASIDE/", "/"))
            }.toList()
            files.sortedWith(compareByDescending<SavedFile> { it.file.lastModified() }.thenByDescending { it.platform }).forEach { saved ->
                val target = File(destination, saved.path)
                val name = File(target.parentFile, target.name.substringBeforeLast('.')).path.lowercase()
                when {
                    platformOfName.getOrPut(name) { saved.platform } == saved.platform -> move(saved.file, target, replace = true)
                    sameContent(saved.file, target) -> saved.file.delete()
                    else -> Logger.info(TAG, "Left ${saved.file.path} in place: a newer save has its name in $destination")
                }
            }
            platforms.forEach { savePaths.repoint(it, File(root, it.slug), destination) }
        }
    }

    /**
     * Makes every platform look in the root again, for saves that were just put there.
     */
    suspend fun forgetSettled() = mutex.withLock { settledMarks.deleteRecursively() }

    private suspend fun settle(platform: PlatformEntity, folder: File) {
        CORES_NAMED_LIKE_PLATFORMS.forEach { setAsideCoreFolder(it) }
        val slugs = platformDao.getAllPlatforms().map { it.slug }.toSet()
        val loose = root.listFiles().orEmpty().filterNot { it.isDirectory && it.name in slugs }
        if (loose.isNotEmpty()) {
            val names = romNamesByPlatform()
            loose.forEach { entry ->
                when {
                    entry.name.endsWith(SET_ASIDE) -> copy(entry, File(folder, entry.name.removeSuffix(SET_ASIDE)))
                    entry.name == VARIANTS_FOLDER -> settleVariants(platform, entry, File(folder, VARIANTS_FOLDER))
                    entry.isDirectory && entry.name in CORE_FOLDERS -> settleCoreFolder(platform, entry, File(folder, entry.name))
                    else -> settleNamed(platform, entry, File(folder, entry.name), names)
                }
            }
        }
        savePaths.repoint(platform, root, folder)
    }

    private fun setAsideCoreFolder(name: String) {
        val mark = File(settledMarks, "$name$SET_ASIDE")
        if (mark.exists()) return
        val coreFolder = File(root, name)
        val aside = File(root, "$name$SET_ASIDE")
        if (coreFolder.isDirectory && !coreFolder.renameTo(aside)) {
            copyTree(coreFolder, aside, replace = true)
            coreFolder.deleteRecursively()
        }
        settledMarks.mkdirs()
        mark.createNewFile()
    }

    private suspend fun settleNamed(platform: PlatformEntity, entry: File, target: File, names: Map<String, Set<Long>>) {
        val named = platformsNaming(entry, names).ifEmpty {
            if (entry.isFile) gameDao.getPlatformsWithRomNamed(entry.nameWithoutExtension).toSet() else emptySet()
        }
        val recorded = saveOwnershipDao.getLatestByPath(entry.absolutePath)?.gameId?.let { gameDao.getById(it)?.platformId }
        val owners = if (recorded != null && (named.isEmpty() || recorded in named)) setOf(recorded) else named
        when {
            owners == setOf(platform.id) -> move(entry, target, replace = false)
            owners.isEmpty() || platform.id in owners -> copy(entry, target)
        }
    }

    private suspend fun settleVariants(platform: PlatformEntity, variants: File, target: File) {
        variants.listFiles().orEmpty().filter { it.isDirectory }.forEach { variant ->
            val game = variant.name.toLongOrNull()?.let { gameFileDao.getById(it) }?.let { gameDao.getById(it.gameId) }
            if (game?.platformId == platform.id) move(variant, File(target, variant.name), replace = false)
        }
    }

    private suspend fun settleCoreFolder(platform: PlatformEntity, entry: File, target: File) {
        val family = CORE_FOLDERS.getValue(entry.name)
        val own = PlatformDefinitions.getCanonicalSlug(platform.slug)
        if (own !in family.platforms) return
        val users = platformDao.getAllPlatforms().count { PlatformDefinitions.getCanonicalSlug(it.slug) in family.platforms }
        if (users == 1) {
            move(entry, target, replace = false)
            return
        }
        entry.listFiles().orEmpty().forEach { child ->
            val owner = family.ownedChildren[child.name]
            if (owner == null || owner == own) copy(child, File(target, child.name))
        }
    }

    private suspend fun romNamesByPlatform(): Map<String, Set<Long>> {
        val platformOf = gameDao.getGamesWithLocalPathInfo().associate { it.id to it.platformId }.toMutableMap()
        val names = mutableMapOf<String, MutableSet<Long>>()
        gameDao.getAllRomPathOwners().forEach { row ->
            val platformId = platformOf[row.gameId] ?: gameDao.getById(row.gameId)?.platformId ?: return@forEach
            platformOf[row.gameId] = platformId
            names.getOrPut(File(row.path).nameWithoutExtension.lowercase()) { mutableSetOf() } += platformId
        }
        return names
    }

    private fun platformsNaming(entry: File, names: Map<String, Set<Long>>): Set<Long> {
        val fileName = entry.name.lowercase()
        val best = names.keys.filter { name ->
            name.isNotEmpty() && fileName.startsWith(name) && fileName.getOrNull(name.length).let { it == null || it == '.' || it == '_' }
        }.maxByOrNull { it.length }
        return best?.let { names.getValue(it) }.orEmpty()
    }

    private suspend fun move(source: File, target: File, replace: Boolean) {
        if (target.exists() && !replace) {
            Logger.info(TAG, "Left ${source.path} in place: ${target.path} already exists")
            return
        }
        target.parentFile?.mkdirs()
        if (!source.renameTo(target)) {
            copyTree(source, target, replace)
            source.deleteRecursively()
        }
        saveOwnershipDao.relocateSavePaths(source.absolutePath, target.absolutePath)
        Logger.info(TAG, "Moved ${source.path} to ${target.path}")
    }

    private fun copy(source: File, target: File) {
        if (target.exists()) return
        val unfinished = File(settledMarks, UNFINISHED_COPY)
        unfinished.deleteRecursively()
        copyTree(source, unfinished, replace = true)
        if (!unfinished.exists()) return
        target.parentFile?.mkdirs()
        if (!unfinished.renameTo(target)) throw IOException("Could not place ${target.path}")
        Logger.info(TAG, "Copied ${source.path} to ${target.path}")
    }

    private fun sameContent(first: File, second: File): Boolean =
        first.length() == second.length() && first.readBytes().contentEquals(second.readBytes())

    private fun copyTree(source: File, target: File, replace: Boolean) {
        source.walkTopDown().filter { it.isFile && PIPELINE_CACHE !in it.name }.forEach { file ->
            val copy = if (file == source) target else File(target, file.relativeTo(source).path)
            copy.parentFile?.mkdirs()
            file.copyTo(copy, overwrite = replace)
            copy.setLastModified(file.lastModified())
        }
    }

    private class SavedFile(val file: File, val platform: String, val path: String)

    private class CoreFolder(val platforms: Set<String>, val ownedChildren: Map<String, String> = emptyMap())

    private companion object {
        const val TAG = "BuiltinSaveFolders"
        const val SETTLED_FOLDER = "saves-by-platform"
        const val VARIANTS_FOLDER = "variants"
        const val PIPELINE_CACHE = "pipeline_cache"
        const val UNFINISHED_COPY = "unfinished-copy"
        const val SET_ASIDE = ".loose"
        val CORES_NAMED_LIKE_PLATFORMS = listOf("fbneo", "scummvm")
        val CORE_FOLDERS = mapOf(
            "PSP" to CoreFolder(setOf("psp")),
            "Azahar" to CoreFolder(setOf("3ds")),
            "User" to CoreFolder(setOf("gc", "wii"), mapOf("GC" to "gc", "Wii" to "wii"))
        )
    }
}
