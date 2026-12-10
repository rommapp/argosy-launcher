package com.nendo.argosy.ui.screens.music

import com.nendo.argosy.data.music.library.MusicLibrary
import com.nendo.argosy.domain.model.MusicColumn
import com.nendo.argosy.domain.model.MusicColumnKind
import com.nendo.argosy.domain.model.MusicGrouping
import com.nendo.argosy.domain.model.MusicSourceFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

enum class MusicSearchKind(val grouping: MusicGrouping, val columnKind: MusicColumnKind) {
    ALBUMS(MusicGrouping.ALBUMS, MusicColumnKind.ALBUM),
    ARTISTS(MusicGrouping.ARTISTS, MusicColumnKind.ARTIST),
    PLAYLISTS(MusicGrouping.PLAYLISTS, MusicColumnKind.PLAYLIST)
}

data class MusicSearchHit(val kind: MusicSearchKind, val column: MusicColumn) {
    val key: String get() = "${kind.name}:${column.key}"
}

fun musicSearchMatches(title: String, query: String): Boolean {
    val needle = query.trim()
    return needle.isNotEmpty() && title.contains(needle, ignoreCase = true)
}

fun musicSearchHits(kind: MusicSearchKind, columns: List<MusicColumn>, query: String): List<MusicSearchHit> =
    columns
        .filter { it.kind == kind.columnKind && musicSearchMatches(it.title, query) }
        .map { MusicSearchHit(kind, it) }

/**
 * Searches the merged music library by title: one [MusicLibrary.columns] read per kind, each of
 * which covers every configured source. Tracks are not searched; the library has no track query.
 */
class MusicLibrarySearch(private val library: MusicLibrary) {
    suspend fun search(query: String): List<MusicSearchHit> = withContext(Dispatchers.IO) {
        coroutineScope {
            MusicSearchKind.entries
                .map { kind ->
                    async {
                        musicSearchHits(kind, library.columns(kind.grouping, MusicSourceFilter.ALL).columns, query)
                    }
                }
                .awaitAll()
                .flatten()
        }
    }
}

/**
 * The cursor after one d-pad step over groups of tiles laid [columns] across, where every group
 * starts a new row and [index] counts tiles through the groups in order. Null when the step
 * leaves the grid.
 */
fun musicGridMove(groupSizes: List<Int>, columns: Int, index: Int, dx: Int, dy: Int): Int? {
    if (columns < 1) return null
    var start = 0
    var group = -1
    for (i in groupSizes.indices) {
        if (index < start + groupSizes[i]) {
            group = i
            break
        }
        start += groupSizes[i]
    }
    if (group < 0 || index < 0) return null
    val size = groupSizes[group]
    val offset = index - start
    val row = offset / columns
    val column = offset % columns
    if (dx != 0) {
        val target = column + dx
        return if (target in 0 until columns && offset + dx in 0 until size) index + dx else null
    }
    if (dy > 0) {
        if ((row + 1) * columns < size) return start + minOf((row + 1) * columns + column, size - 1)
        var nextStart = start + size
        for (i in group + 1 until groupSizes.size) {
            if (groupSizes[i] > 0) return nextStart + minOf(column, groupSizes[i] - 1)
            nextStart += groupSizes[i]
        }
        return null
    }
    if (dy < 0) {
        if (row > 0) return start + (row - 1) * columns + column
        var previousEnd = start
        for (i in group - 1 downTo 0) {
            val previousSize = groupSizes[i]
            val previousStart = previousEnd - previousSize
            if (previousSize > 0) {
                val lastRow = (previousSize - 1) / columns * columns
                return previousStart + minOf(lastRow + column, previousSize - 1)
            }
            previousEnd = previousStart
        }
        return null
    }
    return null
}
