package com.nendo.argosy.ui.home.grid

import com.nendo.argosy.domain.model.CustomGridConfig
import com.nendo.argosy.domain.model.CustomGridShape
import com.nendo.argosy.domain.model.GridCell
import com.nendo.argosy.domain.model.GridDirection2D
import com.nendo.argosy.domain.model.HomeScrollAxis
import com.nendo.argosy.domain.model.HomeTileTargetRef
import com.nendo.argosy.domain.model.StickerOutlineWidth
import com.nendo.argosy.domain.model.adjacentSectionStart
import com.nendo.argosy.domain.model.measuresFillRows
import com.nendo.argosy.ui.components.COVER_CUSTOM
import com.nendo.argosy.ui.components.CustomGridState
import com.nendo.argosy.ui.components.EditorArea
import com.nendo.argosy.ui.components.EditorCard
import com.nendo.argosy.ui.components.EditorCardId
import com.nendo.argosy.ui.components.EditorLevel
import com.nendo.argosy.ui.components.DRAFT_CHOICE_CARDS
import com.nendo.argosy.ui.components.EditorSolo
import com.nendo.argosy.ui.components.GRID_CONFIG_CARDS
import com.nendo.argosy.ui.components.GridEditorState
import com.nendo.argosy.ui.components.SPAN_CARDS
import com.nendo.argosy.ui.components.engages
import com.nendo.argosy.ui.components.shownGridConfig
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import com.nendo.argosy.ui.components.LOOK_COVER_SCALES
import com.nendo.argosy.ui.components.LOOK_STICKER_OUTLINES
import com.nendo.argosy.ui.components.PageChooserKind
import com.nendo.argosy.ui.components.PicturePurpose
import com.nendo.argosy.ui.components.RA_MODE_TRACK
import com.nendo.argosy.ui.components.filterRow
import com.nendo.argosy.ui.components.gridConfigAdjusted
import com.nendo.argosy.ui.components.isAdjustable
import com.nendo.argosy.ui.components.lookCard
import com.nendo.argosy.ui.components.stackableLook
import com.nendo.argosy.ui.components.tileLookChoices
import com.nendo.argosy.ui.components.lowest
import com.nendo.argosy.ui.components.pageThumbs
import com.nendo.argosy.ui.components.position
import com.nendo.argosy.ui.components.valueAt

/**
 * What a press did inside the editor, for the input handler to voice.
 */
enum class EditorPress { DONE, BOUNDARY, SECTION, SELECT, TOGGLE, BACK, SILENT }

/**
 * The custom grid's edit mode over [CustomGridState.editor]. An All pages change reaches
 * [writeGridConfig] after settling for [settleMs] on [scope], or at once when kept or with no [scope].
 */
