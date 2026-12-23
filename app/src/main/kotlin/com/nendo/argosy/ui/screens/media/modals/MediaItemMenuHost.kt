package com.nendo.argosy.ui.screens.media.modals

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.nendo.argosy.ui.screens.media.delegates.MediaItemMenu

/**
 * Draws [itemMenu]: the Options menu and the download prompt it opens.
 */
@Composable
fun MediaItemMenuHost(
    itemMenu: MediaItemMenu,
    onOpenDetails: (String) -> Unit,
    onStartOver: (String) -> Unit
) {
    val state by itemMenu.state.collectAsState()

    MediaDownloadModalHost(
        prompt = state.downloadPrompt,
        onMove = itemMenu::moveDownloadFocus,
        onFocus = itemMenu::focusDownload,
        onConfirm = itemMenu::confirmDownload,
        onDismiss = itemMenu::dismissDownload,
        onCollapseSeason = itemMenu::moveDownloadSideways,
        onCommitSelection = itemMenu::commitEpisodes
    )

    MediaDetailMenuModalHost(
        menu = state.menu,
        onMove = itemMenu::moveFocus,
        onFocus = itemMenu::focus,
        onConfirm = { itemMenu.confirm(onOpenDetails, onStartOver) },
        onDismiss = itemMenu::dismiss
    )
}
