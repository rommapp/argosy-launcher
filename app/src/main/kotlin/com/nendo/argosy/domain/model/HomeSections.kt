package com.nendo.argosy.domain.model

import org.json.JSONArray
import org.json.JSONObject

/**
 * The kinds of section Home is made of. Those that [repeat] have one section per thing in the
 * library, and stay together when a new one turns up. A new one of a kind that [followsSiblings]
 * starts hidden when all the others of its kind are.
 */
enum class HomeSectionGroup(val prefix: String, val repeat: Boolean, val followsSiblings: Boolean) {
    OVERVIEW("overview", repeat = false, followsSiblings = false),
    THEME("theme:", repeat = false, followsSiblings = false),
    PLATFORM("platform:", repeat = true, followsSiblings = true),
    COLLECTION("collection:", repeat = true, followsSiblings = false),
    LIBRARY("library:", repeat = true, followsSiblings = true),
    MEDIA("media:", repeat = false, followsSiblings = false)
}

/**
 * Names one section of Home in stored settings. It outlives a sync, since it holds no database id
 * of a platform.
 */
@JvmInline
value class HomeSectionKey(val value: String) {
    val group: HomeSectionGroup? get() = HomeSectionGroup.entries.firstOrNull { value.startsWith(it.prefix) }

    val platformSlug: String?
        get() = value.takeIf { group == HomeSectionGroup.PLATFORM }?.removePrefix(HomeSectionGroup.PLATFORM.prefix)?.substringBefore('/')

    val theme: HomeColumnTheme?
        get() = HomeColumnTheme.entries.firstOrNull { this == theme(it) }

    val media: HomeMediaColumnKind?
        get() = HomeMediaColumnKind.entries.firstOrNull { this == media(it) }

    companion object {
        /**
         * The page with a card for every other section. It stays hidden until the player shows it.
         */
        val OVERVIEW = HomeSectionKey(HomeSectionGroup.OVERVIEW.prefix)

        /**
         * The Library's card for every game, which Home has no section for.
         */
        val ALL_GAMES = HomeSectionKey("all-games")
        val ANDROID = HomeSectionKey(HomeSectionGroup.PLATFORM.prefix + "android")
        val STEAM = HomeSectionKey(HomeSectionGroup.PLATFORM.prefix + "steam")

        fun theme(theme: HomeColumnTheme) = HomeSectionKey(HomeSectionGroup.THEME.prefix + theme.name)

        fun platform(slug: String, fsSlug: String?) =
            HomeSectionKey(HomeSectionGroup.PLATFORM.prefix + listOfNotNull(slug, fsSlug?.takeIf { it != slug }).joinToString("/"))

        fun collection(pin: PinnedCollection) = HomeSectionKey(
            HomeSectionGroup.COLLECTION.prefix + when (pin) {
                is PinnedCollection.Regular -> "${pin.collectionId}"
                is PinnedCollection.Virtual -> "${pin.type.name}/${pin.categoryName}"
            }
        )

        fun library(libraryId: String) = HomeSectionKey(HomeSectionGroup.LIBRARY.prefix + libraryId)

        fun media(kind: HomeMediaColumnKind) = HomeSectionKey(HomeSectionGroup.MEDIA.prefix + kind.name)

        /**
         * Stands for every section of [group] that is not listed by its own key.
         */
        fun everyOf(group: HomeSectionGroup) = HomeSectionKey("${group.prefix}*")
    }
}

/**
 * One section Home can show. [name] is null for a section the app itself names.
 */
data class HomeSection(val key: HomeSectionKey, val name: String? = null, val platformSlug: String? = null)

/**
 * Which sections Home shows and in what order, for every layout that lists sections. [order] names
 * shown and hidden ones alike, and is empty until the player changes it. A section missing from it
 * takes its place in the order it is offered in.
 */
