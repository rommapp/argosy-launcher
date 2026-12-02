package com.nendo.argosy.ui.components

import androidx.annotation.StringRes
import com.nendo.argosy.R
import com.nendo.argosy.domain.model.FeatureTileKind
import com.nendo.argosy.domain.model.HomeTile
import com.nendo.argosy.domain.model.HomeTileTargetRef
import com.nendo.argosy.domain.model.StickerOutlineColor
import com.nendo.argosy.domain.model.StickerOutlineWidth
import com.nendo.argosy.domain.model.TileCoverScale
import com.nendo.argosy.domain.model.acceptsCustomCover
import com.nendo.argosy.domain.model.customCover
import com.nendo.argosy.domain.model.measuresFillRows

enum class EditorLevel(@StringRes val labelRes: Int) {
    TILE(R.string.home_editor_level_tile),
    PAGE(R.string.home_editor_level_page),
    ALL(R.string.home_editor_level_all)
}

enum class EditorArea { GRID, PILL, STRIP }

/**
 * A slider card taken over for live adjustment. [entryValue] is what Back restores.
 */
data class EditorSolo(val cardId: EditorCardId, val entryValue: Int)

data class GridEditorState(
    val level: EditorLevel = EditorLevel.TILE,
    val area: EditorArea = EditorArea.GRID,
    val cardIndex: Int = 0,
    val solo: EditorSolo? = null
)

enum class EditorCardId {
    WIDTH,
    HEIGHT,
    LOOK,
    OUTLINE_WIDTH,
    COVER,
    NAME,
    FILTERS,
    QUEUE_START,
    QUEUE_FINISHED,
    QUEUE_NEXT,
    PLAYLIST,
    FOLDER,
    RENAME,
    APPEARANCE,
    REMOVE,
    BACKDROP,
    MUSIC,
    HIDDEN_TILES,
    DELETE_PAGE
}

sealed interface EditorValue {
    data class Text(@StringRes val res: Int) : EditorValue
    data class Count(val value: Int) : EditorValue
}

/**
 * One setting in the editor's card strip. Up and Down change a [Choice], [Toggle] or [Stepper] in
 * place; confirm takes a [Slider] solo, runs a [Picker], and a [Destructive] card commits only on a
 * held confirm.
 */
sealed interface EditorCard {
    val id: EditorCardId

    @get:StringRes
    val labelRes: Int

    data class Choice(
        override val id: EditorCardId,
        @StringRes override val labelRes: Int,
        val options: List<Int>,
        val selected: Int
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

    data class Slider(
        override val id: EditorCardId,
        @StringRes override val labelRes: Int,
        val value: Int,
        val min: Int,
        val max: Int,
        val step: Int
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

val LOOK_COVER_SCALES: List<TileCoverScale> = listOf(TileCoverScale.CROP, TileCoverScale.FIT)

/**
 * The sticker look options in order: no outline first, then one entry per outline colour.
 */
val LOOK_STICKER_OUTLINES: List<StickerOutlineColor?> = listOf(null) + StickerOutlineColor.entries

/**
 * The cards the strip shows for [state]'s current level.
 */
fun editorCards(state: CustomGridState): List<EditorCard> = when (state.editor?.level ?: EditorLevel.TILE) {
    EditorLevel.TILE -> state.focusedTile?.let { tileCards(state, it) }.orEmpty()
    EditorLevel.PAGE -> pageCards(state)
    EditorLevel.ALL -> allCards(state)
}

fun tileCards(state: CustomGridState, tile: HomeTile): List<EditorCard> = buildList {
    val target = tile.target
    add(widthCard(state, tile))
    add(heightCard(state, tile))
    lookCard(tile)?.let { add(it) }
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
    if (target.acceptsCustomCover) {
        add(
            EditorCard.Choice(
                id = EditorCardId.COVER,
                labelRes = R.string.home_editor_card_cover,
                options = listOf(R.string.home_editor_value_cover_default, R.string.home_editor_value_cover_custom),
                selected = if (target.customCover == null) 0 else 1
            )
        )
    }
    val collection = target as? HomeTileTargetRef.Collection
    if (collection != null && collection.coverSource != null && collection.focusGameId == null) {
        add(EditorCard.Toggle(EditorCardId.NAME, R.string.home_editor_card_name, collection.showName))
    }
    filtersCard(state, target)?.let { add(it) }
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
    if (target is HomeTileTargetRef.Folder) {
        add(EditorCard.Picker(EditorCardId.RENAME, R.string.home_editor_card_rename))
        add(EditorCard.Picker(EditorCardId.APPEARANCE, R.string.home_editor_card_appearance))
    } else {
        add(EditorCard.Picker(EditorCardId.FOLDER, R.string.home_editor_card_folder))
    }
    add(EditorCard.Destructive(EditorCardId.REMOVE, R.string.home_editor_card_remove, R.string.home_footer_editor_hold_remove))
}

/**
 * The page's own settings: its backdrop and music on a paged grid, the tiles this screen cannot
 * draw, and deleting the page.
 */
fun pageCards(state: CustomGridState): List<EditorCard> = buildList {
    if (state.isOnAddPage) return@buildList
    if (!state.isScrolling) {
        add(EditorCard.Picker(EditorCardId.BACKDROP, R.string.home_editor_card_backdrop))
        add(EditorCard.Picker(EditorCardId.MUSIC, R.string.home_editor_card_music))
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

fun allCards(@Suppress("UNUSED_PARAMETER") state: CustomGridState): List<EditorCard> = emptyList()

private fun widthCard(state: CustomGridState, tile: HomeTile): EditorCard.Stepper {
    val columns = state.layoutColumns
    val room = (columns - tile.rect.columnIndex).coerceAtLeast(1)
    val floor = tile.minSpan.coerceAtMost(room)
    val fillable = measuresFillRows(columns)
    val ceiling = if (fillable) room + 1 else room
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
 * The tile's look: how a cover sits in its cell, or a sticker's outline. Null for a tile with neither.
 */
fun lookCard(tile: HomeTile): EditorCard.Choice? {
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
    if (!tile.target.showsGameCover()) return null
    return EditorCard.Choice(
        id = EditorCardId.LOOK,
        labelRes = R.string.home_editor_card_look,
        options = LOOK_COVER_SCALES.map { it.editorLabelRes },
        selected = LOOK_COVER_SCALES.indexOf(tile.coverScale).coerceAtLeast(0)
    )
}

private fun filtersCard(state: CustomGridState, target: HomeTileTargetRef): EditorCard.Picker? {
    val feature = target as? HomeTileTargetRef.Feature
    val folder = target as? HomeTileTargetRef.Folder
    val label = when {
        feature?.kind == FeatureTileKind.RANDOM_GAME -> R.string.home_editor_card_filters
        feature?.kind == FeatureTileKind.LIBRARY_LINK -> R.string.home_editor_card_filters
        feature?.kind == FeatureTileKind.RA_SUMMARY && state.supportsRaTileSetup -> R.string.home_editor_card_tile_setup
        folder?.rule != null && state.supportsFolderRules -> R.string.home_editor_card_filters
        else -> return null
    }
    return EditorCard.Picker(EditorCardId.FILTERS, label)
}

@get:StringRes
private val TileCoverScale.editorLabelRes: Int
    get() = when (this) {
        TileCoverScale.CROP -> R.string.home_editor_value_crop
        TileCoverScale.FIT -> R.string.home_editor_value_fit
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
