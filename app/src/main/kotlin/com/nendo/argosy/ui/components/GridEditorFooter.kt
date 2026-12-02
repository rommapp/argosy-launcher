package com.nendo.argosy.ui.components

import androidx.annotation.StringRes
import com.nendo.argosy.R

data class EditorFooterHint(val button: InputButton, @StringRes val labelRes: Int)

/**
 * The footer hints of the custom grid's edit mode, or null outside it.
 */
fun CustomGridState.editorFooterHints(): List<EditorFooterHint>? {
    val editor = editor ?: return null
    if (editor.solo != null) {
        return listOf(
            EditorFooterHint(InputButton.A, R.string.home_footer_editor_keep),
            EditorFooterHint(InputButton.B, R.string.home_footer_editor_revert)
        )
    }
    if (isEditing) {
        return buildList {
            add(EditorFooterHint(InputButton.LB_RB, R.string.home_footer_editor_width))
            add(EditorFooterHint(InputButton.LT_RT, R.string.home_footer_editor_height))
            val lifted = editingTile
            if (lifted != null && lookCard(lifted) != null) {
                add(EditorFooterHint(InputButton.Y, R.string.home_footer_editor_look))
            }
            add(EditorFooterHint(InputButton.START, R.string.home_footer_editor_done))
        }
    }
    return buildList {
        add(EditorFooterHint(InputButton.LT_RT, R.string.home_footer_editor_level))
        val onGrid = editor.area == EditorArea.GRID
        if (onGrid && isOnAddPage && (editor.level == EditorLevel.TILE || editor.level == EditorLevel.PAGE)) {
            add(EditorFooterHint(InputButton.A, R.string.home_footer_editor_add_page))
        }
        val onTile = editor.level == EditorLevel.TILE && onGrid && focusedTile != null
        if (onTile) {
            add(EditorFooterHint(InputButton.A, R.string.home_footer_editor_lift))
            if (editorStrip.isNotEmpty()) add(EditorFooterHint(InputButton.A, R.string.home_footer_editor_hold_settings))
        }
        if (editor.area == EditorArea.STRIP) {
            add(EditorFooterHint(InputButton.X, R.string.home_footer_editor_grid))
        } else if (editorStrip.isNotEmpty()) {
            add(EditorFooterHint(InputButton.X, R.string.home_footer_editor_options))
        }
        val holdCard = focusedEditorCard as? EditorCard.Destructive
        if (editorHoldTarget != null && holdCard != null) {
            add(EditorFooterHint(InputButton.A, holdCard.holdHintRes))
        }
        add(EditorFooterHint(InputButton.START, R.string.home_footer_editor_done))
    }
}

fun FullScreenPickerUi.footerHints(): List<EditorFooterHint> = buildList {
    if (showsTabs) add(EditorFooterHint(InputButton.LB_RB, R.string.home_footer_tile_picker_tab))
    if (jumpsByLetter) add(EditorFooterHint(InputButton.LT_RT, R.string.home_footer_tile_picker_jump))
    if (search != null) add(EditorFooterHint(InputButton.Y, R.string.home_footer_tile_picker_search))
    add(EditorFooterHint(InputButton.B, R.string.home_footer_tile_picker_back))
}
