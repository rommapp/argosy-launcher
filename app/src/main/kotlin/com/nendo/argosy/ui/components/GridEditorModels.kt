package com.nendo.argosy.ui.components

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.data.local.entity.PageAudioKind
import com.nendo.argosy.data.local.entity.PageBackgroundKind
import com.nendo.argosy.data.model.SortOption
import com.nendo.argosy.data.model.SourceFilter
import com.nendo.argosy.ui.common.folderOutlineLabelRes
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.domain.model.CustomGridConfig
import com.nendo.argosy.domain.model.CustomGridShape
import com.nendo.argosy.domain.model.FeatureTileKind
import com.nendo.argosy.domain.model.FolderAccent
import com.nendo.argosy.domain.model.FolderAppearance
import com.nendo.argosy.domain.model.FolderBackdropStyle
import com.nendo.argosy.domain.model.FolderCoverStyle
import com.nendo.argosy.domain.model.FolderMemberSize
import com.nendo.argosy.domain.model.TileImageSource
import com.nendo.argosy.domain.model.isDecor
import com.nendo.argosy.domain.model.GRID_AXIS_STEPS
import com.nendo.argosy.domain.model.GridAxis
import com.nendo.argosy.domain.model.HomeTile
import com.nendo.argosy.domain.model.HomeTileAutoAdd
import com.nendo.argosy.domain.model.HomeTileTargetRef
import com.nendo.argosy.domain.model.StickerOutlineColor
import com.nendo.argosy.domain.model.StickerOutlineWidth
import com.nendo.argosy.domain.model.TileCoverScale
import com.nendo.argosy.domain.model.TileLook
import com.nendo.argosy.domain.model.TileRect
import com.nendo.argosy.domain.model.acceptsCustomCover
import com.nendo.argosy.domain.model.customCover
import com.nendo.argosy.domain.model.tileLook
import com.nendo.argosy.domain.model.measuresFillRows
import com.nendo.argosy.domain.model.stepIndex
import com.nendo.argosy.domain.model.stepped
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

/**
 * The editor's zoom levels, innermost first. [FOLDER] is the inside of an opened hand folder, whose
 * pill segment carries the folder's own name.
 */
enum class EditorLevel(@StringRes val labelRes: Int) {
    FOLDER(R.string.home_editor_level_folder),
    TILE(R.string.home_editor_level_tile),
    PAGE(R.string.home_editor_level_page),
    ALL(R.string.home_editor_level_all)
}

/**
 * The level's name in the pill. A scrolling grid has sections where a paged grid has pages.
 */
@StringRes
fun EditorLevel.labelFor(scrolling: Boolean): Int =
    if (this == EditorLevel.PAGE && scrolling) R.string.home_editor_level_section else labelRes

enum class EditorArea { GRID, PILL, STRIP }

/**
 * The strip card engaged by confirm, whose value the d-pad then changes. [entryValue] is what Back
 * restores, null when the setting was unset; [entryConfig] is the All pages config Back restores for
 * an All pages card. [draft] is the option a [DRAFT_CHOICE_CARDS] card is moved to, applied only when
 * confirm keeps it.
 */
data class EditorSolo(
    val cardId: EditorCardId,
    val entryValue: Int?,
    val entryConfig: CustomGridConfig? = null,
    val draft: Int? = null
)

/**
 * [thumbIndex] is the page thumbnail the d-pad is on at the All pages level, where the grid area is
 * the row of thumbnails. [draftConfig] is an All pages change the cards already show and the grid
 * has not yet been laid out with.
 */
data class GridEditorState(
    val level: EditorLevel = EditorLevel.TILE,
    val area: EditorArea = EditorArea.GRID,
    val cardIndex: Int = 0,
    val solo: EditorSolo? = null,
    val thumbIndex: Int = 0,
    val draftConfig: CustomGridConfig? = null
)

/**
 * The All pages cards, whose changes wait for the value to settle before the grid is laid out again.
 */
val GRID_CONFIG_CARDS: Set<EditorCardId> = setOf(
    EditorCardId.COLUMNS,
    EditorCardId.ROWS,
    EditorCardId.EMPTY_SLOTS,
    EditorCardId.AUTO_FIT,
    EditorCardId.AUTO_ADD,
    EditorCardId.KEEP_PAGES
)

/**
 * The tile cards whose engagement lifts the tile, dropping it when kept and putting it back when
 * reverted.
 */
val SPAN_CARDS: Set<EditorCardId> = setOf(EditorCardId.WIDTH, EditorCardId.HEIGHT)

/**
 * Choice cards whose options open a chooser or discard a picture, so a step only moves a draft.
 */
val DRAFT_CHOICE_CARDS: Set<EditorCardId> = setOf(EditorCardId.COVER, EditorCardId.RA_MODE)

/**
 * The All pages config the cards show: a pending draft, else the applied config.
 */
