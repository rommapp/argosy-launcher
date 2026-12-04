package com.nendo.argosy.data.metadata

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.dao.PlatformDao
import com.nendo.argosy.data.platform.PlatformFolderResolver
import com.nendo.argosy.data.storage.FileAccessLayer
import com.nendo.argosy.data.storage.RomPathOwners
import com.nendo.argosy.util.FileNames
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

data class RomSearchTarget(
    val gameId: Long,
    val platformSlug: String,
    val fileName: String?,
    val hashes: RomHashes
)

sealed interface RomSearchOutcome {
    data class Found(val path: String, val byHash: Boolean) : RomSearchOutcome
    data class Ambiguous(val paths: List<String>) : RomSearchOutcome
    data object NotFound : RomSearchOutcome
}

/**
 * Finds missing games' files on the device's volumes: a stored-hash match beats a name match, a
 * path another game references is never offered, and a lone name match outside the platform's rom
 * folders is offered as a choice. `Android/` and hidden folders are skipped; the walk stops at
 * [maxDepth] or [timeBudgetMs].
 */
@Singleton
class LocalRomFinder internal constructor(
    private val roots: () -> List<String>,
    private val owners: suspend () -> RomPathOwners,
    private val platformRoots: suspend (platformSlug: String) -> List<File>,
    private val hashesOf: (platformSlug: String, file: File) -> RomHashes?,
    private val fileDispatcher: CoroutineDispatcher,
    private val maxDepth: Int,
    private val timeBudgetMs: Long,
    private val clock: () -> Long
) {
    @Inject constructor(
        fileAccessLayer: FileAccessLayer,
        gameDao: GameDao,
        platformDao: PlatformDao,
        platformFolderResolver: PlatformFolderResolver
    ) : this(
        { fileAccessLayer.externalStorageRoots() },
        { RomPathOwners.load(gameDao) },
        { slug ->
            platformDao.getAllPlatforms()
                .filter { it.slug == slug }
                .flatMap { platformFolderResolver.romRootsForPlatform(it.id, it.slug) }
        },
        { slug, file -> RomFingerprint.hashesFor(RomFingerprint.routeFor(slug, file), file) },
        Dispatchers.IO,
        DEFAULT_MAX_DEPTH,
        DEFAULT_TIME_BUDGET_MS,
        System::currentTimeMillis
    )

    private class Hits(val platformRoots: List<File>) {
        val byHash = mutableListOf<String>()
        val byName = mutableListOf<String>()
    }

    suspend fun find(
        targets: List<RomSearchTarget>,
        onProgress: (scannedFiles: Int) -> Unit = {}
    ): Map<Long, RomSearchOutcome> = withContext(fileDispatcher) {
        if (targets.isEmpty()) return@withContext emptyMap()
        val owned = owners()
        val rootsBySlug = targets.map { it.platformSlug }.distinct().associateWith { slug ->
            platformRoots(slug).map { runCatching { it.canonicalFile }.getOrDefault(it.absoluteFile) }
        }
        val hits = targets.associate { it.gameId to Hits(rootsBySlug[it.platformSlug].orEmpty()) }
        val named = targets.mapNotNull { target -> target.fileName?.let { it to target } }
        val byName = named.groupBy({ it.first.lowercase() }, { it.second })
        val hashable = named.filter { !it.second.hashes.isEmpty }
            .groupBy({ File(it.first).extension.lowercase() }, { it.second })
        val deadline = clock() + timeBudgetMs
        var scanned = 0

        suspend fun visit(file: File) {
            scanned++
            if (scanned % PROGRESS_EVERY == 0) onProgress(scanned)
            val path = file.absolutePath
            val nameMatches = byName[file.name.lowercase()].orEmpty()
            val hashCandidates = hashable[file.extension.lowercase()].orEmpty()
            if (nameMatches.isEmpty() && hashCandidates.isEmpty()) return
            val ownerIds = owned.ownersOf(path)
            fun free(target: RomSearchTarget) = ownerIds.all { it == target.gameId }
            nameMatches.filter(::free).forEach { hits.getValue(it.gameId).byName += path }
            val bySlug = hashCandidates.filter(::free).groupBy { it.platformSlug }
            bySlug.forEach { (slug, group) ->
                val found = hashesOf(slug, file) ?: return@forEach
                group.filter { it.hashes.sharesAnyWith(found) }.forEach { hits.getValue(it.gameId).byHash += path }
            }
        }

        suspend fun walk(dir: File, depth: Int) {
            coroutineContext.ensureActive()
            if (clock() > deadline) return
            val entries = dir.listFiles() ?: return
            for (entry in entries.sortedBy { it.name }) {
                when {
                    entry.isDirectory -> if (depth < maxDepth && !isSkipped(entry, depth)) walk(entry, depth + 1)
                    entry.isFile -> visit(entry)
                }
                if (clock() > deadline) return
            }
        }

        roots().distinct().forEach { root -> walk(File(root), 0) }
        onProgress(scanned)
        targets.associate { target -> target.gameId to outcomeOf(hits.getValue(target.gameId)) }
    }

    private fun outcomeOf(hits: Hits): RomSearchOutcome {
        val hashMatches = hits.byHash.distinct()
        if (hashMatches.isNotEmpty()) return RomSearchOutcome.Found(hashMatches.first(), byHash = true)
        val nameMatches = hits.byName.distinct()
        return when (nameMatches.size) {
            0 -> RomSearchOutcome.NotFound
            1 -> {
                val only = nameMatches.single()
                if (isInsidePlatformRoot(only, hits.platformRoots)) {
                    RomSearchOutcome.Found(only, byHash = false)
                } else {
                    RomSearchOutcome.Ambiguous(nameMatches)
                }
            }
            else -> RomSearchOutcome.Ambiguous(nameMatches.take(MAX_CHOICES))
        }
    }

    private fun isInsidePlatformRoot(path: String, platformRoots: List<File>): Boolean =
        platformRoots.any { root -> runCatching { FileNames.isInside(File(path), root) }.getOrDefault(false) }

    private fun isSkipped(dir: File, depth: Int): Boolean =
        dir.name.startsWith(".") || (depth == 0 && dir.name.equals(APP_PRIVATE_ROOT, ignoreCase = true))

    companion object {
        const val MAX_CHOICES = 5
        private const val APP_PRIVATE_ROOT = "Android"
        private const val PROGRESS_EVERY = 200
        private const val DEFAULT_MAX_DEPTH = 8
        private const val DEFAULT_TIME_BUDGET_MS = 120_000L
    }
}
