package com.nendo.argosy.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.ModalInputEffect
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.OverlayTier
import com.nendo.argosy.ui.primitives.RowText
import com.nendo.argosy.ui.primitives.RowValue
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.motionDuration
import com.nendo.argosy.ui.util.clickableNoFocus
import kotlinx.coroutines.delay

/**
 * A settings row whose value is any subset of [options]. A or a tap opens a picker where A toggles
 * the focused option through [onToggle] and B closes it. [pickerRequestToken] opens the picker when
 * it rises, the same contract as [CyclePreference].
 */
@Composable
fun MultiSelectPreference(
    title: String,
    value: String,
    isFocused: Boolean,
    options: List<String>,
    selected: Set<Int>,
    onToggle: (Int) -> Unit,
    emptyText: String,
    pickerRequestToken: Int = 0
) {
    var pickerVisible by remember { mutableStateOf(false) }
    var consumedPickerToken by remember { mutableIntStateOf(pickerRequestToken) }
    LaunchedEffect(pickerRequestToken) {
        if (pickerRequestToken > consumedPickerToken) {
            consumedPickerToken = pickerRequestToken
            pickerVisible = true
        } else if (pickerRequestToken < consumedPickerToken) {
            consumedPickerToken = pickerRequestToken
        }
    }

    ArgosyRow(
        focused = isFocused,
        restFill = true,
        minHeight = Dimens.settingsItemMinHeight,
        onClick = { pickerVisible = true }
    ) {
        RowText(label = title, focused = isFocused, modifier = Modifier.weight(1f))
        RowValue(text = value, focused = isFocused, chosen = true, onOpen = { pickerVisible = true })
    }

    MultiSelectPickerModal(
        title = title,
        options = options,
        selected = selected,
        emptyText = emptyText,
        onToggle = onToggle,
        onDismiss = { pickerVisible = false },
        visible = pickerVisible
    )
}

internal class MultiSelectListInput(
    private val optionCount: () -> Int,
    private val onToggle: (Int) -> Unit,
    private val onDismiss: () -> Unit
) : InputHandler {
    var focusedIndex by mutableIntStateOf(0)
        private set

    fun focusFirst() {
        focusedIndex = 0
    }

    fun tap(index: Int) {
        focusedIndex = index
        onToggle(index)
    }

    override fun onUp(): InputResult = moveFocus(-1)

    override fun onDown(): InputResult = moveFocus(1)

    override fun onConfirm(): InputResult {
        if (optionCount() == 0) return InputResult.handled(SoundType.BOUNDARY)
        onToggle(focusedIndex)
        return InputResult.handled(SoundType.TOGGLE)
    }

    override fun onBack(): InputResult {
        onDismiss()
        return InputResult.handled(SoundType.CLOSE_MODAL)
    }

    override fun onLeft(): InputResult = InputResult.HANDLED
    override fun onRight(): InputResult = InputResult.HANDLED
    override fun onMenu(): InputResult = InputResult.HANDLED
    override fun onSecondaryAction(): InputResult = InputResult.HANDLED
    override fun onContextMenu(): InputResult = InputResult.HANDLED
    override fun onPrevSection(): InputResult = InputResult.HANDLED
    override fun onNextSection(): InputResult = InputResult.HANDLED
    override fun onPrevTrigger(): InputResult = InputResult.HANDLED
    override fun onNextTrigger(): InputResult = InputResult.HANDLED
    override fun onSelect(): InputResult = InputResult.HANDLED
    override fun onLeftStickClick(): InputResult = InputResult.HANDLED
    override fun onRightStickClick(): InputResult = InputResult.HANDLED
    override fun onLongConfirm(): InputResult = InputResult.HANDLED

    private fun moveFocus(delta: Int): InputResult {
        val count = optionCount()
        if (count > 0) focusedIndex = (focusedIndex + delta).mod(count)
        return InputResult.HANDLED
    }
}

@Composable
private fun MultiSelectPickerModal(
    title: String,
    options: List<String>,
    selected: Set<Int>,
    emptyText: String,
    onToggle: (Int) -> Unit,
    onDismiss: () -> Unit,
    visible: Boolean
) {
    var drawn by remember { mutableStateOf(false) }
    val fadeMs = motionDuration(ComponentDefaults.Overlay.fadeMs)
    LaunchedEffect(visible) {
        if (!visible) delay(fadeMs.toLong())
        drawn = visible
    }
    if (!visible && !drawn) return

    val optionCount by rememberUpdatedState(options.size)
    val currentOnToggle by rememberUpdatedState(onToggle)
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val input = remember {
        MultiSelectListInput(
            optionCount = { optionCount },
            onToggle = { currentOnToggle(it) },
            onDismiss = { currentOnDismiss() }
        )
    }
    LaunchedEffect(visible) {
        if (visible) input.focusFirst()
    }
    ModalInputEffect(active = visible, handler = input)

    InFullWindowLayer { layerPadding ->
        Modal(
            title = title,
            visible = visible,
            tier = OverlayTier.List,
            baseWidth = Dimens.modalWidthLg,
            onDismiss = onDismiss,
            contentPadding = layerPadding
        ) {
            if (options.isEmpty()) {
                Text(
                    text = emptyText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = LocalArgosyTheme.current.textSecondary
                )
            } else {
                val listState = rememberLazyListState()
                FocusedScroll(listState = listState, focusedIndex = input.focusedIndex)
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
                ) {
                    itemsIndexed(options, key = { index, _ -> index }) { index, option ->
                        MultiSelectRow(
                            label = option,
                            focused = index == input.focusedIndex,
                            checked = index in selected,
                            onClick = { input.tap(index) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MultiSelectRow(label: String, focused: Boolean, checked: Boolean, onClick: () -> Unit) {
    val theme = LocalArgosyTheme.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.settingsItemMinHeight)
            .argosyFocusIndicators(
                focused = focused,
                indicators = FocusIndicators.ListRow,
                shape = RoundedCornerShape(Dimens.radiusControl)
            )
            .clickableNoFocus(onClick = onClick)
            .padding(horizontal = Dimens.spacingMd),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = theme.textPrimary,
            modifier = Modifier.weight(1f)
        )
        if (checked) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = theme.accentInk,
                modifier = Modifier.size(Dimens.iconSm)
            )
        }
    }
}
