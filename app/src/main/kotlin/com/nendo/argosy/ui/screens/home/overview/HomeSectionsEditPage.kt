package com.nendo.argosy.ui.screens.home.overview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.data.preferences.CardArt
import com.nendo.argosy.domain.model.HomeSection
import com.nendo.argosy.domain.model.HomeSectionKey
import com.nendo.argosy.ui.components.FooterHints
import com.nendo.argosy.ui.components.GridDragReorderState
import com.nendo.argosy.ui.components.GridFocusedScroll
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.SectionCard
import com.nendo.argosy.ui.components.SectionCardUi
import com.nendo.argosy.ui.components.gridDragReorderContainer
import com.nendo.argosy.ui.components.gridDragReorderItem
import com.nendo.argosy.ui.components.rememberGridDragReorderState
import com.nendo.argosy.ui.components.sectionCardColumns
import com.nendo.argosy.ui.components.withNavBarClearance
import com.nendo.argosy.ui.home.sections.HomeSectionsEditor
import com.nendo.argosy.ui.home.sections.HomeSectionsEditorState
import com.nendo.argosy.ui.home.sections.HomeSectionsGridInput
import com.nendo.argosy.ui.home.sections.homeSectionsHints
import com.nendo.argosy.ui.input.ModalInputEffect
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.IconActionButton
import com.nendo.argosy.ui.screens.home.HomeUiState
import com.nendo.argosy.ui.screens.home.HomeViewModel
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.scrollEdgeFade

private const val HIDDEN_HEADER = "hiddenHeader"
private const val HEADERS_ABOVE_SHOWN = 1
private const val HEADERS_ABOVE_HIDDEN = 2

@Composable
internal fun HomeSectionsEditPage(uiState: HomeUiState, arts: Map<HomeSectionKey, CardArt>, viewModel: HomeViewModel) {
    val cardOf: @Composable (HomeSection) -> SectionCardUi = { uiState.sectionCard(it, arts).copy(namesPicture = true) }
    val tokens = ComponentDefaults.LibraryLanding
    val overview = viewModel.overview
    val editor = overview.editor
    val state by editor.state.collectAsState()
    val gridState = rememberLazyGridState()
    val haptics = LocalHapticFeedback.current
    val handler = remember(viewModel) {
        HomeSectionsGridInput(editor, columns = overview::columns, onDone = viewModel::stopEditingSections)
    }
    ModalInputEffect(active = true, handler = handler, onInputLost = viewModel::stopEditingSections)
    val dragState = rememberGridDragReorderState(
        gridState = gridState,
        canDrag = { key -> key is String && (key == HIDDEN_HEADER || HomeSectionKey(key).group != null) },
        onLift = { key ->
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            editor.lift(state.indexOf(HomeSectionKey(key as String)))
        },
        onMove = editor::dragHeldTo,
        onDrop = { editor.drop() }
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val inset = tokens.edgeInsetDp.dp + tokens.contentPaddingDp.dp
        val columns = sectionCardColumns((maxWidth - inset * 2).value)
        LaunchedEffect(columns) { overview.setColumns(columns) }
        GridFocusedScroll(
            gridState = gridState,
            focusedIndex = if (dragState.draggingKey != null) {
                -1
            } else {
                state.focusedIndex + if (state.focusedIsShown) HEADERS_ABOVE_SHOWN else HEADERS_ABOVE_HIDDEN
            }
        )
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = gridState,
            contentPadding = PaddingValues(
                start = inset,
                end = inset,
                top = tokens.contentPaddingDp.dp,
                bottom = withNavBarClearance(ComponentDefaults.GamesView.contentBottomDp.dp)
            ),
            horizontalArrangement = Arrangement.spacedBy(tokens.cellGapDp.dp),
            verticalArrangement = Arrangement.spacedBy(tokens.cellGapDp.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(top = tokens.contentTopDp.dp)
                .scrollEdgeFade(gridState)
                .gridDragReorderContainer(dragState, sidePadding = inset)
        ) {
            partHeader("shownHeader") { stringResource(R.string.home_sections_part_shown) }
            sectionCards(state.shown, firstIndex = 0, cardOf, state, editor, dragState)
            partHeader(HIDDEN_HEADER) { stringResource(R.string.home_sections_part_hidden) }
            sectionCards(state.hidden, firstIndex = state.shown.size, cardOf, state, editor, dragState)
            if (state.hidden.isEmpty()) {
                item(key = "nothingHidden", span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        text = stringResource(R.string.home_sections_nothing_hidden),
                        style = LocalArgosyType.current.fact,
                        color = LocalArgosyTheme.current.textSecondary
                    )
                }
            }
        }
        Text(
            text = stringResource(R.string.home_sections_editor_title),
            style = LocalArgosyType.current.screenTitle,
            color = LocalArgosyTheme.current.textPrimary,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(
                    start = ComponentDefaults.GamesView.headerInsetStartDp.dp,
                    top = ComponentDefaults.GamesView.headerInsetTopDp.dp
                )
        )
    }

    val hints = homeSectionsHints(state, InputButton.DPAD)
    FooterHints(
        hints = if (state.isHolding) hints else hints + (InputButton.B to stringResource(R.string.home_sections_hint_done)),
        forced = true,
        onHintClick = { button ->
            when (button) {
                InputButton.A -> handler.onConfirm()
                InputButton.B -> handler.onBack()
                InputButton.X -> handler.onContextMenu()
                InputButton.Y -> handler.onSecondaryAction()
                else -> Unit
            }
        }
    )
}

private fun LazyGridScope.partHeader(key: String, title: @Composable () -> String) =
    item(key = key, span = { GridItemSpan(maxLineSpan) }) { GroupHeader(title = title(), inset = false) }

private fun LazyGridScope.sectionCards(
    sections: List<HomeSection>,
    firstIndex: Int,
    cardOf: @Composable (HomeSection) -> SectionCardUi,
    state: HomeSectionsEditorState,
    editor: HomeSectionsEditor,
    dragState: GridDragReorderState
) = itemsIndexed(sections, key = { _, section -> section.key.value }) { offset, section ->
    val index = firstIndex + offset
    val isShown = index < state.shown.size
    val card = cardOf(section)
    SectionCard(
        card = card,
        isFocused = state.focusedIndex == index,
        isHeld = state.held?.key == section.key,
        onClick = { if (!state.isHolding) editor.focus(index) },
        onLongClick = null,
        modifier = cardMotion(dragState, section.key.value)
    ) {
        IconActionButton(
            icon = if (isShown) Icons.Default.Remove else Icons.Default.Add,
            contentDescription = stringResource(
                if (isShown) R.string.home_sections_hide_desc else R.string.home_sections_show_desc,
                card.name
            ),
            onClick = { editor.swapAt(index) },
            onArt = true,
            modifier = Modifier.align(Alignment.TopEnd)
        )
    }
}

private fun LazyGridItemScope.cardMotion(dragState: GridDragReorderState, key: String): Modifier =
    (if (dragState.draggingKey == key) Modifier else Modifier.animateItem()).gridDragReorderItem(dragState, key)