val CustomGridState.shownGridConfig: CustomGridConfig
    get() = editor?.draftConfig ?: gridConfig

enum class EditorCardId {
    WIDTH,
    HEIGHT,
    LOOK,
    OUTLINE_WIDTH,
    COVER,
    NAME,
    RA_MODE,
    FILTER_SOURCE,
    FILTER_PLATFORMS,
    FILTER_GENRES,
    FILTER_SERIES,
    FILTER_DEVELOPERS,
    FILTER_PLAYERS,
    FILTER_SORT,
    FILTER_SORT_ORDER,
    FILTER_RELEASE_YEAR,
    FILTER_PLAY_STATUS,
    FILTER_RECENTLY_ADDED,
    FILTER_RA_PROGRESS,
    FILTER_DOWNLOADED_ONLY,
    FILTER_NEVER_PLAYED,
    QUEUE_START,
    QUEUE_FINISHED,
    QUEUE_NEXT,
    PLAYLIST,
    FOLDER,
    OPEN,
    FOLDER_COVER,
    FOLDER_COVER_PICTURE,
    FOLDER_OUTLINE,
    FOLDER_NAME,
    FOLDER_BACKDROP,
    FOLDER_BACKDROP_PICTURE,
    FOLDER_ACCENT,
    FOLDER_SIZE,
    RENAME,
    PICTURE,
    TAKE_OUT,
    REMOVE,
    BACKDROP,
    MUSIC,
    HIDDEN_TILES,
    DELETE_PAGE,
    BLUR,
    DIM,
    FOCUS_GAME,
    NEW_SECTION,
    DELETE_SECTION,
    COLUMNS,
    ROWS,
    EMPTY_SLOTS,
    AUTO_FIT,
    AUTO_ADD,
    KEEP_PAGES,
    BUTTONS
}

sealed interface EditorValue {
    data class Text(@StringRes val res: Int) : EditorValue
    data class Count(val value: Int) : EditorValue
    data class Quantity(@PluralsRes val res: Int, val count: Int) : EditorValue

    /**
     * A value named by the user's own data, such as a track's file name, shown as it is.
     */
    data class Named(val name: String) : EditorValue

    /**
     * A value that reads [themeRes] while the theme draws a backdrop of its own and [noneRes] while
     * nothing draws.
     */
    data class ThemeOrNone(@StringRes val themeRes: Int, @StringRes val noneRes: Int) : EditorValue

    data class Formatted(@StringRes val res: Int, val args: List<Any>) : EditorValue
}

val TileFilterRow.cardId: EditorCardId
    get() = when (this) {
        TileFilterRow.SOURCE -> EditorCardId.FILTER_SOURCE
        TileFilterRow.PLATFORMS -> EditorCardId.FILTER_PLATFORMS
        TileFilterRow.GENRES -> EditorCardId.FILTER_GENRES
        TileFilterRow.SERIES -> EditorCardId.FILTER_SERIES
        TileFilterRow.DEVELOPERS -> EditorCardId.FILTER_DEVELOPERS
        TileFilterRow.PLAYERS -> EditorCardId.FILTER_PLAYERS
        TileFilterRow.SORT -> EditorCardId.FILTER_SORT
        TileFilterRow.SORT_ORDER -> EditorCardId.FILTER_SORT_ORDER
        TileFilterRow.RELEASE_YEAR -> EditorCardId.FILTER_RELEASE_YEAR
        TileFilterRow.PLAY_STATUS -> EditorCardId.FILTER_PLAY_STATUS
        TileFilterRow.RECENTLY_ADDED -> EditorCardId.FILTER_RECENTLY_ADDED
        TileFilterRow.RA_PROGRESS -> EditorCardId.FILTER_RA_PROGRESS
        TileFilterRow.DOWNLOADED_ONLY -> EditorCardId.FILTER_DOWNLOADED_ONLY
        TileFilterRow.NEVER_PLAYED -> EditorCardId.FILTER_NEVER_PLAYED
    }

val EditorCardId.filterRow: TileFilterRow?
    get() = TileFilterRow.entries.firstOrNull { it.cardId == this }

/**
 * The value labels of a single-choice filter row, in option order.
 */
fun filterChoiceLabels(row: TileFilterRow): List<Int> = when (row) {
    TileFilterRow.SOURCE -> SourceFilter.entries.map { it.labelRes }
    TileFilterRow.PLAYERS -> PLAYER_CHOICES.map { it?.labelRes ?: R.string.ui_feature_setup_any }
    TileFilterRow.SORT -> SortOption.entries.map { it.labelRes }
    TileFilterRow.SORT_ORDER -> listOf(R.string.ui_feature_setup_sort_ascending, R.string.ui_feature_setup_sort_descending)
    TileFilterRow.RELEASE_YEAR -> ReleaseYearPreset.entries.map { it.labelRes }
    TileFilterRow.RA_PROGRESS -> RA_PROGRESS_CHOICES.map { it?.labelRes ?: R.string.ui_feature_setup_any }
    else -> emptyList()
}

