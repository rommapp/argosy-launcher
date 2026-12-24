package com.nendo.argosy.data.model

import com.nendo.argosy.data.local.entity.GameListItem
import java.text.Collator
import java.time.Instant
import java.time.temporal.ChronoUnit

/**
 * How a game list is ordered. The name is the stored and compared value; the display label
 * lives in `ui/common/SortOptionUi.kt`, because this layer must not import `R`.
 */
enum class SortOption(val defaultDescending: Boolean) {
    TITLE(false),
    RATING(true),
    USER_RATING(true),
    DIFFICULTY(true),
    RELEASE_YEAR(true),
    PLAY_COUNT(true),
    PLAY_TIME(true),
    LAST_PLAYED(true),
    RECENTLY_ADDED(true),
    LOCAL_AND_RECENT(true)
}

data class ActiveSort(
    val option: SortOption = SortOption.TITLE,
    val descending: Boolean = option.defaultDescending
)

data class GameSection(
    val label: String,
    val sidebarLabel: String,
    val games: List<GameListItem>
)

data class Section<T>(
    val label: String,
    val sidebarLabel: String,
    val items: List<T>
)

/**
 * Groups lifted above the chosen sort, for surfaces that want what you own or care about within
 * reach before the rest of the library. Both off is the plain sort, unchanged.
 */
data class SortPartition(
    val installedFirst: Boolean = false,
    val favoritesFirst: Boolean = false
) {
    val isEmpty: Boolean get() = !installedFirst && !favoritesFirst

    companion object {
        val NONE = SortPartition()
    }
}

fun computeSections(
    games: List<GameListItem>,
    sort: ActiveSort,
    partition: SortPartition = SortPartition.NONE
): List<GameSection> =
    computePartitionedSections(games, sort, GameListItemProps, partition)
        .map { GameSection(it.label, it.sidebarLabel, it.items) }

/**
 * Section a list, honouring [partition] before the sort.
 *
 * A lifted group keeps the chosen sort inside itself and stays at the top whichever direction the
 * sort runs, so flipping A-Z to Z-A reorders the library without burying what was lifted.
 */
fun <T> computePartitionedSections(
    items: List<T>,
    sort: ActiveSort,
    props: SortableProps<T>,
    partition: SortPartition = SortPartition.NONE
): List<Section<T>> {
    if (partition.isEmpty || sort.option == SortOption.LOCAL_AND_RECENT) return orderedSections(items, sort, props)

    val leading = mutableListOf<Section<T>>()
    var rest = items

    if (partition.installedFirst) {
        val (installed, others) = rest.partition { props.isInstalled(it) }
        if (installed.isNotEmpty()) {
            leading += Section("Installed", "Inst", flatOrdered(installed, sort, props))
        }
        rest = others
    }
    if (partition.favoritesFirst) {
        val (favorites, others) = rest.partition { props.isFavorite(it) }
        if (favorites.isNotEmpty()) {
            leading += Section("Favorites", "Favs", flatOrdered(favorites, sort, props))
        }
        rest = others
    }

    return leading + orderedSections(rest, sort, props)
}

private fun <T> orderedSections(
    items: List<T>,
    sort: ActiveSort,
    props: SortableProps<T>
): List<Section<T>> {
    val sections = computeGenericSections(items, sort, props)
    return if (sort.option == SortOption.LOCAL_AND_RECENT) sections else oriented(sections, sort.descending)
}

private fun <T> oriented(sections: List<Section<T>>, descending: Boolean): List<Section<T>> =
    if (descending) sections else sections.reversed()

fun <T> flatOrdered(
    items: List<T>,
    sort: ActiveSort,
    props: SortableProps<T>
): List<T> = orderedSections(items, sort, props).flatMap { it.items }

fun <T> titleOrdered(
    items: List<T>,
    descending: Boolean,
    sortTitle: (T) -> String
): List<T> = oriented(bucketByTitle(items, sortTitle), descending).flatMap { it.items }

private val HOME_TITLE_ORDER = ActiveSort(SortOption.TITLE, descending = false)

fun ownershipTier(isInstalled: Boolean, isFavorite: Boolean): Int = when {
    isInstalled && isFavorite -> 0
    isInstalled -> 1
    isFavorite -> 2
    else -> 3
}

fun <T> ownershipTier(item: T, props: SortableProps<T>): Int =
    ownershipTier(props.isInstalled(item), props.isFavorite(item))

fun <T> tieredByOwnership(items: List<T>, props: SortableProps<T>): List<T> =
    items.sortedBy { ownershipTier(it, props) }

fun <T> orderedForEveryGame(items: List<T>, props: SortableProps<T>): List<T> =
    tieredByOwnership(flatOrdered(items, HOME_TITLE_ORDER, props), props)

