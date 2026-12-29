package com.nendo.argosy.libretro.touch

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.DpSize
import com.nendo.argosy.data.local.entity.HotkeyAction
import com.nendo.argosy.data.repository.TouchLayoutRepository

/**
 * The layout of one orientation while it is edited, beside the [saved] layout it started from.
 */
class TouchLayoutDraft(saved: ResolvedLayout, private val defaults: ResolvedLayout) {

    var layout by mutableStateOf(saved)
        private set

    var selectedHotkey by mutableStateOf<HotkeyAction?>(null)
        private set

    private var saved by mutableStateOf(saved)

    val hasUnsavedChanges: Boolean get() = layout != saved

    /**
     * The stage the draft is shown on, which decides where a new button fits.
     */
    var stage: TouchStage = TouchStage(DpSize.Zero)

    /**
     * Puts [control] at [placement], and selects it when it is a hotkey button.
     */
    fun place(control: TouchControl, placement: GroupPlacement) {
        selectedHotkey = control.hotkey
        layout = when (control.kind) {
            TouchControlKind.DPAD -> layout.withGroup(GroupId.DPAD, placement)
            TouchControlKind.LEFT_STICK -> layout.withGroup(GroupId.LEFT_ANALOG, placement)
            TouchControlKind.RIGHT_STICK -> layout.withGroup(GroupId.RIGHT_ANALOG, placement)
            TouchControlKind.HOTKEY -> control.hotkey?.let { layout.withHotkey(it, placement) } ?: layout
            TouchControlKind.FACE, TouchControlKind.SHOULDER, TouchControlKind.SYSTEM ->
                layout.copy(buttonOverrides = layout.buttonOverrides + (control.key to placement))
        }
    }

    fun select(hotkey: HotkeyAction?) {
        selectedHotkey = hotkey
    }

    fun addHotkey(hotkey: HotkeyAction, spec: TouchLayoutSpec) {
        layout = layout.withHotkey(hotkey, freeHotkeyPlacement(spec, layout, stage))
        selectedHotkey = hotkey
    }

    fun removeSelectedHotkey() {
        val hotkey = selectedHotkey ?: return
        layout = layout.copy(hotkeys = layout.hotkeys - hotkey)
        selectedHotkey = null
    }

    fun restoreDefaults() {
        layout = defaults
        selectedHotkey = null
    }

    fun markSaved(written: ResolvedLayout) {
        saved = written
    }

    private fun ResolvedLayout.withGroup(id: GroupId, placement: GroupPlacement) =
        copy(placements = placements + (id to placement))

    private fun ResolvedLayout.withHotkey(hotkey: HotkeyAction, placement: GroupPlacement) =
        copy(hotkeys = hotkeys + (hotkey to placement))
}

/**
 * What both touch layout editors edit: a draft per orientation of one system, and the step the
 * player asked for while a draft still has changes to save.
 */
class TouchEditorState(
    val spec: TouchLayoutSpec,
    private val platformSlug: String,
    private val repository: TouchLayoutRepository
) {
    private val drafts = mutableStateMapOf<Int, TouchLayoutDraft>()
    private var heldStep by mutableStateOf<(() -> Unit)?>(null)

    val hasUnsavedChanges: Boolean get() = drafts.values.any { it.hasUnsavedChanges }

    val asksToDiscard: Boolean get() = heldStep != null

    fun draft(orientation: Int): TouchLayoutDraft? = drafts[orientation]

    /**
     * Loads the draft for [orientation], or keeps the one already open.
     */
    suspend fun open(orientation: Int) {
        if (orientation in drafts) return
        val saved = repository.load(spec, platformSlug, orientation)
        drafts[orientation] = TouchLayoutDraft(saved, LayoutDefaults.forOrientation(spec, orientation))
    }

    suspend fun save() {
        drafts.toMap().filterValues { it.hasUnsavedChanges }.forEach { (orientation, draft) ->
            val written = draft.layout
            repository.save(spec, platformSlug, orientation, written)
            draft.markSaved(written)
        }
    }

    /**
     * Runs [step], which leaves these drafts behind. With unsaved changes it waits for
     * [discardAndLeave] or [keepEditing].
     */
    fun leave(step: () -> Unit) {
        if (hasUnsavedChanges) heldStep = step else step()
    }

    fun discardAndLeave() {
        val step = heldStep
        heldStep = null
        step?.invoke()
    }

    fun keepEditing() {
        heldStep = null
    }
}