/**
 * One setting in the editor's card strip. Confirm engages a [Choice], [Stepper] or [Slider], whose
 * value the d-pad then changes until confirm keeps it or Back restores it; confirm flips a [Toggle],
 * runs a [Picker], and a [Destructive] card commits only on a held confirm.
 */
sealed interface EditorCard {
    val id: EditorCardId

    @get:StringRes
    val labelRes: Int

    /**
     * [display] names the stored choice in place of its option label, and [detail] is a second line
     * under it. Both are dropped once a draft moves off the stored choice.
     */
    data class Choice(
        override val id: EditorCardId,
        @StringRes override val labelRes: Int,
        val options: List<Int>,
        val selected: Int,
        val display: EditorValue? = null,
        val detail: EditorValue? = null
    ) : EditorCard

    data class Toggle(
        override val id: EditorCardId,
        @StringRes override val labelRes: Int,
        val on: Boolean
    ) : EditorCard

    data class Stepper(
        override val id: EditorCardId,
        @StringRes override val labelRes: Int,
        val value: Int,
        val min: Int,
        val max: Int,
        val display: EditorValue
    ) : EditorCard

    /**
     * A null [value] is unset. A slider naming [unsetRes] reads one step below [min] as unset, so
     * the slider itself is the way back to it. A slider naming [disabledRes] has nothing to act on,
     * shows that reason in place of its value and cannot be engaged.
     */
    data class Slider(
        override val id: EditorCardId,
        @StringRes override val labelRes: Int,
        val value: Int?,
        val min: Int,
        val max: Int,
        val step: Int,
        @StringRes val unsetRes: Int? = null,
        @StringRes val disabledRes: Int? = null
    ) : EditorCard

    data class Picker(
        override val id: EditorCardId,
        @StringRes override val labelRes: Int,
        val display: EditorValue? = null
    ) : EditorCard

    data class Destructive(
        override val id: EditorCardId,
        @StringRes override val labelRes: Int,
        @StringRes val holdHintRes: Int
    ) : EditorCard
}

val EditorCard.isAdjustable: Boolean
    get() = this is EditorCard.Choice || this is EditorCard.Toggle || this is EditorCard.Stepper

/**
 * Whether confirm engages the card for the d-pad to change its value.
 */
val EditorCard.engages: Boolean
    get() = this is EditorCard.Choice || this is EditorCard.Stepper ||
        (this is EditorCard.Slider && disabledRes == null)

val EditorCard.Slider.lowest: Int
    get() = if (unsetRes != null) min - step else min

/**
 * Where the slider's thumb sits: its value, or [lowest] while unset.
 */
val EditorCard.Slider.position: Int
    get() = value ?: lowest

/**
 * The value a thumb at [position] stands for, clamped to the track; null below [EditorCard.Slider.min]
 * on a slider that can be unset.
 */
fun EditorCard.Slider.valueAt(position: Int): Int? {
    val clamped = position.coerceIn(lowest, max)
    return if (clamped < min) null else clamped
}

val LOOK_COVER_SCALES: List<TileCoverScale> = listOf(TileCoverScale.CROP, TileCoverScale.FIT)

/**
 * The sticker look options in order: no outline first, then one entry per outline colour.
 */
val LOOK_STICKER_OUTLINES: List<StickerOutlineColor?> = listOf(null) + StickerOutlineColor.entries

/**
 * The cards the strip shows for [state]'s current level.
 */
fun editorCards(state: CustomGridState): List<EditorCard> {
    val cards = when (state.editor?.level ?: EditorLevel.TILE) {
        EditorLevel.FOLDER -> state.focusedFolderMember?.let { memberCards(it) }.orEmpty()
        EditorLevel.TILE -> state.focusedTile?.let { tileCards(state, it) }.orEmpty()
        EditorLevel.PAGE -> pageCards(state)
        EditorLevel.ALL -> allCards(state)
    }
    val solo = state.editor?.solo ?: return cards
    val draft = solo.draft ?: return cards
    return cards.map { card ->
        if (card is EditorCard.Choice && card.id == solo.cardId) {
            val shown = draft.coerceIn(0, card.options.lastIndex)
            if (shown == card.selected) card else card.copy(selected = shown, display = null, detail = null)
        } else {
            card
        }
    }
}

