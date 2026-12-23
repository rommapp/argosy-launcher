package com.nendo.argosy.ui.screens.media

import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.data.model.ActiveSort
import com.nendo.argosy.data.model.SortOption
import com.nendo.argosy.data.model.SortableProps
import com.nendo.argosy.data.model.computePartitionedSections
import com.nendo.argosy.ui.components.filter.FilterCursor

private const val GENRE_SEPARATOR = ","
private const val RATING_SCALE = 10

/**
 * Which titles of a library are listed, by what the viewer has done with them. [forSeries] is false
 * for a state a whole show never has.
 */
enum class MediaShow(@StringRes val labelRes: Int, val forSeries: Boolean = true) {
    ALL(R.string.media_filter_show_all),
    UNWATCHED(R.string.media_filter_show_unwatched),
    IN_PROGRESS(R.string.media_filter_show_in_progress, forSeries = false),
    WATCHED(R.string.media_filter_show_watched),
    FAVORITES(R.string.media_filter_show_favorites),
    DOWNLOADED(R.string.media_filter_show_downloaded, forSeries = false);

    fun admits(item: MediaItemUi): Boolean = when (this) {
        ALL -> true
        UNWATCHED -> !item.played
        IN_PROGRESS -> item.hasResumePosition
        WATCHED -> item.played
        FAVORITES -> item.isFavorite
        DOWNLOADED -> item.isDownloaded
    }
}

val MEDIA_SORTS = listOf(
    SortOption.TITLE,
    SortOption.RELEASE_YEAR,
    SortOption.RATING,
    SortOption.RECENTLY_ADDED
)

data class MediaFilters(
    val sort: ActiveSort = ActiveSort(),
    val show: MediaShow = MediaShow.ALL,
    val genres: Set<String> = emptySet()
) {
    val activeCount: Int get() = MediaFilterCategory.entries.count(::isActive)

    fun isActive(category: MediaFilterCategory): Boolean = when (category) {
        MediaFilterCategory.SORT -> sort != ActiveSort()
        MediaFilterCategory.SHOW -> show != MediaShow.ALL
        MediaFilterCategory.GENRE -> genres.isNotEmpty()
    }

    fun admits(item: MediaItemUi): Boolean =
        show.admits(item) && (genres.isEmpty() || item.genreList.any { it in genres })
}

data class MediaSectionStart(val label: String, val index: Int)

/**
 * A library's titles in the order they are drawn. [sections] is where each group of the sort
 * begins, and [isFilteredOut] marks a library whose titles are all hidden by its filters.
 */
data class MediaListing(
    val items: List<MediaItemUi> = emptyList(),
    val sections: List<MediaSectionStart> = emptyList(),
    val isFilteredOut: Boolean = false
)

fun mediaListingOf(items: List<MediaItemUi>, filters: MediaFilters): MediaListing {
    val sections = computePartitionedSections(items.filter(filters::admits), filters.sort, MediaItemProps)
    var start = 0
    val starts = sections.map { section ->
        MediaSectionStart(section.sidebarLabel, start).also { start += section.items.size }
    }
    val listed = sections.flatMap { it.items }
    return MediaListing(listed, starts, isFilteredOut = listed.isEmpty() && items.isNotEmpty())
}

val MediaItemUi.genreList: List<String>
    get() = genres?.split(GENRE_SEPARATOR)?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()

fun mediaGenresOf(items: List<MediaItemUi>): List<String> =
    items.flatMapTo(sortedSetOf(String.CASE_INSENSITIVE_ORDER)) { it.genreList }.toList()

private object MediaItemProps : SortableProps<MediaItemUi> {
    override fun isInstalled(item: MediaItemUi) = item.isDownloaded
    override fun isFavorite(item: MediaItemUi) = item.isFavorite
    override fun sortTitle(item: MediaItemUi) = item.sortTitle
    override fun rating(item: MediaItemUi) = item.communityRating?.let { it * RATING_SCALE }
    override fun userRating(item: MediaItemUi) = 0
    override fun userDifficulty(item: MediaItemUi) = 0
    override fun releaseYear(item: MediaItemUi) = item.year
    override fun playCount(item: MediaItemUi) = 0
    override fun playTimeMinutes(item: MediaItemUi) = 0
    override fun lastPlayedEpochMilli(item: MediaItemUi): Long? = null
    override fun addedAtEpochMilli(item: MediaItemUi) = item.addedAtMillis
}

