package com.nendo.argosy.ui.screens.media

import kotlin.random.Random

private const val MIN_SHELF_ITEMS = 6
private const val MAX_SHELF_ITEMS = 20
private const val MAX_GENRE_SHELVES = 8
private const val HIGH_RATING = 7.5f
private const val SHORT_FILM_MINUTES = 90
private const val TICKS_PER_MINUTE = 600_000_000L
private const val SCIENCE_FICTION = "Science Fiction"

private val GENRE_NAMES = mapOf(
    "sci-fi" to listOf(SCIENCE_FICTION),
    "scifi" to listOf(SCIENCE_FICTION),
    "science-fiction" to listOf(SCIENCE_FICTION),
    "sci-fi & fantasy" to listOf(SCIENCE_FICTION, "Fantasy"),
    "action & adventure" to listOf("Action", "Adventure")
)

/**
 * The rows under Continue Watching and Next Up, built from every film and show in [items]:
 * favorites, the largest genres, then recently added, highly rated, short and already watched
 * titles. Apart from favorites and watched titles, a row leaves out anything played or in
 * [startedIds]. The picks change with [day] and hold still within it.
 */
fun mediaDiscoverShelves(items: List<MediaItemUi>, startedIds: Set<String>, day: Long): List<MediaShelfUi> {
    val titles = items.distinctBy { it.itemId }
    val picks = titles.sortedBy { dailyRank(it.itemId, day) }
    val fresh = picks.filter { !it.played && !it.hasResumePosition && it.itemId !in startedIds }
    return buildList {
        titles.filter { it.isFavorite }.takeIf { it.isNotEmpty() }
            ?.let { add(MediaShelfUi(MediaShelfKind.FAVORITES, it.sortedBy { item -> item.sortTitle.lowercase() })) }
        addAll(genreShelves(fresh))
        addShelf(
            MediaShelfKind.RECENTLY_ADDED,
            fresh.filter { it.addedAtMillis > 0 }.sortedByDescending { it.addedAtMillis }
        )
        addShelf(MediaShelfKind.HIGHLY_RATED, fresh.filter { (it.communityRating ?: 0f) >= HIGH_RATING })
        addShelf(MediaShelfKind.SHORT_FILMS, fresh.filter { it.isShortFilm })
        addShelf(MediaShelfKind.WATCH_AGAIN, picks.filter { it.played && it.itemId !in startedIds })
    }
}

private fun MutableList<MediaShelfUi>.addShelf(kind: MediaShelfKind, items: List<MediaItemUi>) {
    if (items.size >= MIN_SHELF_ITEMS) add(MediaShelfUi(kind, items.take(MAX_SHELF_ITEMS)))
}

private fun genreShelves(fresh: List<MediaItemUi>): List<MediaShelfUi> {
    val byGenre = LinkedHashMap<String, MutableList<MediaItemUi>>()
    val names = HashMap<String, String>()
    for (item in fresh) {
        for (genre in item.genreList.flatMap { GENRE_NAMES[it.lowercase()] ?: listOf(it) }.distinctBy { it.lowercase() }) {
            names.putIfAbsent(genre.lowercase(), genre)
            byGenre.getOrPut(genre.lowercase()) { mutableListOf() } += item
        }
    }
    val shown = mutableSetOf<String>()
    return byGenre.entries
        .filter { it.value.size >= MIN_SHELF_ITEMS }
        .sortedWith(compareByDescending<Map.Entry<String, List<MediaItemUi>>> { it.value.size }.thenBy { it.key })
        .take(MAX_GENRE_SHELVES)
        .map { (key, members) ->
            val picked = members.sortedBy { it.itemId in shown }.take(MAX_SHELF_ITEMS)
            shown += picked.map { it.itemId }
            MediaShelfUi(MediaShelfKind.GENRE, picked, genre = names[key])
        }
}

private val MediaItemUi.isShortFilm: Boolean
    get() = !isSeries && (runTimeTicks ?: 0L) in 1L until SHORT_FILM_MINUTES * TICKS_PER_MINUTE

private fun dailyRank(itemId: String, day: Long): Long = Random(itemId.hashCode() * 31L + day).nextLong()