fun tileCards(state: CustomGridState, tile: HomeTile): List<EditorCard> = buildList {
    val target = tile.target
    add(widthCard(state, tile))
    add(heightCard(state, tile))
    lookCard(tile)?.let { add(it) }
    if (target.isDecor) add(EditorCard.Picker(EditorCardId.PICTURE, R.string.home_editor_card_picture))
    val sticker = target as? HomeTileTargetRef.Sticker
    if (sticker != null && sticker.outline.enabled) {
        add(
            EditorCard.Choice(
                id = EditorCardId.OUTLINE_WIDTH,
                labelRes = R.string.home_editor_card_outline,
                options = StickerOutlineWidth.entries.map { it.editorLabelRes },
                selected = sticker.outline.width.ordinal
            )
        )
    }
    val drawsStack = stackableLook(tile) == TileLook.STACK
    if (target.acceptsCustomCover && !drawsStack) {
        add(
            EditorCard.Choice(
                id = EditorCardId.COVER,
                labelRes = R.string.home_editor_card_cover,
                options = listOf(R.string.home_editor_value_cover_default, R.string.home_editor_value_cover_custom),
                selected = if (target.customCover == null) 0 else COVER_CUSTOM
            )
        )
    }
    val collection = target as? HomeTileTargetRef.Collection
    if (collection != null && collection.coverSource != null && collection.focusGameId == null && !drawsStack) {
        add(EditorCard.Toggle(EditorCardId.NAME, R.string.home_editor_card_name, collection.showName))
    }
    raModeCard(state, tile)?.let { add(it) }
    addAll(filterCards(state, target))
    if (collection != null) {
        if (collection.focusGameId == null) {
            add(EditorCard.Picker(EditorCardId.QUEUE_START, R.string.home_editor_card_queue_start))
        } else {
            add(EditorCard.Picker(EditorCardId.QUEUE_FINISHED, R.string.home_editor_card_queue_finished))
            add(EditorCard.Picker(EditorCardId.QUEUE_NEXT, R.string.home_editor_card_queue_next))
        }
    }
    if ((target as? HomeTileTargetRef.Media)?.playMode != null) {
        add(EditorCard.Picker(EditorCardId.PLAYLIST, R.string.home_editor_card_playlist))
    }
    when {
        target is HomeTileTargetRef.Folder -> {
            if (target.rule == null) add(EditorCard.Picker(EditorCardId.OPEN, R.string.home_editor_card_open))
            addAll(folderCards(target.appearance))
            add(EditorCard.Picker(EditorCardId.RENAME, R.string.home_editor_card_rename))
        }
        !target.isDecor -> add(EditorCard.Picker(EditorCardId.FOLDER, R.string.home_editor_card_folder))
    }
    add(removeCard())
}

private fun removeCard(): EditorCard.Destructive =
    EditorCard.Destructive(EditorCardId.REMOVE, R.string.home_editor_card_remove, R.string.home_footer_editor_hold_remove)

/**
 * How a folder looks on the grid and once opened. A picture card appears only while its style draws
 * a picture, and the outline only on a sticker cover.
 */
fun folderCards(appearance: FolderAppearance): List<EditorCard> = buildList {
    add(
        EditorCard.Choice(
            id = EditorCardId.FOLDER_COVER,
            labelRes = R.string.ui_folder_appearance_cover,
            options = FolderCoverStyle.entries.map { it.labelRes },
            selected = appearance.cover.ordinal
        )
    )
    if (appearance.cover != FolderCoverStyle.MOSAIC) {
        add(
            EditorCard.Picker(
                EditorCardId.FOLDER_COVER_PICTURE,
                R.string.ui_folder_appearance_cover_picture,
                pictureValue(appearance.coverSource)
            )
        )
    }
    if (appearance.cover == FolderCoverStyle.STICKER) {
        val outline = appearance.coverOutline
        add(
            EditorCard.Choice(
                id = EditorCardId.FOLDER_OUTLINE,
                labelRes = R.string.ui_folder_appearance_outline,
                options = LOOK_STICKER_OUTLINES.map { folderOutlineLabelRes(it) },
                selected = if (outline.enabled) LOOK_STICKER_OUTLINES.indexOf(outline.color) else 0
            )
        )
    }
    add(EditorCard.Toggle(EditorCardId.FOLDER_NAME, R.string.ui_folder_appearance_show_name, appearance.showName))
    add(
        EditorCard.Choice(
            id = EditorCardId.FOLDER_BACKDROP,
            labelRes = R.string.ui_folder_appearance_backdrop,
            options = FolderBackdropStyle.entries.map { it.labelRes },
            selected = appearance.backdrop.ordinal
        )
    )
    if (appearance.backdrop == FolderBackdropStyle.IMAGE) {
        add(
            EditorCard.Picker(
                EditorCardId.FOLDER_BACKDROP_PICTURE,
                R.string.ui_folder_appearance_backdrop_picture,
                pictureValue(appearance.backdropSource)
            )
        )
    }
    add(
        EditorCard.Choice(
            id = EditorCardId.FOLDER_ACCENT,
            labelRes = R.string.ui_folder_appearance_accent,
            options = FolderAccent.entries.map { it.labelRes },
            selected = appearance.accent.ordinal
        )
    )
    add(
        EditorCard.Choice(
            id = EditorCardId.FOLDER_SIZE,
            labelRes = R.string.ui_folder_appearance_member_size,
            options = FolderMemberSize.entries.map { it.labelRes },
            selected = appearance.memberSize.ordinal
        )
    )
}