class GridEditorController(
    private val grid: CustomGridCoordinator,
    private val read: () -> CustomGridState,
    private val write: ((CustomGridState) -> CustomGridState) -> Unit,
    private val applySlider: ((EditorCardId, Int?) -> Unit)? = null,
    private val writeGridConfig: ((CustomGridConfig) -> Unit)? = null,
    private val scope: CoroutineScope? = null,
    private val settleMs: Long = ComponentDefaults.GridEditor.configSettleMs.toLong()
) {

    private val folders: FolderController
        get() = grid.folderController

    private var settleJob: Job? = null

    fun enter(level: EditorLevel) = write { state ->
        val thumbIndex = currentThumbIndex(state)
        val entered = if (level == EditorLevel.FOLDER) EditorLevel.TILE else level
        state.copy(
            editor = state.editor?.copy(
                level = entered,
                area = EditorArea.GRID,
                cardIndex = 0,
                solo = null,
                thumbIndex = thumbIndex
            ) ?: GridEditorState(level = entered, thumbIndex = thumbIndex),
            folderOverlay = null,
            engagedTileId = null,
            engagedPaused = false,
            engagedSeekTicks = 0,
            engagedIndex = 0,
            showMenu = false,
            menuListsHidden = false,
            menuScreens = emptyList()
        )
    }

    /**
     * Leaves edit mode, dropping a lifted tile or folder member where it is and closing a zoomed folder.
     */
    fun exit() {
        val current = read()
        if (current.editor == null) return
        settleDraftConfig()
        if (current.isEditing) grid.commitEdit()
        if (current.isHoldingMember) folders.dropHeldMember()
        write { it.copy(editor = null, folderOverlay = null) }
        grid.stepOffDecor()
    }

    fun move(direction: GridDirection2D): EditorPress {
        val current = read()
        val editor = current.editor ?: return EditorPress.BOUNDARY
        val solo = editor.solo
        if (solo != null) {
            val delta = if (direction == GridDirection2D.LEFT || direction == GridDirection2D.DOWN) -1 else 1
            return adjustEngaged(solo, delta)
        }
        if (current.isEditing) return pressed(grid.moveFocusedTile(direction))
        if (current.isHoldingMember) return pressed(folders.moveHeldMember(direction))
        return when (editor.area) {
            EditorArea.GRID -> moveOnGrid(direction)
            EditorArea.PILL -> moveOnPill(direction)
            EditorArea.STRIP -> moveOnStrip(direction)
        }
    }

    private fun moveOnGrid(direction: GridDirection2D): EditorPress {
        val before = read()
        val level = before.editor?.level
        if (level == EditorLevel.ALL) return moveOnThumbs(direction)
        if (level == EditorLevel.PAGE) return moveOnPage(direction)
        val moved = if (level == EditorLevel.FOLDER) folders.moveFocus(direction) else grid.moveFocus(direction)
        if (moved) {
            if (read().stripSubject() != before.stripSubject()) {
                write { it.copy(editor = it.editor?.copy(cardIndex = 0)) }
            }
            return EditorPress.DONE
        }
        return when (direction) {
            GridDirection2D.UP -> focusArea(EditorArea.PILL)
            GridDirection2D.DOWN -> if (read().editorStrip.isEmpty()) {
                EditorPress.BOUNDARY
            } else {
                focusArea(EditorArea.STRIP)
            }
            else -> EditorPress.BOUNDARY
        }
    }

    private fun moveOnPage(direction: GridDirection2D): EditorPress {
        val current = read()
        val axis = current.scrollAxis
        if (axis != null && direction.isAlong(axis)) {
            val delta = if (direction == GridDirection2D.UP || direction == GridDirection2D.LEFT) -1 else 1
            if (stepSection(current, axis, delta)) return EditorPress.DONE
        }
        return when (direction) {
            GridDirection2D.UP -> focusArea(EditorArea.PILL)
            GridDirection2D.DOWN -> if (current.editorStrip.isEmpty()) {
                EditorPress.BOUNDARY
            } else {
                focusArea(EditorArea.STRIP)
            }
            else -> EditorPress.BOUNDARY
        }
    }

    private fun stepSection(current: CustomGridState, axis: HomeScrollAxis, delta: Int): Boolean {
        val start = current.currentSectionStart ?: return false
        val next = adjacentSectionStart(start, current.sectionSettings.keys, delta) ?: return false
        write { state ->
            val cell = if (axis == HomeScrollAxis.VERTICAL) {
                state.cell.copy(rowIndex = next)
            } else {
                state.cell.copy(columnIndex = next)
            }
            state.copy(cell = cell)
        }
        if (read().stripSubject() != current.stripSubject()) {
            write { it.copy(editor = it.editor?.copy(cardIndex = 0)) }
        }
        return true
    }

    private fun GridDirection2D.isAlong(axis: HomeScrollAxis): Boolean = when (axis) {
        HomeScrollAxis.VERTICAL -> this == GridDirection2D.UP || this == GridDirection2D.DOWN
        HomeScrollAxis.HORIZONTAL -> this == GridDirection2D.LEFT || this == GridDirection2D.RIGHT
    }

    private fun moveOnThumbs(direction: GridDirection2D): EditorPress = when (direction) {
        GridDirection2D.UP -> focusArea(EditorArea.PILL)
        GridDirection2D.DOWN -> focusArea(EditorArea.STRIP)
        GridDirection2D.LEFT, GridDirection2D.RIGHT -> {
            val thumbs = pageThumbs(read())
            if (thumbs.size < 2) {
                EditorPress.BOUNDARY
            } else {
                val step = if (direction == GridDirection2D.LEFT) -1 else 1
                write { state ->
                    val editor = state.editor ?: return@write state
                    val index = editor.thumbIndex.coerceIn(0, thumbs.lastIndex)
                    state.copy(editor = editor.copy(thumbIndex = (index + step).mod(thumbs.size)))
                }
                EditorPress.DONE
            }
        }
    }

    /**
     * Puts the d-pad on page thumbnail [index] at the All pages level.
     */
    fun focusThumb(index: Int) = write { state ->
        val editor = state.editor ?: return@write state
        if (index !in pageThumbs(state).indices) return@write state
        state.copy(editor = editor.copy(area = EditorArea.GRID, thumbIndex = index, solo = null))
    }

    fun activateThumb(index: Int): EditorPress {
        focusThumb(index)
        return openThumb()
    }

    private fun openThumb(): EditorPress {
        val current = read()
        val thumbs = pageThumbs(current)
        val thumb = thumbs.getOrNull((current.editor?.thumbIndex ?: 0).coerceIn(0, thumbs.lastIndex))
            ?: return EditorPress.BOUNDARY
        if (thumb.isNew) {
            write { it.copy(page = thumb.page, cell = GridCell(0, 0), engagedTileId = null) }
            grid.confirmAddPage()
            write { it.copy(editor = it.editor?.copy(thumbIndex = thumb.page)) }
            return EditorPress.SELECT
        }
        write { it.copy(page = thumb.page, cell = GridCell(0, 0), engagedTileId = null) }
        setLevel(EditorLevel.PAGE)
        return EditorPress.SELECT
    }

    private fun currentThumbIndex(state: CustomGridState): Int =
        state.page.coerceIn(0, pageThumbs(state).lastIndex.coerceAtLeast(0))

    private fun moveOnPill(direction: GridDirection2D): EditorPress = when (direction) {
        GridDirection2D.UP -> EditorPress.BOUNDARY
        GridDirection2D.DOWN -> focusArea(EditorArea.GRID)
        GridDirection2D.LEFT -> stepLevel(-1)
        GridDirection2D.RIGHT -> stepLevel(1)
    }

    private fun moveOnStrip(direction: GridDirection2D): EditorPress {
        val current = read()
        val strip = current.editorStrip
        if (current.focusedEditorCard == null) return focusArea(EditorArea.GRID)
        return when (direction) {
            GridDirection2D.LEFT, GridDirection2D.RIGHT -> {
                val step = if (direction == GridDirection2D.LEFT) -1 else 1
                val index = (current.editor?.cardIndex ?: 0).coerceIn(0, strip.lastIndex)
                write { it.copy(editor = it.editor?.copy(cardIndex = (index + step).mod(strip.size))) }
                EditorPress.DONE
            }
            GridDirection2D.UP -> focusArea(EditorArea.GRID)
            GridDirection2D.DOWN -> EditorPress.BOUNDARY
        }
    }

    fun confirm(): EditorPress {
        val current = read()
        val editor = current.editor ?: return EditorPress.BOUNDARY
        val solo = editor.solo
        if (solo != null) return keepEngaged(solo)
        if (current.isEditing) {
            grid.commitEdit()
            return EditorPress.SELECT
        }
        if (current.isHoldingMember) {
            folders.dropHeldMember()
            return EditorPress.SELECT
        }
        return when (editor.area) {
            EditorArea.GRID -> confirmOnGrid(current)
            EditorArea.PILL -> {
                focusArea(EditorArea.GRID)
                EditorPress.SILENT
            }
            EditorArea.STRIP -> confirmCard()
        }
    }

    private fun confirmOnGrid(current: CustomGridState): EditorPress {
        when (current.editor?.level) {
            EditorLevel.ALL -> return openThumb()
            EditorLevel.FOLDER -> return if (folders.liftFocusedMember()) EditorPress.SELECT else EditorPress.BOUNDARY
            EditorLevel.PAGE -> return if (current.editorStrip.isEmpty()) EditorPress.BOUNDARY else focusArea(EditorArea.STRIP)
            else -> Unit
        }
        when {
            current.isOnAddPage -> grid.confirmAddPage()
            current.focusedTile != null -> grid.enterMoveMode()
            else -> grid.openPicker()
        }
        return EditorPress.SELECT
    }

    private fun confirmCard(): EditorPress {
        val current = read()
        val card = current.focusedEditorCard ?: return EditorPress.BOUNDARY
        if (card is EditorCard.Slider && !card.engages) return EditorPress.BOUNDARY
        if (card.engages) {
            engage(current, card)
            return EditorPress.SELECT
        }
        return when (card) {
            is EditorCard.Toggle -> {
                applyToggle(card.id, !card.on)
                EditorPress.TOGGLE
            }
            is EditorCard.Picker -> if (card.id == EditorCardId.OPEN) {
                if (zoomIntoFolder()) EditorPress.SECTION else EditorPress.BOUNDARY
            } else {
                runPicker(card.id)
                EditorPress.SELECT
            }
            is EditorCard.Destructive,
            is EditorCard.Choice,
            is EditorCard.Stepper,
            is EditorCard.Slider -> EditorPress.SILENT
        }
    }

    private fun engage(current: CustomGridState, card: EditorCard) {
        val solo = when (card) {
            is EditorCard.Slider -> EditorSolo(card.id, card.value)
            is EditorCard.Stepper -> EditorSolo(card.id, card.value, entryConfig = configEntry(current, card.id))
            is EditorCard.Choice -> EditorSolo(
                cardId = card.id,
                entryValue = card.selected,
                entryConfig = configEntry(current, card.id),
                draft = card.selected.takeIf { card.id in DRAFT_CHOICE_CARDS }
            )
            else -> return
        }
        if (card.id in SPAN_CARDS) grid.enterMoveMode()
        write { it.copy(editor = it.editor?.copy(solo = solo)) }
    }

    private fun configEntry(current: CustomGridState, id: EditorCardId): CustomGridConfig? =
        current.gridConfig.takeIf { id in GRID_CONFIG_CARDS }

    private fun adjustEngaged(solo: EditorSolo, delta: Int): EditorPress {
        val card = read().editorStrip.firstOrNull { it.id == solo.cardId } ?: return EditorPress.BOUNDARY
        val draft = solo.draft
        return when {
            card is EditorCard.Slider -> adjustSolo(delta)
            draft != null && card is EditorCard.Choice -> {
                val next = (draft + delta).mod(card.options.size)
                write { it.copy(editor = it.editor?.copy(solo = solo.copy(draft = next))) }
                EditorPress.DONE
            }
            else -> adjust(card, delta)
        }
    }

    private fun keepEngaged(solo: EditorSolo): EditorPress {
        write { it.copy(editor = it.editor?.copy(solo = null)) }
        if (solo.cardId in SPAN_CARDS && read().isEditing) grid.commitEdit()
        if (solo.entryConfig != null) settleDraftConfig()
        val draft = solo.draft ?: return EditorPress.SELECT
        when {
            draft != solo.entryValue -> applyChoice(solo.cardId, draft)
            solo.cardId == EditorCardId.COVER && draft == COVER_CUSTOM -> chooseCover()
            solo.cardId == EditorCardId.RA_MODE && draft == RA_MODE_TRACK -> grid.chooseRaGame()
        }
        return EditorPress.SELECT
    }

    private fun releaseEngaged(solo: EditorSolo) {
        write { it.copy(editor = it.editor?.copy(solo = null)) }
        if (solo.cardId in SPAN_CARDS && read().isEditing) grid.commitEdit()
    }

    private fun revertEngaged(solo: EditorSolo) {
        write { it.copy(editor = it.editor?.copy(solo = null)) }
        val entryConfig = solo.entryConfig
        if (entryConfig != null) {
            settleJob?.cancel()
            settleJob = null
            write { it.copy(editor = it.editor?.copy(draftConfig = null)) }
            if (read().gridConfig != entryConfig) writeGridConfig?.invoke(entryConfig)
            return
        }
        if (solo.cardId in SPAN_CARDS) {
            if (read().isEditing) grid.cancelEdit()
            return
        }
        if (solo.draft != null) return
        when (val card = read().editorStrip.firstOrNull { it.id == solo.cardId }) {
            is EditorCard.Slider -> if (card.value != solo.entryValue) applySlider?.invoke(solo.cardId, solo.entryValue)
            is EditorCard.Choice -> solo.entryValue?.let { entry ->
                if (card.selected != entry) applyChoice(card.id, entry)
            }
            is EditorCard.Stepper -> solo.entryValue?.let { entry ->
                val sign = if (card.value > entry) -1 else 1
                repeat(abs(card.value - entry)) { adjust(card, sign) }
            }
            else -> Unit
        }
    }

    fun back(): EditorPress {
        val current = read()
        val editor = current.editor ?: return EditorPress.BOUNDARY
        val solo = editor.solo
        if (solo != null) {
            revertEngaged(solo)
            return EditorPress.BACK
        }
        if (current.isEditing) {
            grid.cancelEdit()
            return EditorPress.BACK
        }
        if (current.isHoldingMember) {
            folders.putBackHeldMember()
            return EditorPress.BACK
        }
        return when {
            editor.area != EditorArea.GRID -> {
                focusArea(EditorArea.GRID)
                EditorPress.BACK
            }
            editor.level == EditorLevel.FOLDER -> {
                setLevel(EditorLevel.TILE)
                EditorPress.SECTION
            }
            editor.level != EditorLevel.TILE -> stepLevel(-1)
            else -> {
                exit()
                EditorPress.BACK
            }
        }
    }

    /**
     * Moves between the grid and the card strip.
     */
    fun toggleStrip(): EditorPress {
        val current = read()
        val editor = current.editor ?: return EditorPress.BOUNDARY
        if (current.isEditing || current.isHoldingMember || editor.solo != null) return EditorPress.SILENT
        if (editor.area == EditorArea.STRIP) return focusArea(EditorArea.GRID)
        if (current.editorStrip.isEmpty()) return EditorPress.BOUNDARY
        return focusArea(EditorArea.STRIP)
    }

    /**
     * A held confirm: drops a lifted tile, and at the tile level takes the d-pad from the focused tile
     * to its cards in the strip.
     */
    fun longConfirm(): EditorPress {
        val current = read()
        val editor = current.editor ?: return EditorPress.BOUNDARY
        if (current.isEditing) return confirm()
        if (current.isHoldingMember || editor.solo != null) return EditorPress.SILENT
        if (editor.level != EditorLevel.TILE || editor.area != EditorArea.GRID) return EditorPress.SILENT
        if (current.focusedTile == null || current.editorStrip.isEmpty()) return EditorPress.SILENT
        return focusArea(EditorArea.STRIP)
    }

    /**
     * Steps one zoom level, inward for a negative [delta]. Inward from the tile level opens the focused
     * hand folder; outward from inside a folder closes it with the folder still focused.
     */
    fun stepLevel(delta: Int): EditorPress {
        val current = read()
        val editor = current.editor ?: return EditorPress.BOUNDARY
        if (editor.solo != null || current.isHoldingMember) return EditorPress.SILENT
        val next = EditorLevel.entries.getOrNull(editor.level.ordinal + delta) ?: return EditorPress.BOUNDARY
        if (next == EditorLevel.FOLDER) return if (zoomIntoFolder()) EditorPress.SECTION else EditorPress.BOUNDARY
        setLevel(next)
        return EditorPress.SECTION
    }

    fun setLevel(level: EditorLevel) {
        read().editor?.solo?.let { releaseEngaged(it) }
        val editor = read().editor ?: return
        if (level == EditorLevel.FOLDER) {
            if (editor.level != EditorLevel.FOLDER) zoomIntoFolder()
            return
        }
        if (editor.level == EditorLevel.FOLDER) {
            if (read().isHoldingMember) folders.dropHeldMember()
            folders.close()
        }
        write { state ->
            val current = state.editor ?: return@write state
            val moved = state.copy(
                editor = current.copy(level = level, cardIndex = 0, solo = null, thumbIndex = currentThumbIndex(state))
            )
            if (current.area == EditorArea.STRIP && moved.editorStrip.isEmpty()) {
                moved.copy(editor = moved.editor?.copy(area = EditorArea.GRID))
            } else {
                moved
            }
        }
    }

    /**
     * Opens the focused hand folder at the folder level. Answers false away from the tile level, while
     * a tile is lifted, or when the focused tile is not a hand folder.
     */
    fun zoomIntoFolder(): Boolean {
        val current = read()
        val editor = current.editor ?: return false
        if (current.isEditing || editor.level != EditorLevel.TILE) return false
        val folder = current.focusedTile ?: return false
        val target = folder.target as? HomeTileTargetRef.Folder ?: return false
        if (target.rule != null) return false
        folders.open(folder)
        write {
            it.copy(
                editor = it.editor?.copy(level = EditorLevel.FOLDER, area = EditorArea.GRID, cardIndex = 0, solo = null)
            )
        }
        return true
    }

    /**
     * Steps the focused tile's width through its spans, then Fill row. A resting tile is lifted,
     * stepped and dropped again, so it settles through the same commit as a drag.
     */
    fun stepWidth(delta: Int): EditorPress = liftedFor { stepHeldWidth(delta) }

    fun stepHeight(delta: Int): EditorPress = liftedFor { grid.resizeFocusedTile(horizontal = false, grow = delta > 0) }

    /**
     * Steps the lifted tile's look, the same cycle as its Look card. Does nothing unless a tile is
     * lifted.
     */
    fun cycleLook(): EditorPress {
        val current = read()
        if (current.editor?.solo != null || !current.isEditing) return EditorPress.SILENT
        val tile = current.editingTile ?: return EditorPress.BOUNDARY
        val look = lookCard(tile) ?: return EditorPress.BOUNDARY
        applyChoice(EditorCardId.LOOK, (look.selected + 1).mod(look.options.size))
        return EditorPress.TOGGLE
    }

    fun focusCard(index: Int) {
        val editor = read().editor ?: return
        if (editor.cardIndex != index) editor.solo?.let { releaseEngaged(it) }
        write { state ->
            val current = state.editor ?: return@write state
            if (index !in state.editorStrip.indices) return@write state
            state.copy(editor = current.copy(area = EditorArea.STRIP, cardIndex = index))
        }
    }

    fun stepCard(index: Int, delta: Int): EditorPress {
        focusCard(index)
        val current = read()
        val card = current.focusedEditorCard ?: return EditorPress.BOUNDARY
        if (!card.isAdjustable) return EditorPress.BOUNDARY
        val solo = current.editor?.solo?.takeIf { it.cardId == card.id }
        if (solo != null) return adjustEngaged(solo, delta)
        return adjust(card, delta)
    }

    fun activateCard(index: Int): EditorPress {
        focusCard(index)
        return confirm()
    }

    /**
     * Sets the solo slider to [value], as a drag along its track does.
     */
    fun slideTo(value: Int) {
        val solo = read().editor?.solo ?: return
        val card = read().focusedEditorCard as? EditorCard.Slider ?: return
        if (card.id != solo.cardId) return
        val next = card.valueAt(value)
        if (next != card.value) applySlider?.invoke(card.id, next)
    }

    /**
     * Runs the destructive card [id] once its hold completes. Ignored when focus has since moved off
     * that card.
     */
    fun confirmDestructive(id: EditorCardId) {
        val card = read().focusedEditorCard
        if (card !is EditorCard.Destructive || card.id != id) return
        when (id) {
            EditorCardId.REMOVE -> if (read().editor?.level == EditorLevel.FOLDER) {
                folders.deleteFocusedMember()
            } else {
                grid.removeFocusedTile()
            }
            EditorCardId.DELETE_PAGE -> grid.deleteCurrentPage()
            EditorCardId.DELETE_SECTION -> grid.deleteCurrentSection()
            else -> return
        }
        write { it.copy(editor = it.editor?.copy(area = EditorArea.GRID, cardIndex = 0)) }
    }

    private fun focusArea(area: EditorArea): EditorPress {
        write { it.copy(editor = it.editor?.copy(area = area, solo = null)) }
        return EditorPress.SECTION
    }

    private fun adjust(card: EditorCard, delta: Int): EditorPress = when (card) {
        is EditorCard.Choice -> {
            applyChoice(card.id, (card.selected + delta).mod(card.options.size))
            EditorPress.DONE
        }
        is EditorCard.Toggle -> {
            val on = delta > 0
            if (on == card.on) {
                EditorPress.BOUNDARY
            } else {
                applyToggle(card.id, on)
                EditorPress.TOGGLE
            }
        }
        is EditorCard.Stepper -> when (card.id) {
            EditorCardId.WIDTH -> stepWidth(delta)
            EditorCardId.HEIGHT -> stepHeight(delta)
            else -> card.id.filterRow?.let { pressed(grid.filters.step(it, delta)) }
                ?: pressed(stepGridConfig(card.id, delta))
        }
        else -> EditorPress.BOUNDARY
    }

    private fun adjustSolo(delta: Int): EditorPress {
        val card = read().focusedEditorCard as? EditorCard.Slider ?: return EditorPress.BOUNDARY
        val next = (card.position + delta * card.step).coerceIn(card.lowest, card.max)
        if (next == card.position) return EditorPress.BOUNDARY
        applySlider?.invoke(card.id, card.valueAt(next))
        return EditorPress.DONE
    }

    private fun stepGridConfig(id: EditorCardId, delta: Int): Boolean {
        if (writeGridConfig == null) return false
        val current = read()
        val shape = CustomGridShape(current.columns.coerceAtLeast(1), current.rows.coerceAtLeast(1))
        val next = gridConfigAdjusted(current.shownGridConfig, id, delta, shape) ?: return false
        write { it.copy(editor = it.editor?.copy(draftConfig = next)) }
        settleJob?.cancel()
        val settling = scope
        settleJob = if (settling == null) {
            settleDraftConfig()
            null
        } else {
            settling.launch {
                delay(settleMs)
                settleDraftConfig()
            }
        }
        return true
    }

    private fun settleDraftConfig() {
        settleJob?.cancel()
        settleJob = null
        val draft = read().editor?.draftConfig ?: return
        if (draft != read().gridConfig) writeGridConfig?.invoke(draft)
        write { it.copy(editor = it.editor?.copy(draftConfig = null)) }
    }

    private fun liftedFor(step: () -> Boolean): EditorPress {
        val current = read()
        val level = current.editor?.level ?: return EditorPress.BOUNDARY
        if (level == EditorLevel.FOLDER) return EditorPress.BOUNDARY
        if (current.isEditing) return pressed(step())
        if (current.focusedTile == null) return EditorPress.BOUNDARY
        grid.enterMoveMode()
        val stepped = step()
        if (stepped) grid.commitEdit() else grid.cancelEdit()
        return pressed(stepped)
    }

    private fun stepHeldWidth(delta: Int): Boolean {
        val current = read()
        val tile = current.editingTile ?: return false
        val room = current.columnSpanCeiling(tile.rect.columnIndex)
        if (tile.fillRow) {
            if (delta > 0) return false
            write { it.copy(editingFillRow = false, editingRect = tile.rect.copy(columnSpan = room)) }
            return true
        }
        if (delta > 0 && tile.rect.columnSpan >= room) {
            if (!measuresFillRows(current.layoutColumns)) return false
            write { it.copy(editingFillRow = true) }
            return true
        }
        return grid.resizeFocusedTile(horizontal = true, grow = delta > 0)
    }

    private fun applyChoice(id: EditorCardId, index: Int) {
        if (id == EditorCardId.AUTO_ADD) {
            stepGridConfig(id, index - read().shownGridConfig.autoAdd.ordinal)
            return
        }
        val tile = read().editedTile ?: return
        id.filterRow?.let { row ->
            grid.filters.setChoice(row, index)
            return
        }
        when (id) {
            EditorCardId.RA_MODE -> if (index == RA_MODE_TRACK) grid.chooseRaGame() else grid.showRaAccount()
            EditorCardId.LOOK -> {
                when {
                    stackableLook(tile) != null -> {
                        val choice = tileLookChoices(tile.target)[index]
                        grid.setTileLook(tile.id, choice.look, choice.coverScale)
                    }
                    tile.target is HomeTileTargetRef.Sticker -> {
                        val color = LOOK_STICKER_OUTLINES[index]
                        grid.tileLook.updateSticker(tile.id) { it.copy(enabled = color != null, color = color ?: it.color) }
                    }
                    else -> grid.setTileCoverScale(tile.id, LOOK_COVER_SCALES[index])
                }
            }
            EditorCardId.OUTLINE_WIDTH -> grid.tileLook.updateSticker(tile.id) {
                it.copy(width = StickerOutlineWidth.entries[index])
            }
            EditorCardId.COVER -> if (index == COVER_CUSTOM) chooseCover() else grid.setTileCover(tile.id, null)
            EditorCardId.FOLDER_COVER,
            EditorCardId.FOLDER_OUTLINE,
            EditorCardId.FOLDER_BACKDROP,
            EditorCardId.FOLDER_ACCENT,
            EditorCardId.FOLDER_SIZE -> grid.tileLook.chooseFolder(tile.id, id, index)
            else -> Unit
        }
    }

    private fun chooseCover() {
        val tile = read().focusedTile ?: return
        grid.choosePicture(PicturePurpose.TileCover(tile.id))
    }

    private fun applyToggle(id: EditorCardId, on: Boolean) {
        id.filterRow?.let { row ->
            grid.filters.setToggle(row, on)
            return
        }
        when (id) {
            EditorCardId.NAME -> grid.setFocusedCollectionShowsName(on)
            EditorCardId.FOLDER_NAME -> read().editedTile?.let { grid.tileLook.setFolderShowsName(it.id, on) }
            EditorCardId.EMPTY_SLOTS, EditorCardId.AUTO_FIT, EditorCardId.KEEP_PAGES ->
                stepGridConfig(id, if (on) 1 else -1)
            else -> Unit
        }
    }

    private fun runPicker(id: EditorCardId) {
        id.filterRow?.let { row ->
            grid.filters.openPicker(row)
            return
        }
        val tileId = read().editedTile?.id
        when (id) {
            EditorCardId.FOLDER_COVER_PICTURE -> tileId?.let { grid.choosePicture(PicturePurpose.FolderCover(it)) }
            EditorCardId.FOLDER_BACKDROP_PICTURE -> tileId?.let { grid.choosePicture(PicturePurpose.FolderBackdrop(it)) }
            EditorCardId.PICTURE -> tileId?.let { grid.choosePicture(PicturePurpose.DecorPicture(it)) }
            EditorCardId.TAKE_OUT -> folders.removeFocusedMember()
            EditorCardId.QUEUE_START -> grid.startGameQueue()
            EditorCardId.QUEUE_FINISHED -> grid.advanceFocusGame()
            EditorCardId.QUEUE_NEXT -> grid.openPageChooser(PageChooserKind.FOCUS_GAME)
            EditorCardId.PLAYLIST -> grid.recurateFocusedTile()
            EditorCardId.FOLDER -> grid.openFolderChooser()
            EditorCardId.RENAME -> grid.beginFolderRename()
            EditorCardId.BACKDROP -> grid.openPageChooser(PageChooserKind.BACKDROP)
            EditorCardId.MUSIC -> grid.openPageChooser(PageChooserKind.MUSIC)
            EditorCardId.HIDDEN_TILES -> grid.openHiddenTiles()
            EditorCardId.FOCUS_GAME -> grid.openPageChooser(PageChooserKind.FOCUS_GAME)
            EditorCardId.NEW_SECTION -> grid.createSectionAtCursor()
            EditorCardId.BUTTONS -> grid.openGameButtons()
            else -> Unit
        }
    }

    private fun pressed(done: Boolean): EditorPress = if (done) EditorPress.DONE else EditorPress.BOUNDARY

    private fun CustomGridState.stripSubject(): Triple<Long?, Long?, List<EditorCardId>> =
        Triple(focusedTile?.id, focusedFolderMember?.id, editorStrip.map { it.id })
}
