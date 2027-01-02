package com.nendo.argosy.ui.screens.audiobooks.page

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Info
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.BlurredBackdrop
import com.nendo.argosy.ui.components.EnumPickerModal
import com.nendo.argosy.ui.components.FooterHints
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.LocalNavBarClearance
import com.nendo.argosy.ui.components.musicplayer.book.SLEEP_TIMERS
import com.nendo.argosy.ui.components.musicplayer.book.place
import com.nendo.argosy.ui.components.musicplayer.book.sleepLabel
import com.nendo.argosy.ui.detail.DetailFrame
import com.nendo.argosy.ui.detail.DetailRailEntry
import com.nendo.argosy.ui.dualscreen.PresentOnCompanionLive
import com.nendo.argosy.ui.dualscreen.PresentationSlot
import com.nendo.argosy.ui.dualscreen.SlotOwner
import com.nendo.argosy.ui.dualscreen.presentationTakesSlotsState
import com.nendo.argosy.ui.input.LocalHintTapDispatch
import com.nendo.argosy.ui.input.LocalInputDispatcher
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.ui.screens.audiobooks.SHOWCASE_STEP_SECONDS
import com.nendo.argosy.ui.primitives.ArgosyConfirmModalHost
import com.nendo.argosy.ui.retro.LocalRetroBarOver
import com.nendo.argosy.ui.retro.rememberRetroPageInput
import com.nendo.argosy.ui.screens.audiobooks.BookKey
import com.nendo.argosy.ui.screens.audiobooks.BookShowcaseState
import com.nendo.argosy.ui.screens.audiobooks.BookTile
import com.nendo.argosy.ui.screens.audiobooks.BookUi
import com.nendo.argosy.ui.screens.audiobooks.retro.RetroBookPage
import com.nendo.argosy.ui.screens.media.components.MediaDetailSkeleton
import com.nendo.argosy.ui.screens.media.components.MediaErrorState
import com.nendo.argosy.ui.theme.PixelLook
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private const val BOOK_SLOT_OWNER = "audiobook"

