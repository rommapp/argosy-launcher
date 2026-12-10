package com.nendo.argosy.ui.screens.gamedetail.modals

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import coil.compose.AsyncImage
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.components.ModalSearchField
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.LocalInputDispatcher
import com.nendo.argosy.ui.input.ModalInputEffect
import com.nendo.argosy.ui.primitives.ArgosyIndeterminateProgressBar
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.screens.gamedetail.delegates.MatchCandidateUi
import com.nendo.argosy.ui.screens.gamedetail.delegates.MatchPhase
import com.nendo.argosy.ui.screens.gamedetail.delegates.MetadataMatchDelegate
import com.nendo.argosy.ui.screens.gamedetail.delegates.MetadataMatchState
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.util.clickableNoFocus

/**
 * Search IGDB for the game a local file really is. Captures gamepad input while shown.
 */
@Composable
fun MetadataMatchModal(
    gameTitle: String,
    state: MetadataMatchState,
    delegate: MetadataMatchDelegate
) {
    val inputDispatcher = LocalInputDispatcher.current
    val currentState = rememberUpdatedState(state)

    val inputHandler = remember(delegate) {
        object : InputHandler {
            override fun onUp(): InputResult {
                delegate.moveFocus(-1)
                return InputResult.HANDLED
            }

            override fun onDown(): InputResult {
                delegate.moveFocus(1)
                return InputResult.HANDLED
            }

            override fun onLeft(): InputResult = InputResult.HANDLED

            override fun onRight(): InputResult = InputResult.HANDLED

            override fun onConfirm(): InputResult {
                if (currentState.value.applying) return InputResult.handled(SoundType.SILENT)
                delegate.confirmFocused()
                return InputResult.HANDLED
            }

            override fun onBack(): InputResult {
                if (currentState.value.applying) return InputResult.handled(SoundType.SILENT)
                delegate.dismiss()
                return InputResult.handled(SoundType.CLOSE_MODAL)
            }

            override fun onMenu(): InputResult = InputResult.HANDLED
            override fun onContextMenu(): InputResult = InputResult.HANDLED
            override fun onSecondaryAction(): InputResult = InputResult.HANDLED
            override fun onSelect(): InputResult = InputResult.HANDLED
            override fun onPrevSection(): InputResult = InputResult.HANDLED
            override fun onNextSection(): InputResult = InputResult.HANDLED
            override fun onPrevTrigger(): InputResult = InputResult.HANDLED
            override fun onNextTrigger(): InputResult = InputResult.HANDLED
        }
    }

    ModalInputEffect(active = true, handler = inputHandler, inputDispatcher = inputDispatcher)

    val listState = rememberLazyListState()
    FocusedScroll(listState = listState, focusedIndex = (state.focusIndex - 1).coerceAtLeast(0))

    Modal(
        title = stringResource(R.string.gamedetail_match_title),
        subtitle = gameTitle,
        onDismiss = { if (!state.applying) delegate.dismiss() }
    ) {
        ModalSearchField(
            query = state.query,
            onQueryChange = delegate::setQuery,
            keyboardOpen = state.keyboardOpen,
            onOpenKeyboard = delegate::openKeyboard,
            onCloseKeyboard = delegate::closeKeyboard,
            focused = state.searchFocused,
            placeholder = stringResource(R.string.gamedetail_match_search_placeholder),
            onSearch = delegate::search,
            modifier = Modifier.padding(bottom = Dimens.spacingSm)
        )
        when (state.phase) {
            MatchPhase.LOADING -> StatusLine(stringResource(R.string.gamedetail_match_loading), busy = true)
            MatchPhase.EMPTY -> StatusLine(stringResource(R.string.gamedetail_match_empty))
            MatchPhase.ERROR -> StatusLine(stringResource(R.string.gamedetail_match_error))
            MatchPhase.NEEDS_IGDB -> StatusLine(stringResource(R.string.gamedetail_match_needs_igdb))
            MatchPhase.RESULTS -> {
                when {
                    state.applying -> StatusLine(stringResource(R.string.gamedetail_match_applying), busy = true)
                    state.applyFailed -> StatusLine(stringResource(R.string.gamedetail_match_apply_error))
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
                ) {
                    itemsIndexed(state.results, key = { _, candidate -> candidate.igdbId }) { index, candidate ->
                        MatchRow(
                            candidate = candidate,
                            focused = state.focusIndex == index + 1,
                            enabled = !state.applying,
                            onClick = { delegate.select(candidate) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusLine(text: String, busy: Boolean = false) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Dimens.spacingSm),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = LocalArgosyTheme.current.textSecondary
        )
        if (busy) ArgosyIndeterminateProgressBar(modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun MatchRow(
    candidate: MatchCandidateUi,
    focused: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val theme = LocalArgosyTheme.current
    val shape = RoundedCornerShape(Dimens.radiusControl)
    val coverShape = RoundedCornerShape(Dimens.radiusSmall)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.menuRowHeightLg)
            .clip(shape)
            .argosyFocusIndicators(focused = focused, indicators = FocusIndicators.ListRow, shape = shape)
            .clickableNoFocus(enabled = enabled, onClick = onClick)
            .padding(horizontal = Dimens.spacingMd, vertical = Dimens.spacingSm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
    ) {
        Box(
            modifier = Modifier
                .size(width = Dimens.storageGameCoverWidth, height = Dimens.storageGameCoverHeight)
                .clip(coverShape)
                .background(theme.surfaceOverlay)
        ) {
            candidate.coverUrl?.let { url ->
                AsyncImage(
                    model = url,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = candidate.title,
                style = MaterialTheme.typography.titleSmall,
                color = if (focused) theme.focusLabel else theme.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            candidate.releaseYear?.let { year ->
                Text(
                    text = year.toString(),
                    style = MaterialTheme.typography.bodySmall,
                    color = theme.textSecondary
                )
            }
        }
    }
}
