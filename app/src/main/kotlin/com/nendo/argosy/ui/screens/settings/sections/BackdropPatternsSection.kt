package com.nendo.argosy.ui.screens.settings.sections

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.domain.model.PatternUseKind
import com.nendo.argosy.domain.model.RetroPattern
import com.nendo.argosy.ui.components.LocalNavBarOverlayInset
import com.nendo.argosy.ui.components.SwitchPreference
import com.nendo.argosy.ui.primitives.ArgosyConfirmModalHost
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.Icon
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.primitives.rowRestFill
import com.nendo.argosy.ui.screens.pattern.PatternSample
import com.nendo.argosy.ui.screens.pattern.patternUsesText
import com.nendo.argosy.ui.screens.pattern.rememberPatternSkin
import com.nendo.argosy.ui.screens.settings.SettingsViewModel
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.clickableNoFocus

private const val NEW_TILE = "newPattern"
private const val READY_MADE_SWITCH = "readyMade"

@Composable
fun BackdropPatternsSection(viewModel: SettingsViewModel, hasFocus: Boolean) {
    val browser = viewModel.patternBrowser
    val state by browser.state.collectAsState()
    val grid = rememberLazyGridState()
    val tokens = ComponentDefaults.PatternEditor
    LaunchedEffect(state.focusedIndex) { grid.animateScrollToItem(state.focusedIndex) }
    BoxWithConstraints(Modifier.fillMaxSize().padding(Dimens.spacingMd)) {
        val columns = (maxWidth / tokens.listTileMinWidthDp.dp).toInt().coerceAtLeast(1)
        LaunchedEffect(columns) { browser.setColumns(columns) }
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = grid,
            contentPadding = PaddingValues(
                bottom = LocalNavBarOverlayInset.current + ComponentDefaults.SettingsFrame.contentBottomDp.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
        ) {
            item(key = NEW_TILE) {
                NewTile(
                    focused = hasFocus && state.focusedIndex == 0,
                    onClick = {
                        browser.focus(0)
                        browser.openFocused()
                    }
                )
            }
            items(state.patterns, key = { it.id }) { pattern ->
                val index = state.patterns.indexOf(pattern) + 1
                PatternTile(
                    pattern = pattern,
                    focused = hasFocus && state.focusedIndex == index,
                    onClick = {
                        browser.focus(index)
                        browser.openFocused()
                    }
                )
            }
            item(key = READY_MADE_SWITCH, span = { GridItemSpan(maxLineSpan) }) {
                ReadyMadeSwitch(
                    isOn = state.usesReadyMade,
                    focused = hasFocus && state.focusedIndex == state.switchIndex,
                    onToggle = {
                        browser.focus(state.switchIndex)
                        viewModel.setUsesReadyMadePatterns(it)
                    }
                )
            }
            itemsIndexed(state.shownReadyMade, key = { _, pattern -> "$READY_MADE_SWITCH:${pattern.id}" }) { place, pattern ->
                val index = state.switchIndex + 1 + place
                PatternTile(
                    pattern = pattern.asDrawn,
                    focused = hasFocus && state.focusedIndex == index,
                    onClick = {
                        browser.focus(index)
                        browser.openFocused()
                    },
                    showsKind = false
                )
            }
        }
    }
    ArgosyConfirmModalHost(
        visible = state.deleting != null,
        title = stringResource(R.string.pattern_delete_title),
        message = stringResource(R.string.pattern_delete_message),
        confirmLabel = stringResource(R.string.pattern_delete_confirm),
        destructive = true,
        onConfirm = viewModel::deletePattern,
        onDismiss = browser::keep
    )
}

@Composable
private fun ReadyMadeSwitch(isOn: Boolean, focused: Boolean, onToggle: (Boolean) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        GroupHeader(
            title = stringResource(R.string.pattern_ready_made_header),
            modifier = Modifier.padding(vertical = Dimens.spacingXs)
        )
        SwitchPreference(
            title = stringResource(R.string.pattern_ready_made_title),
            subtitle = stringResource(R.string.pattern_ready_made_subtitle),
            isEnabled = isOn,
            isFocused = focused,
            onToggle = onToggle
        )
    }
}

@Composable
private fun tileModifier(focused: Boolean, onClick: () -> Unit): Modifier {
    val shape = RoundedCornerShape(Dimens.radiusControl)
    return Modifier
        .fillMaxWidth()
        .height(ComponentDefaults.PatternEditor.listTileHeightDp.dp)
        .argosyFocusIndicators(focused = focused, indicators = FocusIndicators.Ring, shape = shape)
        .clip(shape)
        .background(rowRestFill(), shape)
        .clickableNoFocus(onClick = onClick)
}

@Composable
private fun NewTile(focused: Boolean, onClick: () -> Unit) {
    val theme = LocalArgosyTheme.current
    Column(
        modifier = tileModifier(focused, onClick),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Default.Add,
            contentDescription = null,
            tint = theme.textPrimary,
            modifier = Modifier.size(Dimens.iconLg)
        )
        Text(
            text = stringResource(R.string.pattern_list_new),
            style = LocalArgosyType.current.row,
            color = theme.textPrimary,
            maxLines = 1
        )
    }
}

@Composable
private fun PatternTile(pattern: RetroPattern, focused: Boolean, onClick: () -> Unit, showsKind: Boolean = true) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val use = pattern.uses.firstOrNull()
    val skin = rememberPatternSkin(
        pattern = pattern,
        platformSlug = use?.key?.takeIf { use.kind == PatternUseKind.PLATFORM },
        gameId = use?.key?.takeIf { use.kind == PatternUseKind.GAME }?.toLongOrNull(),
        isDark = theme.isDark
    )
    Column(tileModifier(focused, onClick)) {
        Box(Modifier.fillMaxWidth().weight(1f)) { PatternSample(skin, coverPath = null, Modifier.fillMaxSize()) }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.spacingSm, vertical = Dimens.spacingXs),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = patternUsesText(pattern) ?: stringResource(R.string.pattern_list_unused),
                style = type.body,
                color = if (use != null) theme.textPrimary else theme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (use != null && showsKind) {
                Text(text = stringResource(use.kind.labelRes), style = type.caption, color = theme.accentInk, maxLines = 1)
            }
        }
    }
}

private val PatternUseKind.labelRes: Int
    @StringRes get() = when (this) {
        PatternUseKind.GAME -> R.string.pattern_list_kind_game
        PatternUseKind.NAME -> R.string.pattern_list_kind_name
        PatternUseKind.SERIES -> R.string.pattern_list_kind_series
        PatternUseKind.PLATFORM -> R.string.pattern_list_kind_platform
    }