private fun pictureValue(source: TileImageSource?): EditorValue = EditorValue.Text(
    if (source == null) R.string.ui_folder_appearance_picture_none else R.string.ui_folder_appearance_picture_chosen
)

/**
 * The cards for the member of an opened hand folder: its look, taking it back out onto the page, and
 * removing it.
 */
fun memberCards(member: HomeTile): List<EditorCard> = buildList {
    lookCard(member)?.let { add(it) }
    add(EditorCard.Picker(EditorCardId.TAKE_OUT, R.string.home_editor_card_take_out))
    add(removeCard())
}

/**
 * The settings of the page shown, or of the section holding the cursor on a scrolling grid: its
 * look and sound, the tiles this screen cannot draw, and creating or deleting pages and sections.
 */
fun pageCards(state: CustomGridState): List<EditorCard> = buildList {
    if (state.isOnAddPage) return@buildList
    val look = state.currentPageSettings
    val lookStep = ComponentDefaults.GridEditor.lookSliderStep
    add(EditorCard.Picker(EditorCardId.BACKDROP, R.string.home_editor_card_backdrop, backdropValue(look)))
    add(
        EditorCard.Slider(
            id = EditorCardId.BLUR,
            labelRes = R.string.home_editor_card_blur,
            value = look.blurPercent,
            min = 0,
            max = PAGE_LOOK_PERCENT_MAX,
            step = lookStep,
            unsetRes = R.string.home_editor_value_blur_default,
            disabledRes = R.string.home_editor_value_blur_images_only.takeUnless { look.blursBackdrop }
        )
    )
    add(
        EditorCard.Slider(
            id = EditorCardId.DIM,
            labelRes = R.string.home_editor_card_dim,
            value = look.dimPercent,
            min = 0,
            max = PAGE_LOOK_PERCENT_MAX,
            step = lookStep,
            unsetRes = R.string.home_editor_value_dim_default,
            disabledRes = R.string.home_editor_value_dim_no_backdrop.takeUnless { look.dimsBackdrop }
        )
    )
    add(EditorCard.Picker(EditorCardId.MUSIC, R.string.home_editor_card_music, musicValue(look)))
    if (state.focusedCollection?.focusGameId != null) {
        add(EditorCard.Picker(EditorCardId.FOCUS_GAME, R.string.home_editor_card_focus_game))
    }
    if (state.hiddenTiles.isNotEmpty()) {
        add(
            EditorCard.Picker(
                EditorCardId.HIDDEN_TILES,
                R.string.home_editor_card_hidden,
                EditorValue.Count(state.hiddenTiles.size)
            )
        )
    }
    if (state.newSectionStart != null) {
        add(EditorCard.Picker(EditorCardId.NEW_SECTION, R.string.home_editor_card_new_section))
    }
    if (state.canDeleteSection) {
        add(
            EditorCard.Destructive(
                EditorCardId.DELETE_SECTION,
                R.string.home_editor_card_delete_section,
                R.string.home_footer_editor_hold_delete_section
            )
        )
    }
    if (state.canDeletePage) {
        add(
            EditorCard.Destructive(
                EditorCardId.DELETE_PAGE,
                R.string.home_editor_card_delete_page,
                R.string.home_footer_editor_hold_delete
            )
        )
    }
}

/**
 * What the Backdrop card reads for a page or section: the kind of backdrop it draws, or with none of
 * its own the theme's backdrop showing through.
 */
fun backdropValue(look: GridPageSettings): EditorValue = when (look.backgroundKind) {
    PageBackgroundKind.NONE -> EditorValue.ThemeOrNone(
        themeRes = R.string.home_editor_value_backdrop_theme,
        noneRes = R.string.home_editor_value_backdrop_none
    )
    PageBackgroundKind.FILE -> EditorValue.Text(R.string.home_editor_value_backdrop_image)
    PageBackgroundKind.GAME_ART -> EditorValue.Text(R.string.home_editor_value_backdrop_game_art)
    PageBackgroundKind.COVER_GLOW -> EditorValue.Text(R.string.home_editor_value_backdrop_cover_glow)
}

private val GridPageSettings.blursBackdrop: Boolean
    get() = backgroundKind == PageBackgroundKind.FILE || backgroundKind == PageBackgroundKind.GAME_ART

private val GridPageSettings.dimsBackdrop: Boolean
    get() = backgroundKind != PageBackgroundKind.NONE

/**
 * What the Music card reads for a page or section: the launcher's music, silence, the playing video
 * tile's sound, or the chosen track by its file name.
 */