fun <T> computeGenericSections(
    items: List<T>,
    sort: ActiveSort,
    props: SortableProps<T>
): List<Section<T>> {
    return when (sort.option) {
        SortOption.TITLE -> bucketByTitle(items, props::sortTitle)
        SortOption.RATING -> bucketByRating(items, props)
        SortOption.USER_RATING -> bucketByUserRating(items, props)
        SortOption.DIFFICULTY -> bucketByDifficulty(items, props)
        SortOption.RELEASE_YEAR -> bucketByReleaseYear(items, props)
        SortOption.PLAY_COUNT -> bucketByPlayCount(items, props)
        SortOption.PLAY_TIME -> bucketByPlayTime(items, props)
        SortOption.LAST_PLAYED -> bucketByLastPlayed(items, props)
        SortOption.RECENTLY_ADDED -> bucketByRecentlyAdded(items, props)
        SortOption.LOCAL_AND_RECENT -> bucketByLocalAndRecent(items, props, sort.descending)
    }
}

fun <T> bucketByLocalAndRecent(
    items: List<T>,
    props: SortableProps<T>,
    recentFirst: Boolean = true
): List<Section<T>> {
    val collator = Collator.getInstance().apply { strength = Collator.SECONDARY }
    val order = localAndRecentOrder(props, recentFirst).thenBy(collator) { props.sortTitle(it) }
    val byTier = items.sortedWith(order).groupBy { ownershipTier(it, props) }
    return LOCAL_AND_RECENT_TIERS.mapIndexedNotNull { tier, (label, sidebarLabel) ->
        byTier[tier]?.let { Section(label, sidebarLabel, it) }
    }
}

fun <T> localAndRecentOrder(props: SortableProps<T>, recentFirst: Boolean = true): Comparator<T> =
    compareBy<T> { ownershipTier(it, props) }
        .thenBy { props.lastPlayedEpochMilli(it) == null }
        .thenBy { item -> props.lastPlayedEpochMilli(item)?.let { if (recentFirst) -it else it } ?: 0L }

fun <T> localAndRecentJumpLabel(item: T, props: SortableProps<T>): String =
    LOCAL_AND_RECENT_TIERS[ownershipTier(item, props)].second

private val LOCAL_AND_RECENT_TIERS = listOf(
    "Installed Favorites" to "Inst+Fav",
    "Installed" to "Inst",
    "Favorites" to "Favs",
    "Everything Else" to "Rest"
)

interface SortableProps<T> {
    fun isInstalled(item: T): Boolean
    fun isFavorite(item: T): Boolean
    fun sortTitle(item: T): String
    fun rating(item: T): Float?
    fun userRating(item: T): Int
    fun userDifficulty(item: T): Int
    fun releaseYear(item: T): Int?
    fun playCount(item: T): Int
    fun playTimeMinutes(item: T): Int
    fun lastPlayedEpochMilli(item: T): Long?
    fun addedAtEpochMilli(item: T): Long
}

object GameEntityProps : SortableProps<com.nendo.argosy.data.local.entity.GameEntity> {
    override fun isInstalled(item: com.nendo.argosy.data.local.entity.GameEntity) =
        item.localPath != null || item.playableInPeanuts
    override fun isFavorite(item: com.nendo.argosy.data.local.entity.GameEntity) = item.isFavorite
    override fun sortTitle(item: com.nendo.argosy.data.local.entity.GameEntity) = item.sortTitle
    override fun rating(item: com.nendo.argosy.data.local.entity.GameEntity) = item.rating
    override fun userRating(item: com.nendo.argosy.data.local.entity.GameEntity) = item.userRating
    override fun userDifficulty(item: com.nendo.argosy.data.local.entity.GameEntity) = item.userDifficulty
    override fun releaseYear(item: com.nendo.argosy.data.local.entity.GameEntity) = item.releaseYear
    override fun playCount(item: com.nendo.argosy.data.local.entity.GameEntity) = item.playCount
    override fun playTimeMinutes(item: com.nendo.argosy.data.local.entity.GameEntity) = item.playTimeMinutes
    override fun lastPlayedEpochMilli(item: com.nendo.argosy.data.local.entity.GameEntity) =
        item.lastPlayed?.toEpochMilli()
    override fun addedAtEpochMilli(item: com.nendo.argosy.data.local.entity.GameEntity) =
        item.addedAt.toEpochMilli()
}

object GameListItemProps : SortableProps<GameListItem> {
    override fun isInstalled(item: GameListItem) =
        item.localPath != null || item.playableInPeanuts || item.hasOtherVersion
    override fun isFavorite(item: GameListItem) = item.isFavorite
    override fun sortTitle(item: GameListItem) = item.sortTitle
    override fun rating(item: GameListItem) = item.rating
    override fun userRating(item: GameListItem) = item.userRating
    override fun userDifficulty(item: GameListItem) = item.userDifficulty
    override fun releaseYear(item: GameListItem) = item.releaseYear
    override fun playCount(item: GameListItem) = item.playCount
    override fun playTimeMinutes(item: GameListItem) = item.playTimeMinutes
    override fun lastPlayedEpochMilli(item: GameListItem) = item.lastPlayed?.toEpochMilli()
    override fun addedAtEpochMilli(item: GameListItem) = item.addedAt.toEpochMilli()
}

