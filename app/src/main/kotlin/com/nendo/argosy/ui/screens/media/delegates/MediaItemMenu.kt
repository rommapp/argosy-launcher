package com.nendo.argosy.ui.screens.media.delegates

import android.content.Context
import com.nendo.argosy.R
import com.nendo.argosy.core.notification.NotificationManager
import com.nendo.argosy.core.notification.NotificationText
import com.nendo.argosy.core.notification.showError
import com.nendo.argosy.data.media.MediaAvailabilityVerifier
import com.nendo.argosy.data.repository.MediaRepository
import com.nendo.argosy.ui.screens.media.MediaDownloadPrompt
import com.nendo.argosy.ui.screens.media.MediaDownloadStep
import com.nendo.argosy.ui.screens.media.MediaItemUi
import com.nendo.argosy.ui.screens.media.MediaMenuAction
import com.nendo.argosy.ui.screens.media.MediaMenuContext
import com.nendo.argosy.ui.screens.media.MediaMenuState
import com.nendo.argosy.ui.screens.media.MediaMenuTarget
import com.nendo.argosy.ui.screens.media.buildMediaMenu
import com.nendo.argosy.ui.screens.media.toMediaItemUi
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MediaItemMenuUi(
    val menu: MediaMenuState? = null,
    val downloadPrompt: MediaDownloadPrompt? = null
) {
    val isOpen: Boolean get() = menu != null || downloadPrompt != null
}

/**
 * The Options menu of a film, show or episode in a list, and the download prompt it leads to. Each
 * screen that shows one injects its own and calls [bind] once.
 */