fun musicValue(look: GridPageSettings): EditorValue {
    val track = look.audioPath?.takeIf { look.audioKind == PageAudioKind.THEME }
        ?.let { java.io.File(it).nameWithoutExtension }
        ?.takeIf { it.isNotBlank() }
    return when {
        track != null -> EditorValue.Named(track)
        look.audioKind == PageAudioKind.TILE -> EditorValue.Text(R.string.home_editor_value_music_tile)
        look.audioKind == PageAudioKind.SILENT -> EditorValue.Text(R.string.home_editor_value_music_silent)
        else -> EditorValue.Text(R.string.home_editor_value_music_launcher)
    }
}

/**
 * The settings every page shares: the grid's shape, its empty slots, how placement settles, what
 * happens to new games and, on a paged grid, whether blank pages are kept.
 */
fun allCards(state: CustomGridState): List<EditorCard> = buildList {
    val config = state.shownGridConfig
    add(axisCard(EditorCardId.COLUMNS, R.string.home_editor_card_columns, config.columns))
    add(axisCard(EditorCardId.ROWS, R.string.home_editor_card_rows, config.rows))
    add(EditorCard.Toggle(EditorCardId.EMPTY_SLOTS, R.string.home_editor_card_empty_slots, config.showEmptySlots))
    add(EditorCard.Toggle(EditorCardId.AUTO_FIT, R.string.home_editor_card_auto_fit, config.autoFit))
    add(
        EditorCard.Choice(
            id = EditorCardId.AUTO_ADD,
            labelRes = R.string.home_editor_card_auto_add,
            options = HomeTileAutoAdd.entries.map { it.editorLabelRes },
            selected = config.autoAdd.ordinal
        )
    )
    if (config.scrollAxis == null) {
        add(EditorCard.Toggle(EditorCardId.KEEP_PAGES, R.string.home_editor_card_keep_pages, config.persistBlankPages))
    }
    add(EditorCard.Picker(EditorCardId.BUTTONS, R.string.game_buttons_editor_card))
}

/**
 * [config] with the All pages card [id] stepped by [delta], or null when [id] is not one of those
 * cards or the step changes nothing. [shape] is the measured grid, whose count an axis takes when
 * the other axis stops being fixed.
 */
fun gridConfigAdjusted(
    config: CustomGridConfig,
    id: EditorCardId,
    delta: Int,
    shape: CustomGridShape
): CustomGridConfig? {
    val next = when (id) {
        EditorCardId.COLUMNS -> config.withColumns(config.columns.stepped(delta), shape)
        EditorCardId.ROWS -> config.withRows(config.rows.stepped(delta), shape)
        EditorCardId.EMPTY_SLOTS -> config.copy(showEmptySlots = delta > 0)
        EditorCardId.AUTO_FIT -> config.copy(autoFit = delta > 0)
        EditorCardId.KEEP_PAGES -> config.copy(persistBlankPages = delta > 0)
        EditorCardId.AUTO_ADD -> config.copy(
            autoAdd = HomeTileAutoAdd.entries[(config.autoAdd.ordinal + delta).mod(HomeTileAutoAdd.entries.size)]
        )
        else -> return null
    }
    return next.takeIf { it != config }
}

/**
 * One thumbnail in the All pages row. [page] is the page it opens; [isNew] marks the trailing
 * thumbnail that adds a page. [columns] and [rows] are the bounds [tiles] are laid out in.
 */
data class EditorPageThumb(
    val page: Int,
    val tiles: List<TileRect>,
    val columns: Int,
    val rows: Int,
    val isNew: Boolean = false
)

/**
 * The All pages row: every page then a new page on a paged grid, or the whole canvas as one
 * thumbnail on a scrolling grid.
 */
fun pageThumbs(state: CustomGridState): List<EditorPageThumb> {
    if (state.isScrolling) {
        return listOf(
            EditorPageThumb(
                page = state.page,
                tiles = state.tilesOnPage(state.page).map { it.rect },
                columns = state.canvasColumns,
                rows = state.canvasRows
            )
        )
    }
    val pages = (0 until state.pageCount).map { page ->
        EditorPageThumb(page, state.tilesOnPage(page).map { it.rect }, state.columns, state.rows)
    }
    return pages + EditorPageThumb(state.pageCount, emptyList(), state.columns, state.rows, isNew = true)
}

private fun axisCard(id: EditorCardId, @StringRes labelRes: Int, axis: GridAxis): EditorCard.Stepper =
    EditorCard.Stepper(
        id = id,
        labelRes = labelRes,
        value = axis.stepIndex,
        min = 0,
        max = GRID_AXIS_STEPS.lastIndex,
        display = when (axis) {
            is GridAxis.Fixed -> EditorValue.Count(axis.count)
            GridAxis.Fill -> EditorValue.Text(R.string.home_editor_value_axis_fill)
            GridAxis.Scroll -> EditorValue.Text(R.string.home_editor_value_axis_scroll)
        }
    )