private fun <T> bucketByTitle(items: List<T>, sortTitle: (T) -> String): List<Section<T>> {
    val collator = Collator.getInstance().apply { strength = Collator.SECONDARY }
    val sorted = items
        .map { it to collator.getCollationKey(sortTitle(it)) }
        .sortedBy { (_, key) -> key }
        .map { (item, _) -> item }
    val grouped = sorted.groupBy { item ->
        val first = sortTitle(item).uppercase().firstOrNull()
        if (first != null && first.isLetter()) first.toString() else "#"
    }
    val letterKeys = grouped.keys.filter { it != "#" }.sortedWith(collator.reversed())
    val orderedKeys = if (grouped.containsKey("#")) letterKeys + listOf("#") else letterKeys
    return orderedKeys.mapNotNull { key ->
        grouped[key]?.let { Section(label = key, sidebarLabel = key, items = it) }
    }
}

private fun <T> bucketByRating(items: List<T>, p: SortableProps<T>): List<Section<T>> {
    data class Tier(val label: String, val sidebarLabel: String, val range: IntRange?)
    val tiers = listOf(
        Tier("90+", "90+", 90..100),
        Tier("80-89", "80+", 80..89),
        Tier("70-79", "70+", 70..79),
        Tier("60-69", "60+", 60..69),
        Tier("50-59", "50+", 50..59),
        Tier("Under 50", "<50", 0..49),
        Tier("Unrated", "N/A", null)
    )
    val sorted = items.sortedByDescending { p.rating(it) ?: -1f }
    return tiers.mapNotNull { tier ->
        val matching = sorted.filter { item ->
            val r = p.rating(item)
            if (tier.range == null) r == null
            else r != null && r.toInt() in tier.range
        }
        if (matching.isNotEmpty()) Section(tier.label, tier.sidebarLabel, matching) else null
    }
}

private fun <T> bucketByUserRating(items: List<T>, p: SortableProps<T>): List<Section<T>> {
    val sorted = items.sortedByDescending { p.userRating(it) }
    val buckets = (10 downTo 1).mapNotNull { value ->
        val matching = sorted.filter { p.userRating(it) == value }
        if (matching.isNotEmpty()) Section("$value", "$value", matching) else null
    }
    val unrated = sorted.filter { p.userRating(it) == 0 }
    return if (unrated.isNotEmpty()) buckets + Section("Unrated", "N/A", unrated) else buckets
}

private fun <T> bucketByDifficulty(items: List<T>, p: SortableProps<T>): List<Section<T>> {
    val sorted = items.sortedByDescending { p.userDifficulty(it) }
    val buckets = (10 downTo 1).mapNotNull { value ->
        val matching = sorted.filter { p.userDifficulty(it) == value }
        if (matching.isNotEmpty()) Section("$value", "$value", matching) else null
    }
    val unrated = sorted.filter { p.userDifficulty(it) == 0 }
    return if (unrated.isNotEmpty()) buckets + Section("Unrated", "N/A", unrated) else buckets
}

private fun <T> bucketByReleaseYear(items: List<T>, p: SortableProps<T>): List<Section<T>> {
    data class Decade(val label: String, val sidebarLabel: String, val range: IntRange?)
    val decades = listOf(
        Decade("2020s", "20s", 2020..2029),
        Decade("2010s", "10s", 2010..2019),
        Decade("2000s", "00s", 2000..2009),
        Decade("1990s", "90s", 1990..1999),
        Decade("1980s", "80s", 1980..1989),
        Decade("Older", "Older", 0..1979),
        Decade("Unknown", "N/A", null)
    )
    val sorted = items.sortedByDescending { p.releaseYear(it) ?: 0 }
    return decades.mapNotNull { decade ->
        val matching = sorted.filter { item ->
            val y = p.releaseYear(item)
            if (decade.range == null) y == null
            else y != null && y in decade.range
        }
        if (matching.isNotEmpty()) Section(decade.label, decade.sidebarLabel, matching) else null
    }
}