@Composable
fun BookPageScreen(book: BookKey, onBack: () -> Unit, viewModel: BookPageViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsState()
    val inputDispatcher = LocalInputDispatcher.current
    val pageInput = remember(viewModel, onBack) { BookPageInputHandler(viewModel, onBack) }
    val inputHandler = rememberRetroPageInput(pageInput, Screen.Audiobooks.route, onCurrent = onBack) {
        viewModel.uiState.value.let { it.picker == null && !it.asksRemoval }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(book) { viewModel.load(book) }
    DisposableEffect(lifecycleOwner, inputHandler) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                inputDispatcher.subscribeView(inputHandler, forRoute = Screen.ROUTE_AUDIOBOOK)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        inputDispatcher.subscribeView(inputHandler, forRoute = Screen.ROUTE_AUDIOBOOK)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(viewModel, uiState.playback?.isPlaying) {
        while (isActive && uiState.playback?.isPlaying == true) {
            viewModel.samplePosition()
            delay(ComponentDefaults.MusicPlayer.positionPollMs.toLong())
        }
    }

    val shown = uiState.book
    if (shown != null && presentationTakesSlotsState()) BookOnPresentation(uiState, shown, viewModel)
    if (PixelLook.isOn) {
        CompositionLocalProvider(LocalRetroBarOver provides inputHandler.barOver()) { RetroBookPage(uiState, viewModel) }
    } else {
        ModernBookPage(uiState, viewModel, onBack)
    }
    BookPagePickers(uiState, viewModel)
}

@Composable
private fun ModernBookPage(uiState: BookPageUi, viewModel: BookPageViewModel, onBack: () -> Unit) {
    val shown = uiState.book
    Box(modifier = Modifier.fillMaxSize()) {
        BlurredBackdrop(model = shown?.coverUrl)
        when {
            shown != null -> DetailFrame(
                entries = listOf(
                    DetailRailEntry(Icons.Default.Info, stringResource(R.string.book_page_rail_overview)),
                    DetailRailEntry(Icons.AutoMirrored.Filled.List, stringResource(R.string.book_page_rail_chapters))
                ),
                currentIndex = uiState.zone.ordinal,
                railFocused = false,
                onSelectEntry = { index -> if (index == 0) viewModel.showControls() else viewModel.showChapters() },
                onBackTap = onBack,
                backDescription = stringResource(R.string.book_page_back),
                modifier = Modifier.padding(bottom = LocalNavBarClearance.current)
            ) {
                BookPageContent(uiState, shown, viewModel)
            }
            uiState.isLoading -> MediaDetailSkeleton()
            else -> MediaErrorState(message = stringResource(R.string.book_page_failed))
        }
        if (shown != null && uiState.picker == null && uiState.chapters.isNotEmpty()) {
            val label = if (uiState.zone == BookPageZone.CONTROLS) R.string.book_page_hint_chapters else R.string.book_page_hint_buttons
            FooterHints(
                hints = listOf(InputButton.Y to stringResource(label)),
                onHintClick = LocalHintTapDispatch.current
            )
        }
    }
}

@Composable
private fun BookOnPresentation(state: BookPageUi, book: BookUi, viewModel: BookPageViewModel) {
    val position by viewModel.position.collectAsState()
    val owner = remember(viewModel) { SlotOwner.of(BOOK_SLOT_OWNER, viewModel) }
    val seconds = (position / SHOWCASE_STEP_SECONDS).toInt() * SHOWCASE_STEP_SECONDS
    val current = if (state.isPlayer) book.copy(positionSeconds = seconds, isFinished = false) else book
    val showcase = BookShowcaseState(BookTile.Book(current), state.hasSquareCovers, state.currentChapter)
    PresentOnCompanionLive(owner = owner, slot = PresentationSlot.BookShowcase(showcase))
}

@Composable
private fun BookPagePickers(state: BookPageUi, viewModel: BookPageViewModel) {
    val playback = state.playback
    EnumPickerModal(
        title = stringResource(R.string.book_page_speed_title),
        options = BOOK_SPEEDS.map { stringResource(R.string.quick_book_speed_value, it) },
        selectedIndex = speedPlace(playback?.speed ?: 1f),
        onSelect = viewModel::pickSpeed,
        onDismiss = viewModel::closePicker,
        visible = state.picker == BookPagePicker.SPEED
    )
    EnumPickerModal(
        title = stringResource(R.string.book_page_sleep_title),
        options = SLEEP_TIMERS.map { sleepLabel(it) },
        selectedIndex = playback?.sleepTimer.place(),
        onSelect = viewModel::pickSleepTimer,
        onDismiss = viewModel::closePicker,
        visible = state.picker == BookPagePicker.SLEEP
    )
    val options = remember(state.options) { state.options }
    EnumPickerModal(
        title = state.book?.title ?: stringResource(R.string.book_page_options),
        options = options.map { stringResource(it.labelRes) },
        selectedIndex = -1,
        onSelect = { place -> options.getOrNull(place)?.let(viewModel::pickOption) },
        onDismiss = viewModel::closePicker,
        visible = state.picker == BookPagePicker.OPTIONS
    )
    ArgosyConfirmModalHost(
        visible = state.asksRemoval,
        title = stringResource(R.string.book_page_remove_download_title),
        message = stringResource(R.string.book_page_remove_download_message),
        confirmLabel = stringResource(R.string.book_page_remove_download_confirm),
        onConfirm = viewModel::confirmRemoval,
        onDismiss = viewModel::closeRemoval,
        destructive = true
    )
}

private val BookOption.labelRes: Int
    get() = when (this) {
        BookOption.START_OVER -> R.string.book_page_option_start_over
        BookOption.MARK_FINISHED -> R.string.book_page_option_finished
        BookOption.MARK_NOT_FINISHED -> R.string.book_page_option_not_finished
        BookOption.REMOVE_FROM_LISTENING -> R.string.book_page_option_remove
        BookOption.DOWNLOAD -> R.string.book_page_option_download
        BookOption.CANCEL_DOWNLOAD -> R.string.book_page_option_cancel_download
    }