private fun widthCard(state: CustomGridState, tile: HomeTile): EditorCard.Stepper {
    val room = state.columnSpanCeiling(tile.rect.columnIndex)
    val floor = tile.minSpan.coerceAtMost(room)
    val fillable = measuresFillRows(state.layoutColumns)
    val ceiling = if (fillable) room + 1 else maxOf(room, tile.rect.columnSpan)
    return if (tile.fillRow && fillable) {
        EditorCard.Stepper(
            id = EditorCardId.WIDTH,
            labelRes = R.string.home_editor_card_width,
            value = ceiling,
            min = floor,
            max = ceiling,
            display = EditorValue.Text(R.string.home_editor_value_fill_row)
        )
    } else {
        EditorCard.Stepper(
            id = EditorCardId.WIDTH,
            labelRes = R.string.home_editor_card_width,
            value = tile.rect.columnSpan,
            min = floor,
            max = ceiling,
            display = EditorValue.Count(tile.rect.columnSpan)
        )
    }
}

private fun heightCard(state: CustomGridState, tile: HomeTile): EditorCard.Stepper {
    val room = (state.layoutRows - tile.rect.rowIndex).coerceAtLeast(1)
    return EditorCard.Stepper(
        id = EditorCardId.HEIGHT,
        labelRes = R.string.home_editor_card_height,
        value = tile.rect.rowSpan,
        min = tile.minSpan.coerceAtMost(room),
        max = room,
        display = EditorValue.Count(tile.rect.rowSpan)
    )
}

/**
 * One option of a stackable tile's Look card. [coverScale] is the crop or fit a chosen cover picture
 * takes, null where the option sets no scale.
 */
data class TileLookChoice(val look: TileLook, val coverScale: TileCoverScale? = null)

/**
 * The Look options of a grid tile that can draw a stack: its cover, or with a chosen picture that
 * picture cropped or fitted, then the stack.
 */
fun tileLookChoices(target: HomeTileTargetRef): List<TileLookChoice> {
    val covers = if (target.customCover == null) {
        listOf(TileLookChoice(TileLook.COVER))
    } else {
        LOOK_COVER_SCALES.map { TileLookChoice(TileLook.COVER, it) }
    }
    return covers + TileLookChoice(TileLook.STACK)
}

/**
 * The look of [tile] when its Look card offers the stack: a collection that is not a queue or a
 * library link, on the grid itself. Null for any other tile.
 */
fun stackableLook(tile: HomeTile): TileLook? = tile.target.tileLook?.takeUnless { tile.isInFolder }

/**
 * The tile's look: how a cover or an image tile's picture sits in its cell, a sticker's outline, or
 * whether a collection or library link draws its cover or its stack. Null for a tile with none of
 * these.
 */
fun lookCard(tile: HomeTile): EditorCard.Choice? {
    val look = stackableLook(tile)
    if (look != null) {
        val choices = tileLookChoices(tile.target)
        val current = choices.indexOfFirst { choice ->
            choice.look == look &&
                (choice.coverScale == null || choice.coverScale == tile.coverScale)
        }
        return EditorCard.Choice(
            id = EditorCardId.LOOK,
            labelRes = R.string.home_editor_card_look,
            options = choices.map { it.editorLabelRes },
            selected = current.coerceAtLeast(0)
        )
    }
    val sticker = tile.target as? HomeTileTargetRef.Sticker
    if (sticker != null) {
        val outline = sticker.outline
        return EditorCard.Choice(
            id = EditorCardId.LOOK,
            labelRes = R.string.home_editor_card_look,
            options = LOOK_STICKER_OUTLINES.map { it.editorLabelRes },
            selected = if (outline.enabled) LOOK_STICKER_OUTLINES.indexOf(outline.color) else 0
        )
    }
    if (!tile.target.showsGameCover() && tile.target !is HomeTileTargetRef.Image) return null
    return EditorCard.Choice(
        id = EditorCardId.LOOK,
        labelRes = R.string.home_editor_card_look,
        options = LOOK_COVER_SCALES.map { it.editorLabelRes },
        selected = LOOK_COVER_SCALES.indexOf(tile.coverScale).coerceAtLeast(0)
    )
}

/**
 * Index of the RetroAchievements mode that follows one game, on [raModeCard].
 */
const val RA_MODE_TRACK = 1

/**
 * Index of the chosen-picture option on the Cover picture card.
 */
const val COVER_CUSTOM = 1

private fun raModeCard(state: CustomGridState, tile: HomeTile): EditorCard.Choice? {
    val feature = tile.target as? HomeTileTargetRef.Feature ?: return null
    if (feature.kind != FeatureTileKind.RA_SUMMARY || !state.supportsRaTileSetup) return null
    val followsGame = feature.pickedGameId != null
    val shown = raSetupShown(followsGame, state.raTileStatusOf(tile.id))
    return EditorCard.Choice(
        id = EditorCardId.RA_MODE,
        labelRes = R.string.home_editor_card_tile_setup,
        options = listOf(R.string.ui_feature_setup_mode_account, R.string.ui_feature_setup_mode_track),
        selected = if (followsGame) RA_MODE_TRACK else 0,
        display = shown.value,
        detail = shown.detail
    )
}