private fun <T> bucketByPlayCount(items: List<T>, p: SortableProps<T>): List<Section<T>> {
    data class Tier(val label: String, val sidebarLabel: String, val min: Int, val max: Int)
    val tiers = listOf(
        Tier("50+", "50+", 50, Int.MAX_VALUE),
        Tier("20-49", "20+", 20, 49),
        Tier("10-19", "10+", 10, 19),
        Tier("5-9", "5+", 5, 9),
        Tier("1-4", "1+", 1, 4),
        Tier("Never Played", "0", 0, 0)
    )
    val sorted = items.sortedByDescending { p.playCount(it) }
    return tiers.mapNotNull { tier ->
        val matching = sorted.filter { p.playCount(it) in tier.min..tier.max }
        if (matching.isNotEmpty()) Section(tier.label, tier.sidebarLabel, matching) else null
    }
}

private fun <T> bucketByPlayTime(items: List<T>, p: SortableProps<T>): List<Section<T>> {
    data class Tier(val label: String, val sidebarLabel: String, val minMinutes: Int, val maxMinutes: Int)
    val tiers = listOf(
        Tier("100+ hrs", "100h+", 6000, Int.MAX_VALUE),
        Tier("50-99 hrs", "50h+", 3000, 5999),
        Tier("20-49 hrs", "20h+", 1200, 2999),
        Tier("10-19 hrs", "10h+", 600, 1199),
        Tier("5-9 hrs", "5h+", 300, 599),
        Tier("1-4 hrs", "1h+", 60, 299),
        Tier("Under 1 hr", "<1h", 1, 59),
        Tier("Never Played", "0", 0, 0)
    )
    val sorted = items.sortedByDescending { p.playTimeMinutes(it) }
    return tiers.mapNotNull { tier ->
        val matching = sorted.filter { p.playTimeMinutes(it) in tier.minMinutes..tier.maxMinutes }
        if (matching.isNotEmpty()) Section(tier.label, tier.sidebarLabel, matching) else null
    }
}

private fun <T> bucketByLastPlayed(items: List<T>, p: SortableProps<T>): List<Section<T>> {
    val now = Instant.now()
    val todayStart = now.truncatedTo(ChronoUnit.DAYS)
    val weekStart = todayStart.minus(7, ChronoUnit.DAYS)
    val monthStart = todayStart.minus(30, ChronoUnit.DAYS)
    val yearStart = todayStart.minus(365, ChronoUnit.DAYS)

    val todayMs = todayStart.toEpochMilli()
    val weekMs = weekStart.toEpochMilli()
    val monthMs = monthStart.toEpochMilli()
    val yearMs = yearStart.toEpochMilli()

    val sorted = items.sortedByDescending { p.lastPlayedEpochMilli(it) ?: 0L }

    data class Bucket(val label: String, val sidebarLabel: String, val predicate: (T) -> Boolean)
    val buckets = listOf(
        Bucket("Today", "Today") { val lp = p.lastPlayedEpochMilli(it); lp != null && lp > todayMs },
        Bucket("This Week", "Week") { val lp = p.lastPlayedEpochMilli(it); lp != null && lp > weekMs && lp <= todayMs },
        Bucket("This Month", "Month") { val lp = p.lastPlayedEpochMilli(it); lp != null && lp > monthMs && lp <= weekMs },
        Bucket("This Year", "Year") { val lp = p.lastPlayedEpochMilli(it); lp != null && lp > yearMs && lp <= monthMs },
        Bucket("Older", "Older") { val lp = p.lastPlayedEpochMilli(it); lp != null && lp <= yearMs },
        Bucket("Never Played", "Never") { p.lastPlayedEpochMilli(it) == null }
    )
    return buckets.mapNotNull { bucket ->
        val matching = sorted.filter(bucket.predicate)
        if (matching.isNotEmpty()) Section(bucket.label, bucket.sidebarLabel, matching) else null
    }
}

private fun <T> bucketByRecentlyAdded(items: List<T>, p: SortableProps<T>): List<Section<T>> {
    val now = Instant.now()
    val weekMs = now.minus(7, ChronoUnit.DAYS).toEpochMilli()
    val monthMs = now.minus(30, ChronoUnit.DAYS).toEpochMilli()
    val yearMs = now.minus(365, ChronoUnit.DAYS).toEpochMilli()

    val sorted = items.sortedByDescending { p.addedAtEpochMilli(it) }

    data class Bucket(val label: String, val sidebarLabel: String, val predicate: (T) -> Boolean)
    val buckets = listOf(
        Bucket("This Week", "Week") { p.addedAtEpochMilli(it) > weekMs },
        Bucket("This Month", "Month") { val a = p.addedAtEpochMilli(it); a > monthMs && a <= weekMs },
        Bucket("This Year", "Year") { val a = p.addedAtEpochMilli(it); a > yearMs && a <= monthMs },
        Bucket("Older", "Older") { p.addedAtEpochMilli(it) <= yearMs }
    )
    return buckets.mapNotNull { bucket ->
        val matching = sorted.filter(bucket.predicate)
        if (matching.isNotEmpty()) Section(bucket.label, bucket.sidebarLabel, matching) else null
    }
}