data class HomeSections(
    val order: List<HomeSectionKey> = emptyList(),
    val hidden: Set<HomeSectionKey> = HIDDEN_AT_FIRST
) {
    fun isHidden(key: HomeSectionKey): Boolean {
        if (key in hidden) return true
        val group = key.group ?: return false
        if (key in order) return false
        if (key == HomeSectionKey.OVERVIEW || HomeSectionKey.everyOf(group) in hidden) return true
        if (!group.followsSiblings) return false
        val siblings = order.filter { it.group == group }
        return siblings.isNotEmpty() && siblings.all { it in hidden }
    }

    /**
     * [offered] in the player's order. [offered] comes in the layout's own order.
     */
    fun arrange(offered: List<HomeSectionKey>): List<HomeSectionKey> {
        val present = offered.toSet()
        val arranged = order.filterTo(mutableListOf()) { it in present }
        if (arranged.isEmpty()) return offered.distinct()
        val placed = arranged.toMutableSet()
        offered.forEachIndexed { index, key ->
            if (!placed.add(key)) return@forEachIndexed
            val sibling = key.group?.takeIf { it.repeat }?.let { group -> arranged.indexOfLast { it.group == group } } ?: -1
            val before = when {
                sibling >= 0 -> sibling
                (index + 1..offered.lastIndex).none { offered[it] in placed } -> arranged.lastIndex
                else -> (index - 1 downTo 0).firstNotNullOfOrNull { i -> arranged.indexOf(offered[i]).takeIf { it >= 0 } } ?: -1
            }
            arranged.add(before + 1, key)
        }
        return arranged
    }

    fun shown(offered: List<HomeSectionKey>): List<HomeSectionKey> = arrange(offered).filterNot(::isHidden)

    /**
     * These sections with the order and state of every one of [offered] written down, so later
     * changes to the layout's own order leave them alone.
     */
    fun settled(offered: List<HomeSectionKey>): HomeSections {
        val arranged = arrange(offered)
        val absent = order.filterNot { it in arranged.toSet() }
        val settledGroups = arranged.mapNotNull { it.group }.toSet()
        val kept = hidden.filterNot { key -> settledGroups.any { key == HomeSectionKey.everyOf(it) } }
        val merged = arranged.toMutableList()
        absent.forEach { key ->
            val previous = order.subList(0, order.indexOf(key)).lastOrNull { it in merged }
            merged.add(previous?.let { merged.indexOf(it) + 1 } ?: 0, key)
        }
        return HomeSections(merged, kept.toSet() + arranged.filter(::isHidden))
    }

    /**
     * Puts [key] at [index] of the shown or the hidden part, where [part] is that part as the player
     * sees it, without [key].
     */
    fun placing(key: HomeSectionKey, shown: Boolean, part: List<HomeSectionKey>, index: Int): HomeSections {
        val rest = order - key
        val target = when {
            part.isEmpty() -> rest.size
            index >= part.size -> rest.indexOf(part.last()) + 1
            else -> rest.indexOf(part[index.coerceAtLeast(0)])
        }
        return HomeSections(
            order = rest.take(target) + key + rest.drop(target),
            hidden = if (shown) hidden - key else hidden + key
        )
    }

    fun toJson(): JSONObject = JSONObject()
        .put(KEY_ORDER, JSONArray(order.map { it.value }))
        .put(KEY_HIDDEN, JSONArray(hidden.map { it.value }))

    companion object {
        val HIDDEN_AT_FIRST: Set<HomeSectionKey> = setOf(HomeSectionKey.media(HomeMediaColumnKind.CONTINUE_WATCHING))

        private const val KEY_ORDER = "order"
        private const val KEY_HIDDEN = "hidden"

        fun fromJson(json: JSONObject): HomeSections = HomeSections(
            order = json.optJSONArray(KEY_ORDER).keys().distinct(),
            hidden = if (json.has(KEY_HIDDEN)) json.optJSONArray(KEY_HIDDEN).keys().toSet() else HIDDEN_AT_FIRST
        )

        private fun JSONArray?.keys(): List<HomeSectionKey> =
            if (this == null) emptyList() else (0 until length()).map { HomeSectionKey(optString(it)) }.filter { it.value.isNotBlank() }
    }
}

/**
 * Whether this layout has a place for [key] at all.
 */
fun HomeLayoutKind.draws(key: HomeSectionKey): Boolean {
    val isColumns = this == HomeLayoutKind.COLUMNS
    return when (key.group) {
        HomeSectionGroup.THEME -> isColumns || key.theme in THEMES_IN_EVERY_LAYOUT
        HomeSectionGroup.LIBRARY -> showsOneRow
        HomeSectionGroup.MEDIA -> isColumns || showsOneRow
        HomeSectionGroup.PLATFORM, HomeSectionGroup.COLLECTION -> true
        HomeSectionGroup.OVERVIEW -> this == HomeLayoutKind.CAROUSEL || this == HomeLayoutKind.AUTO_GRID
        null -> false
    }
}

private val THEMES_IN_EVERY_LAYOUT =
    setOf(HomeColumnTheme.CONTINUE, HomeColumnTheme.RECOMMENDATIONS, HomeColumnTheme.FAVORITES)