data class RaSetupShown(val value: EditorValue, val detail: EditorValue?)

/**
 * What the RetroAchievements tile's Account or game card reads: the followed game's title over how
 * many of its achievements are earned, or the account overview over the game of the newest unlock.
 * A followed game whose content has not loaded reads as the plain choice.
 */
fun raSetupShown(followsGame: Boolean, status: RaTileStatus): RaSetupShown {
    if (!followsGame) {
        return RaSetupShown(
            value = EditorValue.Text(R.string.ui_feature_setup_mode_account),
            detail = status.latestUnlockGame?.let {
                EditorValue.Formatted(R.string.home_editor_value_ra_suggested, listOf(it))
            }
        )
    }
    val title = status.gameTitle?.takeIf { status.tracksGame }
        ?: return RaSetupShown(EditorValue.Text(R.string.ui_feature_setup_mode_track), null)
    return RaSetupShown(
        value = EditorValue.Named(title),
        detail = EditorValue.Formatted(R.string.home_editor_value_ra_earned, listOf(status.earned, status.total))
    )
}

/**
 * One card per filter [target] is tuned by. An auto-folder's cards need a surface that can
 * resolve its rule.
 */
fun filterCards(state: CustomGridState, target: HomeTileTargetRef): List<EditorCard> {
    if (target is HomeTileTargetRef.Folder && !state.supportsFolderRules) return emptyList()
    return tileFilterRows(target).map { row -> filterCard(target, row) }
}

private fun filterCard(target: HomeTileTargetRef, row: TileFilterRow): EditorCard = when {
    row.isMultiSelect -> {
        val chosen = selectedFilterKeys(target, row).size
        EditorCard.Picker(
            id = row.cardId,
            labelRes = row.labelRes,
            display = if (chosen == 0) EditorValue.Text(R.string.ui_feature_setup_any) else EditorValue.Count(chosen)
        )
    }
    row == TileFilterRow.DOWNLOADED_ONLY || row == TileFilterRow.NEVER_PLAYED ->
        EditorCard.Toggle(row.cardId, row.labelRes, filterToggleOn(target, row))
    row == TileFilterRow.RECENTLY_ADDED -> {
        val index = filterChoiceIndex(target, row)
        val days = RECENTLY_ADDED_DAYS[index]
        EditorCard.Stepper(
            id = row.cardId,
            labelRes = row.labelRes,
            value = index,
            min = 0,
            max = RECENTLY_ADDED_DAYS.lastIndex,
            display = if (days == null) {
                EditorValue.Text(R.string.ui_feature_setup_any)
            } else {
                EditorValue.Quantity(R.plurals.ui_feature_setup_recently_added_days, days)
            }
        )
    }
    else -> EditorCard.Choice(
        id = row.cardId,
        labelRes = row.labelRes,
        options = filterChoiceLabels(row),
        selected = filterChoiceIndex(target, row)
    )
}

@get:StringRes
private val TileCoverScale.editorLabelRes: Int
    get() = when (this) {
        TileCoverScale.CROP -> R.string.home_editor_value_crop
        TileCoverScale.FIT -> R.string.home_editor_value_fit
    }

@get:StringRes
private val TileLookChoice.editorLabelRes: Int
    get() = when {
        look == TileLook.STACK -> R.string.home_editor_value_look_stack
        coverScale != null -> coverScale.editorLabelRes
        else -> R.string.home_editor_value_look_cover
    }

@get:StringRes
private val HomeTileAutoAdd.editorLabelRes: Int
    get() = when (this) {
        HomeTileAutoAdd.OFF -> R.string.home_editor_value_auto_add_off
        HomeTileAutoAdd.AUTO -> R.string.home_editor_value_auto_add_auto
        HomeTileAutoAdd.PROMPT -> R.string.home_editor_value_auto_add_prompt
    }

@get:StringRes
private val StickerOutlineWidth.editorLabelRes: Int
    get() = when (this) {
        StickerOutlineWidth.THIN -> R.string.home_editor_value_thin
        StickerOutlineWidth.MEDIUM -> R.string.home_editor_value_medium
        StickerOutlineWidth.THICK -> R.string.home_editor_value_thick
    }

@get:StringRes
private val StickerOutlineColor?.editorLabelRes: Int
    get() = when (this) {
        null -> R.string.home_editor_value_outline_off
        StickerOutlineColor.WHITE -> R.string.home_editor_value_outline_white
        StickerOutlineColor.BLACK -> R.string.home_editor_value_outline_black
        StickerOutlineColor.ACCENT -> R.string.home_editor_value_outline_accent
    }
