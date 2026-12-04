package com.nendo.argosy.data.storage

import com.nendo.argosy.data.local.dao.GameDao
import com.nendo.argosy.data.local.entity.RomPathOwnerRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.TreeMap

/**
 * Which games reference a rom path, across every platform: `games.localPath`, `games.m3uPath`,
 * `game_files` and `game_discs`. Load it once per pass with [load] and ask it as often as needed.
 */
class RomPathOwners(rows: List<RomPathOwnerRow>) {
    private val byPath: TreeMap<String, Set<Long>> = rows
        .groupBy({ normalize(it.path) }, { it.gameId })
        .mapValuesTo(TreeMap()) { (_, ids) -> ids.toSet() }

    /**
     * The games that reference [path] itself, any path inside it when it is a folder, or a
     * folder that holds it. Both the absolute and the canonical form of [path] are checked.
     */
    fun ownersOf(path: String): Set<Long> {
        val owners = HashSet<Long>()
        formsOf(path).forEach { collect(it, owners) }
        return owners
    }

    fun isOwnedByOtherThan(path: String, gameId: Long): Boolean = ownersOf(path).any { it != gameId }

    private fun collect(path: String, into: MutableSet<Long>) {
        byPath[path]?.let(into::addAll)
        val prefix = if (path.endsWith(SEPARATOR)) path else path + SEPARATOR
        byPath.subMap(prefix, true, prefix.dropLast(1) + AFTER_SEPARATOR, false).values.forEach(into::addAll)
        var ancestor = parentOf(path)
        while (ancestor != null) {
            byPath[ancestor]?.let(into::addAll)
            ancestor = parentOf(ancestor)
        }
    }

    companion object {
        private const val SEPARATOR = '/'
        private const val AFTER_SEPARATOR = '0'

        suspend fun load(gameDao: GameDao): RomPathOwners =
            withContext(Dispatchers.IO) { RomPathOwners(gameDao.getAllRomPathOwners()) }

        private fun normalize(path: String): String {
            val absolute = File(path).absolutePath
            return if (absolute.length > 1) absolute.trimEnd(SEPARATOR) else absolute
        }

        private fun formsOf(path: String): Set<String> {
            val absolute = normalize(path)
            val canonical = runCatching { File(absolute).canonicalPath }.getOrNull()?.let(::normalize)
            return setOfNotNull(absolute, canonical)
        }

        private fun parentOf(path: String): String? {
            val cut = path.lastIndexOf(SEPARATOR)
            return when {
                cut > 0 -> path.substring(0, cut)
                cut == 0 && path.length > 1 -> SEPARATOR.toString()
                else -> null
            }
        }
    }
}