enum class MediaFilterCategory(@StringRes val labelRes: Int) {
    SORT(R.string.media_filter_category_sort),
    SHOW(R.string.media_filter_category_show),
    GENRE(R.string.media_filter_category_genre)
}

/**
 * The media library's filter drawer: its cursor and the filters it edits.
 */
data class MediaFilterPanel(
    val filters: MediaFilters = MediaFilters(),
    val genres: List<String> = emptyList(),
    val isSeriesLibrary: Boolean = false,
    val category: MediaFilterCategory = MediaFilterCategory.SORT,
    val optionIndex: Int = 0,
    override val inOptions: Boolean = false,
    val onClearAll: Boolean = false
) : FilterCursor<MediaFilterPanel> {
    override val self: MediaFilterPanel get() = this

    val shows: List<MediaShow> get() = MediaShow.entries.filter { it.forSeries || !isSeriesLibrary }

    val categories: List<MediaFilterCategory>
        get() = MediaFilterCategory.entries.filter { it != MediaFilterCategory.GENRE || genres.isNotEmpty() }

    val isMultiSelect: Boolean get() = category == MediaFilterCategory.GENRE

    val showsClearAll: Boolean get() = filters.activeCount > 0

    override val isClearAllFocused: Boolean get() = onClearAll && !inOptions && showsClearAll

    override val currentStopCount: Int
        get() = when (category) {
            MediaFilterCategory.SORT -> MEDIA_SORTS.size
            MediaFilterCategory.SHOW -> shows.size
            MediaFilterCategory.GENRE -> genres.size
        }

    fun isSelected(index: Int): Boolean = when (category) {
        MediaFilterCategory.SORT -> MEDIA_SORTS.getOrNull(index) == filters.sort.option
        MediaFilterCategory.SHOW -> shows.getOrNull(index) == filters.show
        MediaFilterCategory.GENRE -> genres.getOrNull(index) in filters.genres
    }

    fun withCategory(category: MediaFilterCategory): MediaFilterPanel {
        val moved = copy(category = category, onClearAll = false)
        val chosen = if (moved.isMultiSelect) 0 else (0 until moved.currentStopCount).firstOrNull(moved::isSelected)
        return moved.copy(optionIndex = chosen ?: 0)
    }

    override fun withFocus(inOptions: Boolean, onClearAll: Boolean): MediaFilterPanel =
        copy(inOptions = inOptions, onClearAll = onClearAll)

    override fun movedOption(delta: Int): MediaFilterPanel =
        copy(optionIndex = (optionIndex + delta).coerceIn(0, (currentStopCount - 1).coerceAtLeast(0)))

    override fun movedCategory(delta: Int): MediaFilterPanel {
        val at = categories.indexOf(category)
        if (delta > 0 && at == categories.lastIndex && showsClearAll) return copy(onClearAll = true)
        return withCategory(categories[(at + delta).coerceIn(0, categories.lastIndex)])
    }

    /**
     * The panel after the option under the cursor is chosen. Choosing the current sort again turns
     * its direction around.
     */
    fun confirmed(): MediaFilterPanel {
        val chosen = when (category) {
            MediaFilterCategory.SORT -> MEDIA_SORTS.getOrNull(optionIndex)?.let { option ->
                val current = filters.sort
                filters.copy(
                    sort = if (option == current.option) current.copy(descending = !current.descending) else ActiveSort(option)
                )
            }
            MediaFilterCategory.SHOW -> shows.getOrNull(optionIndex)?.let { filters.copy(show = it) }
            MediaFilterCategory.GENRE -> genres.getOrNull(optionIndex)?.let { genre ->
                filters.copy(genres = if (genre in filters.genres) filters.genres - genre else filters.genres + genre)
            }
        }
        return if (chosen == null) this else copy(filters = chosen)
    }

    fun categoryReset(): MediaFilterPanel = copy(
        filters = when (category) {
            MediaFilterCategory.SORT -> filters.copy(sort = ActiveSort())
            MediaFilterCategory.SHOW -> filters.copy(show = MediaShow.ALL)
            MediaFilterCategory.GENRE -> filters.copy(genres = emptySet())
        }
    )
}
