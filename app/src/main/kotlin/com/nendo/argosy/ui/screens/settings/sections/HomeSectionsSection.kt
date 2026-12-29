package com.nendo.argosy.ui.screens.settings.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeSection
import com.nendo.argosy.domain.model.HomeSectionKey
import com.nendo.argosy.ui.common.icon
import com.nendo.argosy.ui.common.kindRes
import com.nendo.argosy.ui.common.labelRes
import com.nendo.argosy.ui.components.DragReorderState
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.LocalNavBarOverlayInset
import com.nendo.argosy.ui.components.PlatformGlyph
import com.nendo.argosy.ui.components.SectionFocusedScroll
import com.nendo.argosy.ui.components.dragReorderContainer
import com.nendo.argosy.ui.components.dragReorderItem
import com.nendo.argosy.ui.components.liftedReorderHints
import com.nendo.argosy.ui.components.rememberDragReorderState
import com.nendo.argosy.ui.home.sections.HomeSectionsEditor
import com.nendo.argosy.ui.home.sections.HomeSectionsEditorState
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.IconActionButton
import com.nendo.argosy.ui.primitives.RowIcon
import com.nendo.argosy.ui.primitives.rowFrameModifier
import com.nendo.argosy.ui.primitives.rowLabelColor
import com.nendo.argosy.ui.primitives.rowSupportingColor
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.screens.settings.components.LocalSettingsTouchFocus
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.scrollEdgeFade

private const val HIDDEN_HEADER = "hiddenHeader"
private const val HEADERS_ABOVE_SHOWN = 1
private const val HEADERS_ABOVE_HIDDEN = 2

@Composable
fun HomeSectionsSection(viewModel: SettingsViewModel) {
    val editor = viewModel.homeSections
    val state by editor.state.collectAsState()
    val listState = rememberLazyListState()
    val haptics = LocalHapticFeedback.current
    val dragState = rememberDragReorderState(
        listState = listState,
        canDrag = { key -> key is String && (key == HIDDEN_HEADER || HomeSectionKey(key).group != null) },
        onLift = { key ->
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            editor.lift(state.indexOf(HomeSectionKey(key as String)))
        },
        onMove = { _, listIndex -> editor.dragHeldTo(listIndex) },
        onDrop = { editor.drop() }
    )
    val bottomInset = LocalNavBarOverlayInset.current
    val frame = ComponentDefaults.SettingsFrame

    SectionFocusedScroll(
        listState = listState,
        focusedIndex = state.focusedIndex,
        focusToListIndex = { it + if (it < state.shown.size) HEADERS_ABOVE_SHOWN else HEADERS_ABOVE_HIDDEN },
        sections = emptyList(),
        isTouchMode = LocalSettingsTouchFocus.current.isTouchMode || dragState.draggingKey != null,
        bottomInset = bottomInset
    )
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .padding(Dimens.spacingMd)
            .scrollEdgeFade(listState, length = frame.fadeTopDp.dp, end = false)
            .scrollEdgeFade(listState, length = frame.fadeBottomDp.dp, start = false)
            .dragReorderContainer(dragState),
        contentPadding = PaddingValues(bottom = bottomInset + frame.contentBottomDp.dp),
        verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        item(key = "shownHeader") { PartHeader(stringResource(R.string.home_sections_part_shown)) }
        sectionRows(state.shown, firstIndex = 0, state, editor, dragState)
        item(key = HIDDEN_HEADER) { PartHeader(stringResource(R.string.home_sections_part_hidden)) }
        sectionRows(state.hidden, firstIndex = state.shown.size, state, editor, dragState)
        if (state.hidden.isEmpty()) {
            item(key = "nothingHidden") {
                Text(
                    text = stringResource(R.string.home_sections_nothing_hidden),
                    style = LocalArgosyType.current.fact,
                    color = LocalArgosyTheme.current.textSecondary,
                    modifier = Modifier.padding(Dimens.spacingSm)
                )
            }
        }
    }
}