class MediaItemMenu @Inject constructor(
    @ApplicationContext private val context: Context,
    private val mediaRepository: MediaRepository,
    private val downloadDelegate: MediaDownloadDelegate,
    private val availabilityVerifier: MediaAvailabilityVerifier,
    private val notificationManager: NotificationManager
) {
    private val _state = MutableStateFlow(MediaItemMenuUi())
    val state: StateFlow<MediaItemMenuUi> = _state.asStateFlow()

    private lateinit var scope: CoroutineScope
    private var onChanged: () -> Unit = {}
    private var onRefreshLibrary: () -> Unit = {}
    private var onEditButtons: (() -> Unit)? = null
    private var item: MediaItemUi? = null
    private var startOverItemId: String? = null

    /**
     * [onChanged] runs after a watched or favorite mark is stored. A null [onEditButtons] leaves the
     * Buttons row out.
     */
    fun bind(
        scope: CoroutineScope,
        onChanged: () -> Unit,
        onRefreshLibrary: () -> Unit,
        onEditButtons: (() -> Unit)? = null
    ) {
        this.scope = scope
        this.onChanged = onChanged
        this.onRefreshLibrary = onRefreshLibrary
        this.onEditButtons = onEditButtons
    }

    /**
     * Opens the menu for a stored item. [startOverItemId] is what Start Over plays, or null when
     * there's nothing to start over.
     */
    fun open(itemId: String, startOverItemId: String?) {
        scope.launch {
            val entity = mediaRepository.getItem(itemId) ?: return@launch
            val shown = entity.toMediaItemUi(
                mediaRepository,
                mediaRepository.getUserData(itemId),
                availabilityVerifier.availability.value
            )
            open(shown, startOverItemId)
        }
    }

    /**
     * Opens the menu for [target], or for the library alone when it is null.
     */
    fun open(
        target: MediaItemUi?,
        startOverItemId: String? = target?.takeIf { it.isPlayable && it.hasResumePosition }?.itemId
    ) {
        item = target
        this.startOverItemId = startOverItemId
        _state.value = MediaItemMenuUi(
            menu = MediaMenuState(
                targetItemId = target?.itemId.orEmpty(),
                title = target?.title ?: context.getString(R.string.media_library_title),
                subtitle = target?.let { it.seriesName ?: it.year?.toString() },
                target = MediaMenuTarget.LIBRARY_ITEM,
                targetIsSeries = target?.isSeries == true,
                actions = buildMediaMenu(
                    MediaMenuContext(
                        target = MediaMenuTarget.LIBRARY_ITEM,
                        hasItem = target != null,
                        isSeries = target?.isSeries == true,
                        isDownloaded = target?.isDownloaded == true,
                        canStartOver = startOverItemId != null,
                        canEditButtons = onEditButtons != null
                    )
                ),
                targetPlayed = target?.played == true,
                targetIsFavorite = target?.isFavorite == true
            )
        )
    }

    fun dismiss() = _state.update { it.copy(menu = null) }

    fun moveFocus(delta: Int) = focusRow { (it.focusedIndex + delta).mod(it.actions.size) }

    fun focus(index: Int) = focusRow { index.coerceIn(0, it.actions.lastIndex) }

    private fun focusRow(indexIn: (MediaMenuState) -> Int) {
        _state.update { state ->
            val menu = state.menu?.takeIf { it.actions.isNotEmpty() } ?: return@update state
            state.copy(menu = menu.copy(focusedIndex = indexIn(menu)))
        }
    }

    fun confirm(onOpenDetails: (String) -> Unit, onStartOver: (String) -> Unit) {
        val menu = _state.value.menu ?: return
        val target = item
        dismiss()
        when (menu.focusedAction) {
            MediaMenuAction.OpenDetails -> target?.let { onOpenDetails(it.detailItemId) }
            MediaMenuAction.StartOver -> startOverItemId?.let(onStartOver)
            MediaMenuAction.ToggleWatched -> change { mediaRepository.setPlayed(menu.targetItemId, !menu.targetPlayed) }
            MediaMenuAction.ToggleFavorite ->
                change { mediaRepository.setFavorite(menu.targetItemId, !menu.targetIsFavorite) }
            MediaMenuAction.Download -> target?.let(::openDownload)
            MediaMenuAction.RemoveDownloads -> target?.let(::openRemoval)
            MediaMenuAction.RefreshLibrary -> onRefreshLibrary()
            MediaMenuAction.EditButtons -> onEditButtons?.invoke()
            MediaMenuAction.DownloadSeason,
            MediaMenuAction.RemoveSeasonDownloads,
            MediaMenuAction.RefreshSeries,
            MediaMenuAction.GoToLibrary,
            null -> Unit
        }
    }

    private fun change(store: suspend () -> Unit) {
        scope.launch {
            store()
            onChanged()
        }
    }

    private fun openDownload(target: MediaItemUi) {
        scope.launch {
            when (val outcome = downloadDelegate.openPrompt(target)) {
                is MediaDownloadPromptOutcome.Ready -> showPrompt(outcome.prompt)
                is MediaDownloadPromptOutcome.Refused ->
                    notificationManager.showError(NotificationText.Raw(outcome.reason))
            }
        }
    }

    private fun openRemoval(target: MediaItemUi) {
        scope.launch { showPrompt(downloadDelegate.openRemovalPrompt(target)) }
    }

    private fun showPrompt(prompt: MediaDownloadPrompt?) = _state.update { it.copy(downloadPrompt = prompt) }

    fun dismissDownload() = showPrompt(null)

    fun moveDownloadFocus(delta: Int) = changePrompt { downloadDelegate.moveFocus(it, delta) }

    fun focusDownload(index: Int) = changePrompt { downloadDelegate.focus(it, index) }

    fun moveDownloadSideways(towardsEnd: Boolean) = changePrompt {
        if (it.step == MediaDownloadStep.EPISODES) downloadDelegate.moveSideways(it, towardsEnd) else it
    }

    private fun changePrompt(transform: (MediaDownloadPrompt) -> MediaDownloadPrompt) {
        _state.update { state -> state.copy(downloadPrompt = state.downloadPrompt?.let(transform)) }
    }

    fun confirmDownload() {
        val prompt = _state.value.downloadPrompt ?: return
        val target = item ?: return
        if (prompt.step != MediaDownloadStep.EPISODES) {
            scope.launch { showPrompt(downloadDelegate.advance(prompt, target)) }
            return
        }
        when {
            prompt.episodes.isCancelFocused -> dismissDownload()
            prompt.episodes.isConfirmFocused -> commitEpisodes()
            else -> changePrompt(downloadDelegate::toggleEpisode)
        }
    }

    fun commitEpisodes() {
        val prompt = _state.value.downloadPrompt ?: return
        if (prompt.step != MediaDownloadStep.EPISODES || !prompt.episodes.hasSelection) return
        scope.launch { showPrompt(downloadDelegate.confirmEpisodeSelection(prompt)) }
    }
}
