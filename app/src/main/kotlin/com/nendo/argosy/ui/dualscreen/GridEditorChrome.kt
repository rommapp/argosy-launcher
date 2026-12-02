package com.nendo.argosy.ui.dualscreen

import com.nendo.argosy.domain.model.HomeScrollAxis
import com.nendo.argosy.domain.model.HomeTile
import com.nendo.argosy.domain.model.HomeTileTargetRef
import com.nendo.argosy.ui.components.CustomGridState
import com.nendo.argosy.ui.components.CustomGridTileContent
import com.nendo.argosy.ui.components.EditorArea
import com.nendo.argosy.ui.components.EditorCard
import com.nendo.argosy.ui.components.EditorCardId
import com.nendo.argosy.ui.components.EditorLevel
import com.nendo.argosy.ui.components.EditorPageThumb
import com.nendo.argosy.ui.components.EditorSolo
import com.nendo.argosy.ui.components.FullScreenPickerUi
import com.nendo.argosy.ui.components.pageThumbs
import com.nendo.argosy.ui.components.pickerUi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

private const val GRID_EDITOR_TOUCH_BUFFER = 32

/**
 * The grid editor's controls as the screen not showing the edited grid draws them. [owner] names
 * the Home that is editing; touches on the drawn controls go back to that Home only.
 * [holdStartedAtMs] is the uptime at which a gamepad hold on the focused destructive card began,
 * null while none is held. [thumbs] is empty below the All pages level, [tilePreview] above Tile.
 */
data class GridEditorChrome(
    val owner: SlotOwner,
    val level: EditorLevel,
    val pillFocused: Boolean,
    val scrolling: Boolean,
    val folderName: String?,
    val showsControls: Boolean,
    val showsStrip: Boolean,
    val tilePreview: GridEditorTilePreview?,
    val cards: List<EditorCard>,
    val cardIndex: Int,
    val stripFocused: Boolean,
    val solo: EditorSolo?,
    val holdStartedAtMs: Long?,
    val thumbs: List<EditorPageThumb>,
    val thumbIndex: Int,
    val thumbsFocused: Boolean,
    val currentPage: Int,
    val scrollAxis: HomeScrollAxis?,
    val picker: FullScreenPickerUi?
)

data class GridEditorHold(val cardId: EditorCardId, val startedAtMs: Long)

data class GridEditorTilePreview(val tile: HomeTile, val content: CustomGridTileContent)

/**
 * A touch on the grid editor's controls drawn on the other screen, run by the editing Home exactly
 * as the same touch on its own screen would be.
 */
sealed interface GridEditorCommand {
    data class SetLevel(val level: EditorLevel) : GridEditorCommand
    data class FocusCard(val index: Int) : GridEditorCommand
    data class StepCard(val index: Int, val delta: Int) : GridEditorCommand
    data class ActivateCard(val index: Int) : GridEditorCommand
    data class Slide(val value: Int) : GridEditorCommand
    data class ConfirmDestructive(val cardId: EditorCardId) : GridEditorCommand
    data class FocusThumb(val index: Int) : GridEditorCommand
    data class ActivateThumb(val index: Int) : GridEditorCommand
    data class SelectPickerTab(val index: Int) : GridEditorCommand
    data class SelectPickerRow(val index: Int) : GridEditorCommand
    data class SetPickerQuery(val query: String) : GridEditorCommand
    data object OpenPickerSearch : GridEditorCommand
    data object ClosePickerKeyboard : GridEditorCommand
    data object DismissPicker : GridEditorCommand
}

data class GridEditorTouch(val owner: SlotOwner, val command: GridEditorCommand)

/**
 * The grid editor's controls in edit mode, or null outside it. A [CustomGridState] with no editor
 * draws no controls anywhere. [hold] counts only while it names the card a held confirm would commit.
 * [focusedContent] is what the focused tile draws, previewed at the tile level.
 */
fun CustomGridState.gridEditorChrome(
    owner: SlotOwner,
    hold: GridEditorHold?,
    focusedContent: CustomGridTileContent?
): GridEditorChrome? {
    val editor = editor ?: return null
    val previewed = focusedTile?.takeIf { editor.level == EditorLevel.TILE }
    return GridEditorChrome(
        owner = owner,
        level = editor.level,
        pillFocused = editor.area == EditorArea.PILL,
        scrolling = isScrolling,
        folderName = (openFolder?.target as? HomeTileTargetRef.Folder)?.name?.takeIf { isFolderZoomed },
        showsControls = !isEditing || editor.solo != null,
        showsStrip = showsEditorStrip,
        tilePreview = previewed?.let { tile -> focusedContent?.let { GridEditorTilePreview(tile, it) } },
        cards = editorStrip,
        cardIndex = editor.cardIndex,
        stripFocused = editor.area == EditorArea.STRIP,
        solo = editor.solo,
        holdStartedAtMs = hold?.takeIf { it.cardId == editorHoldTarget }?.startedAtMs,
        thumbs = if (editor.level == EditorLevel.ALL) pageThumbs(this) else emptyList(),
        thumbIndex = editor.thumbIndex,
        thumbsFocused = editor.area == EditorArea.GRID && editor.solo == null,
        currentPage = page,
        scrollAxis = scrollAxis,
        picker = pickerUi()
    )
}

/**
 * Carries the grid editor's controls from the editing Home to the screen drawing them, and that
 * screen's touches back. One Home publishes at a time; a clear from any other owner leaves the
 * published controls in place. [onSent] runs after every touch that reached a publisher.
 */
class GridEditorChromeRelay(private val onSent: (GridEditorCommand) -> Unit = {}) {
    private val published = MutableStateFlow<GridEditorChrome?>(null)
    val chrome: StateFlow<GridEditorChrome?> = published.asStateFlow()

    private val sent = MutableSharedFlow<GridEditorTouch>(extraBufferCapacity = GRID_EDITOR_TOUCH_BUFFER)
    val touches: SharedFlow<GridEditorTouch> = sent.asSharedFlow()

    fun publish(chrome: GridEditorChrome) {
        published.value = chrome
    }

    fun clear(owner: SlotOwner) {
        published.update { current -> current?.takeIf { it.owner != owner } }
    }

    fun send(command: GridEditorCommand): Boolean {
        val owner = published.value?.owner ?: return false
        if (!sent.tryEmit(GridEditorTouch(owner, command))) return false
        onSent(command)
        return true
    }
}

/**
 * The slot the presentation screen draws once the grid editor's controls are weighed: they replace
 * what Home describes there (a focused item, a showcase, the media panel) while a second screen is
 * up and no game is live. Any other slot keeps the screen, and the controls stay on the edited one.
 */
fun PresentationSlot.withGridEditor(
    chrome: GridEditorChrome?,
    presentationUp: Boolean,
    dualScreen: Boolean,
    gameActive: Boolean
): PresentationSlot {
    if (chrome == null || !presentationUp || !dualScreen || gameActive) return this
    return if (yieldsToGridEditor) PresentationSlot.GridEditor(chrome) else this
}

private val PresentationSlot.yieldsToGridEditor: Boolean
    get() = this is PresentationSlot.Fallback ||
        this is PresentationSlot.Detail ||
        this is PresentationSlot.PlatformShowcase ||
        this is PresentationSlot.MediaPlayback