@Composable
internal fun homeSectionsHints(state: HomeSectionsEditorState): List<Pair<InputButton, String>> =
    if (state.isHolding) {
        liftedReorderHints(
            move = stringResource(R.string.home_sections_hint_held_move),
            cancel = stringResource(R.string.home_sections_hint_put_back)
        )
    } else {
        listOf(
            InputButton.Y to stringResource(R.string.home_sections_hint_move),
            InputButton.X to stringResource(
                if (state.focusedIsShown) R.string.home_sections_hint_hide else R.string.home_sections_hint_show
            )
        )
    }

private fun HomeSectionsEditor.dragHeldTo(listIndex: Int) {
    val now = state.value
    val held = now.held ?: return
    val hiddenHeader = now.shown.size + HEADERS_ABOVE_SHOWN
    val lastShown = if (held.shown) hiddenHeader - 1 else hiddenHeader
    val firstHidden = if (held.shown) hiddenHeader else hiddenHeader + 1
    if (listIndex <= lastShown) {
        moveHeldTo(shown = true, index = listIndex - HEADERS_ABOVE_SHOWN)
    } else {
        moveHeldTo(shown = false, index = listIndex - firstHidden)
    }
}

private fun LazyListScope.sectionRows(
    sections: List<HomeSection>,
    firstIndex: Int,
    state: HomeSectionsEditorState,
    editor: HomeSectionsEditor,
    dragState: DragReorderState
) = itemsIndexed(sections, key = { _, section -> section.key.value }) { offset, section ->
    val index = firstIndex + offset
    SectionRow(
        section = section,
        name = homeSectionName(section, state.layout),
        state = state,
        index = index,
        modifier = rowMotion(dragState, section.key.value),
        editor = editor
    )
}

private fun LazyItemScope.rowMotion(dragState: DragReorderState, key: String): Modifier =
    (if (dragState.draggingKey == key) Modifier else Modifier.animateItem()).dragReorderItem(dragState, key)

@Composable
private fun PartHeader(title: String) =
    GroupHeader(title = title, modifier = Modifier.padding(vertical = Dimens.spacingXs), inset = false)

@Composable
private fun SectionRow(
    section: HomeSection,
    name: String,
    state: HomeSectionsEditorState,
    index: Int,
    modifier: Modifier,
    editor: HomeSectionsEditor
) {
    val isShown = index < state.shown.size
    val isFocused = state.focusedIndex == index
    val isHeld = state.held?.key == section.key
    val onFocus = { if (!state.isHolding) editor.focus(index) }
    Row(
        modifier = modifier.then(rowFrameModifier(focused = isFocused || isHeld, restFill = true, onClick = onFocus)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
    ) {
        val slug = section.platformSlug
        when {
            isHeld -> RowIcon(icon = Icons.Default.DragHandle, focused = true)
            slug != null -> PlatformGlyph(platformSlug = slug, size = Dimens.iconMd)
            else -> RowIcon(icon = section.key.icon, focused = isFocused)
        }
        Text(
            text = name,
            style = LocalArgosyType.current.row,
            color = rowLabelColor(isFocused || isHeld),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        section.key.group?.kindRes?.let { kind ->
            Text(text = stringResource(kind), style = LocalArgosyType.current.fact, color = rowSupportingColor())
        }
        IconActionButton(
            icon = if (isShown) Icons.Default.Remove else Icons.Default.Add,
            contentDescription = stringResource(
                if (isShown) R.string.home_sections_hide_desc else R.string.home_sections_show_desc,
                name
            ),
            onClick = { editor.swapAt(index) }
        )
    }
}

@Composable
private fun homeSectionName(section: HomeSection, layout: HomeLayoutKind): String =
    section.name ?: section.key.labelRes(layout)?.let { stringResource(it) }.orEmpty()
