package com.nendo.argosy.ui.screens.gamedetail.modals

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.data.download.DownloadFormats
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.ModalInputEffect
import com.nendo.argosy.ui.primitives.OptionItem
import com.nendo.argosy.ui.screens.gamedetail.delegates.DownloadAsDelegate
import kotlinx.coroutines.CoroutineScope

/**
 * The menu of [downloadAs], over Game Details. [scope] outlives the menu and starts the download.
 */
@Composable
fun DownloadAsHost(downloadAs: DownloadAsDelegate, scope: CoroutineScope) {
    val state by downloadAs.state.collectAsState()
    val shown = state?.takeIf { it.isOpen }
    val handler = remember(downloadAs, scope) { DownloadAsInput(downloadAs, scope) }
    ModalInputEffect(active = shown != null, handler = handler, onInputLost = downloadAs::close)
    if (shown == null) return
    Modal(
        title = stringResource(R.string.gamedetail_download_as_title),
        subtitle = shown.gameTitle,
        onDismiss = downloadAs::close
    ) {
        val list = rememberLazyListState()
        FocusedScroll(listState = list, focusedIndex = shown.focusIndex)
        LazyColumn(state = list, modifier = Modifier.weight(1f, fill = false)) {
            itemsIndexed(shown.formats, key = { _, format -> format }) { index, format ->
                OptionItem(
                    label = if (format == DownloadFormats.ORIGINAL) {
                        stringResource(R.string.gamedetail_download_as_original)
                    } else {
                        DownloadFormats.label(format)
                    },
                    isFocused = shown.focusIndex == index,
                    isSelected = shown.usualIndex == index,
                    onClick = { downloadAs.choose(scope, index) }
                )
            }
        }
    }
}

private class DownloadAsInput(private val downloadAs: DownloadAsDelegate, private val scope: CoroutineScope) : InputHandler {
    override fun onUp(): InputResult = moved(-1)

    override fun onDown(): InputResult = moved(1)

    override fun onLeft(): InputResult = InputResult.HANDLED

    override fun onRight(): InputResult = InputResult.HANDLED

    override fun onConfirm(): InputResult {
        downloadAs.confirmFocused(scope)
        return InputResult.handled(SoundType.SELECT)
    }

    override fun onBack(): InputResult = closed()

    override fun onMenu(): InputResult = closed()

    private fun closed(): InputResult {
        downloadAs.close()
        return InputResult.handled(SoundType.CLOSE_MODAL)
    }

    private fun moved(delta: Int): InputResult =
        if (downloadAs.moveFocus(delta)) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)
}
