package com.nendo.argosy.ui.cardart

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Texture
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewModelScope
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.filebrowser.FileBrowserMode
import com.nendo.argosy.ui.filebrowser.FileBrowserScreen
import com.nendo.argosy.ui.filebrowser.FileFilter
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.ModalInputEffect
import com.nendo.argosy.ui.primitives.OptionItem
import com.nendo.argosy.ui.screens.pattern.PatternChooserHost

private val PICTURE_EXTENSIONS = setOf("png", "jpg", "jpeg", "webp")

/**
 * The menu and the file browser of a card's own picture, over the page that opened them.
 */
@Composable
fun CardArtHost(viewModel: CardArtViewModel) {
    val target by viewModel.target.collectAsState()
    val arts by viewModel.arts.collectAsState()
    val handler = remember(viewModel) { CardArtInput(viewModel) }
    val shown = target
    ModalInputEffect(
        active = shown != null && !shown.isBrowsing,
        handler = handler,
        onInputLost = { if (viewModel.target.value?.isBrowsing == false) viewModel.close() }
    )
    PatternChooserHost(viewModel.pattern, viewModel.viewModelScope)
    if (shown == null) return
    if (shown.isBrowsing) {
        FileBrowserScreen(
            mode = FileBrowserMode.FILE_SELECTION,
            title = stringResource(R.string.card_art_browser_title),
            fileFilter = FileFilter(extensions = PICTURE_EXTENSIONS),
            initialPath = arts[shown.key]?.path,
            onPathSelected = viewModel::choose,
            onDismiss = viewModel::close
        )
        return
    }
    Modal(centered = true, title = shown.title, onDismiss = viewModel::close) {
        shown.rows.forEachIndexed { index, row ->
            OptionItem(
                label = stringResource(row.labelRes),
                icon = row.icon,
                value = if (row == CardArtRow.SHOW_NAME) {
                    stringResource(if (arts[shown.key]?.showName == true) R.string.card_art_on else R.string.card_art_off)
                } else {
                    null
                },
                isFocused = index == shown.focusIndex,
                onClick = { viewModel.run(row) }
            )
        }
    }
}

private val CardArtRow.labelRes: Int
    get() = when (this) {
        CardArtRow.CHOOSE -> R.string.card_art_menu_choose
        CardArtRow.SHOW_NAME -> R.string.card_art_menu_show_name
        CardArtRow.REMOVE -> R.string.card_art_menu_covers
        CardArtRow.PATTERN -> R.string.card_art_menu_pattern
    }

private val CardArtRow.icon
    get() = when (this) {
        CardArtRow.CHOOSE -> Icons.Outlined.Image
        CardArtRow.SHOW_NAME -> Icons.Outlined.TextFields
        CardArtRow.REMOVE -> Icons.Outlined.Layers
        CardArtRow.PATTERN -> Icons.Outlined.Texture
    }

private class CardArtInput(private val viewModel: CardArtViewModel) : InputHandler {
    override fun onUp(): InputResult = moved(-1)

    override fun onDown(): InputResult = moved(1)

    override fun onLeft(): InputResult = InputResult.HANDLED

    override fun onRight(): InputResult = InputResult.HANDLED

    override fun onConfirm(): InputResult {
        viewModel.confirmFocused()
        return InputResult.handled(SoundType.SELECT)
    }

    override fun onBack(): InputResult = closed()

    override fun onContextMenu(): InputResult = closed()

    override fun onMenu(): InputResult = closed()

    private fun closed(): InputResult {
        viewModel.close()
        return InputResult.handled(SoundType.CLOSE_MODAL)
    }

    private fun moved(delta: Int): InputResult =
        if (viewModel.moveFocus(delta)) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)
}
