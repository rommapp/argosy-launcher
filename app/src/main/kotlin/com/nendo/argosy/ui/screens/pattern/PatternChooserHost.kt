package com.nendo.argosy.ui.screens.pattern

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.domain.model.RetroPattern
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.ModalInputEffect
import com.nendo.argosy.ui.navigation.LocalOpenPatternEditor
import com.nendo.argosy.ui.primitives.OptionItem
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import kotlinx.coroutines.CoroutineScope

/**
 * The menu of [chooser], over the page that opened it. [scope] outlives the menu and saves the choice.
 */
@Composable
fun PatternChooserHost(chooser: PatternChooser, scope: CoroutineScope) {
    val state by chooser.state.collectAsState()
    val openEditor by rememberUpdatedState(LocalOpenPatternEditor.current)
    LaunchedEffect(chooser) { chooser.routes.collect { openEditor(it) } }
    val handler = remember(chooser, scope) { PatternChooserInput(chooser, scope) }
    ModalInputEffect(active = state != null, handler = handler, onInputLost = chooser::close)
    val shown = state ?: return
    Modal(
        title = stringResource(R.string.pattern_chooser_title),
        subtitle = shown.target.use.label,
        onDismiss = chooser::close
    ) { Rows(shown) { chooser.choose(scope, it) } }
}

@Composable
private fun ColumnScope.Rows(state: PatternChooserState, onChoose: (Int) -> Unit) {
    val list = rememberLazyListState()
    FocusedScroll(listState = list, focusedIndex = state.focusIndex)
    LazyColumn(state = list, modifier = Modifier.weight(1f, fill = false)) {
        item(key = "new") {
            OptionItem(
                label = stringResource(R.string.pattern_chooser_new),
                icon = Icons.Default.Add,
                isFocused = state.focusIndex == PatternChooserState.NEW,
                onClick = { onChoose(PatternChooserState.NEW) }
            )
        }
        item(key = "default") {
            OptionItem(
                label = stringResource(R.string.pattern_chooser_default),
                icon = Icons.Default.Autorenew,
                isFocused = state.focusIndex == PatternChooserState.DEFAULT,
                isSelected = state.chosenIndex == PatternChooserState.DEFAULT,
                onClick = { onChoose(PatternChooserState.DEFAULT) }
            )
        }
        itemsIndexed(state.patterns, key = { _, pattern -> pattern.id }) { index, pattern ->
            val row = index + PatternChooserState.FIRST_PATTERN
            OptionItem(
                label = patternUsesText(pattern) ?: stringResource(R.string.pattern_chooser_unused),
                leading = { Swatch(pattern, state.target) },
                labelMaxLines = 1,
                isFocused = state.focusIndex == row,
                isSelected = state.chosenIndex == row,
                onClick = { onChoose(row) }
            )
        }
    }
}

@Composable
private fun Swatch(pattern: RetroPattern, target: PatternTarget) {
    val tokens = ComponentDefaults.PatternEditor
    val skin = rememberPatternSkin(pattern, target.platformSlug, target.gameId, LocalArgosyTheme.current.isDark)
    Box(
        Modifier
            .size(tokens.chooserSwatchWidthDp.dp, tokens.chooserSwatchHeightDp.dp)
            .clip(RoundedCornerShape(Dimens.radiusControl))
    ) { PatternSample(skin, coverPath = null) }
}

@Composable
internal fun patternUsesText(pattern: RetroPattern): String? {
    val first = pattern.uses.firstOrNull()?.label ?: return null
    val more = pattern.uses.size - 1
    return if (more > 0) stringResource(R.string.pattern_uses_more, first, more) else first
}

private class PatternChooserInput(private val chooser: PatternChooser, private val scope: CoroutineScope) : InputHandler {
    override fun onUp(): InputResult = moved(-1)

    override fun onDown(): InputResult = moved(1)

    override fun onLeft(): InputResult = InputResult.HANDLED

    override fun onRight(): InputResult = InputResult.HANDLED

    override fun onConfirm(): InputResult {
        chooser.confirmFocused(scope)
        return InputResult.handled(SoundType.SELECT)
    }

    override fun onBack(): InputResult = closed()

    override fun onMenu(): InputResult = closed()

    private fun closed(): InputResult {
        chooser.close()
        return InputResult.handled(SoundType.CLOSE_MODAL)
    }

    private fun moved(delta: Int): InputResult =
        if (chooser.moveFocus(delta)) InputResult.HANDLED else InputResult.handled(SoundType.BOUNDARY)
}
