package com.nendo.argosy.ui.screens.settings.sections

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.style.TextAlign
import com.nendo.argosy.libretro.shader.ShaderPreviewState
import com.nendo.argosy.ui.primitives.BusyIndicator
import kotlinx.coroutines.delay
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.libretro.shader.ShaderChainManager
import com.nendo.argosy.libretro.shader.ShaderSource
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.ui.components.HintClusterRow
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.NavBarClearanceSpacer
import com.nendo.argosy.ui.components.TextEntryModal
import com.nendo.argosy.ui.components.animateScrollToItemCentered
import com.nendo.argosy.ui.filebrowser.FileBrowserMode
import com.nendo.argosy.ui.filebrowser.FileBrowserScreen
import com.nendo.argosy.ui.filebrowser.FileFilter
import com.nendo.argosy.ui.primitives.ArgosyConfirmModal
import com.nendo.argosy.ui.primitives.ArgosyRow
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.OptionItem
import com.nendo.argosy.ui.primitives.Overlay
import com.nendo.argosy.ui.primitives.OverlayTier
import com.nendo.argosy.ui.primitives.StepperControl
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.primitives.rowLabelColor
import com.nendo.argosy.ui.screens.settings.ShaderParamDef
import com.nendo.argosy.ui.screens.settings.ShaderPickerRow
import com.nendo.argosy.ui.screens.settings.ShaderRemoteStatus
import com.nendo.argosy.ui.screens.settings.ShaderStackState
import com.nendo.argosy.ui.screens.settings.ShaderTabOption
import com.nendo.argosy.ui.screens.settings.components.LocalSettingsTouchFocus
import com.nendo.argosy.ui.screens.settings.components.ShaderCatalogue
import com.nendo.argosy.ui.screens.settings.components.ShaderCatalogueStatus
import com.nendo.argosy.ui.screens.settings.isAddTabFocused
import com.nendo.argosy.ui.screens.settings.isOptionsOpen
import com.nendo.argosy.ui.screens.settings.shaderTabOptionEnabled
import com.nendo.argosy.ui.screens.settings.tabFocusIndex
import com.nendo.argosy.ui.screens.settings.valuesFocused
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.LocalUiScale
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.ui.util.scrollEdgeFade

/**
 * The custom shader manager: the chain as a tab row, the live preview and the selected shader's
 * values, with the catalogue in the values column behind the Add Shader tab. [onBack] leaves the
 * screen from the tab row. [scopeLabel] names what the chain applies to, when the host knows.
 */
@Composable
fun ShaderStackSection(
    manager: ShaderChainManager,
    onBack: () -> Unit,
    scopeLabel: String? = null
) {
    val stack = manager.shaderStack
    val tokens = ComponentDefaults.ShaderChain
    val wide = LocalUiScale.current.aspectRatioClass.isWide
    val inset = if (wide) tokens.insetHorizontalDp.dp else tokens.insetHorizontalNarrowDp.dp
    val columnFocused = stack.valuesFocused || stack.showShaderPicker
    val tabsFocused = !columnFocused && !stack.isOptionsOpen

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = inset,
                    end = inset,
                    top = if (wide) tokens.insetTopDp.dp else tokens.insetTopNarrowDp.dp
                ),
            verticalArrangement = Arrangement.spacedBy(if (wide) tokens.gapDp.dp else tokens.gapNarrowDp.dp)
        ) {
            ShaderChainHeader(
                scopeLabel = scopeLabel,
                onBack = { if (!manager.back()) onBack() }
            )
            ShaderTabRow(
                stack = stack,
                tabsFocused = tabsFocused,
                gap = if (wide) tokens.tabGapDp.dp else tokens.tabGapNarrowDp.dp,
                onTabTap = { index ->
                    if (tabsFocused && index == stack.tabFocusIndex) {
                        manager.enterFocusedTab()
                    } else {
                        manager.focusTab(index)
                        manager.leaveValues()
                    }
                },
                onTabLongPress = { index ->
                    manager.focusTab(index)
                    manager.leaveValues()
                    manager.openTabOptions()
                }
            )
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (wide) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(tokens.bodyGapDp.dp)
                    ) {
                        ShaderPreviewPanel(
                            previewBitmap = manager.previewBitmap,
                            previewState = manager.previewState,
                            downloading = stack.downloadingShaderId != null,
                            modifier = Modifier.weight(tokens.previewWidthRatio).fillMaxHeight()
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f - tokens.previewWidthRatio)
                                .fillMaxHeight()
                                .alpha(if (columnFocused) 1f else tokens.paneRestAlpha)
                                .background(
                                    LocalArgosyTheme.current.textPrimary.copy(alpha = tokens.paneFillAlpha),
                                    RoundedCornerShape(Dimens.radiusContainer)
                                )
                                .padding(tokens.panePaddingDp.dp)
                        ) {
                            ShaderColumn(manager = manager, stack = stack)
                        }
                    }
                } else {
                    ShaderPreviewPanel(
                        previewBitmap = manager.previewBitmap,
                        previewState = manager.previewState,
                        downloading = stack.downloadingShaderId != null,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            ShaderChainHints(manager = manager, stack = stack)
            NavBarClearanceSpacer()
        }

        if (!wide) {
            Overlay(
                onDismiss = { manager.back() },
                visible = columnFocused,
                tier = OverlayTier.Drawer,
                maxWidth = tokens.drawerWidthDp.dp,
                fillHeight = true,
                dim = false
            ) {
                Box(modifier = Modifier.fillMaxSize().padding(tokens.panePaddingDp.dp)) {
                    ShaderColumn(manager = manager, stack = stack)
                }
            }
        }

        ShaderTabOptionsMenu(manager = manager, stack = stack)
        ShaderSourceOverlays(manager = manager, shaderStack = stack)
    }
}

@Composable
private fun ShaderChainHeader(scopeLabel: String?, onBack: () -> Unit) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(ComponentDefaults.ShaderChain.headerHeightDp.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.settings_shell_shaderstack_back_desc),
            tint = theme.textSecondary,
            modifier = Modifier
                .clip(RoundedCornerShape(Dimens.radiusSmall))
                .clickableNoFocus(onClick = onBack)
                .size(Dimens.iconMd)
        )
        Text(
            text = stringResource(R.string.settings_shell_shaderstack_title),
            style = type.screenTitle,
            color = theme.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (scopeLabel != null) {
            Text(
                text = scopeLabel,
                style = type.body.copy(fontWeight = FontWeight.SemiBold),
                color = theme.textSecondary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ShaderTabRow(
    stack: ShaderStackState,
    tabsFocused: Boolean,
    gap: Dp,
    onTabTap: (Int) -> Unit,
    onTabLongPress: (Int) -> Unit
) {
    val tokens = ComponentDefaults.ShaderChain
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val entries = stack.entries
    val focusIndex = stack.tabFocusIndex
    val listState = rememberLazyListState()
    val reduced = reducedMotion()
    LaunchedEffect(focusIndex, entries.size) {
        listState.animateScrollToItemCentered(focusIndex, reduced)
    }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(tokens.tabHeightDp.dp)
    ) {
        val count = entries.size + 1
        val tabWidth = if (entries.isEmpty()) {
            tokens.emptyTabWidthDp.dp.coerceAtMost(maxWidth)
        } else {
            ((maxWidth - gap * (count - 1)) / count).coerceAtLeast(tokens.tabMinWidthDp.dp)
        }
        LazyRow(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .scrollEdgeFade(listState, orientation = Orientation.Horizontal),
            horizontalArrangement = Arrangement.spacedBy(gap)
        ) {
            itemsIndexed(entries, key = { index, entry -> "$index:${entry.shaderId}" }) { index, entry ->
                val held = index == focusIndex
                val focused = tabsFocused && held
                ShaderTab(
                    width = tabWidth,
                    focused = focused,
                    current = held,
                    onClick = { onTabTap(index) },
                    onLongClick = { onTabLongPress(index) }
                ) {
                    Text(
                        text = (index + 1).toString(),
                        style = type.fact,
                        color = if (focused) theme.accentInk else theme.textSecondary,
                        maxLines = 1
                    )
                    Text(
                        text = entry.displayName,
                        style = type.body.copy(fontWeight = if (held) FontWeight.Bold else FontWeight.SemiBold),
                        color = if (held) theme.textPrimary else theme.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            }
            item(key = "add-shader") {
                val held = focusIndex == entries.size
                val focused = tabsFocused && held
                ShaderTab(
                    width = tabWidth,
                    focused = focused,
                    current = held,
                    onClick = { onTabTap(entries.size) },
                    onLongClick = null
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        tint = if (focused) theme.accentInk else theme.textSecondary,
                        modifier = Modifier.size(Dimens.iconSm)
                    )
                    Text(
                        text = stringResource(R.string.settings_shell_shaderstack_add_tab),
                        style = type.body.copy(fontWeight = if (held) FontWeight.Bold else FontWeight.SemiBold),
                        color = if (held) theme.textPrimary else theme.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            }
        }
    }
}

@Composable
private fun ShaderTab(
    width: Dp,
    focused: Boolean,
    current: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit
) {
    val shape = RoundedCornerShape(Dimens.radiusControl)
    val restFill = LocalArgosyTheme.current.textPrimary.copy(alpha = ComponentDefaults.RowFrame.restFillAlpha)
    Row(
        modifier = Modifier
            .width(width)
            .fillMaxHeight()
            .then(if (current && !focused) Modifier.background(restFill, shape) else Modifier)
            .argosyFocusIndicators(focused = focused, indicators = FocusIndicators.TabRow, shape = shape)
            .clip(shape)
            .then(
                if (onLongClick != null) {
                    Modifier.clickableNoFocus(onClick = onClick, onLongClick = onLongClick)
                } else {
                    Modifier.clickableNoFocus(onClick = onClick)
                }
            )
            .padding(horizontal = Dimens.spacingSm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(
            ComponentDefaults.ShaderChain.tabLabelGapDp.dp,
            Alignment.CenterHorizontally
        ),
        content = content
    )
}

@Composable
private fun ShaderColumn(manager: ShaderChainManager, stack: ShaderStackState) {
    val rowRadius = (Dimens.radiusContainer - ComponentDefaults.ShaderChain.panePaddingDp.dp).coerceAtLeast(0.dp)
    when {
        stack.entries.isEmpty() && !stack.showShaderPicker ->
            ShaderColumnMessage(stringResource(R.string.settings_shell_shaderstack_empty))
        stack.isAddTabFocused -> {
            val rows = remember(
                stack.pickerRevision,
                stack.remotePresets,
                stack.shaderPickerCategory,
                stack.shaderSources,
                stack.sourceStatuses
            ) {
                manager.pickerRows()
            }
            val installedIds = remember(stack.pickerRevision, stack.downloadingShaderId) {
                manager.pickerInstalledIds()
            }
            ShaderCatalogue(
                rows = rows,
                openCategory = stack.shaderPickerCategory,
                focusIndex = if (stack.showShaderPicker) stack.shaderPickerFocusIndex else -1,
                status = ShaderCatalogueStatus(
                    installedIds = installedIds,
                    downloadingShaderId = stack.downloadingShaderId,
                    failedShaderId = stack.failedShaderId,
                    libraryStatus = stack.sourceStatuses[ShaderSource.LIBRETRO.key] ?: ShaderRemoteStatus.IDLE,
                    importing = stack.importing,
                    importError = stack.importError
                ),
                rowRadius = rowRadius,
                onItemTap = { index ->
                    if (stack.showShaderPicker) {
                        manager.tapShaderPickerItem(index)
                    } else {
                        manager.showShaderPicker()
                        manager.setShaderPickerFocusIndex(index)
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
        stack.selectedShaderParams.isEmpty() ->
            ShaderColumnMessage(stringResource(R.string.settings_shell_shaderstack_no_params))
        else -> ShaderValues(manager = manager, stack = stack, rowRadius = rowRadius)
    }
}

@Composable
private fun ShaderValues(manager: ShaderChainManager, stack: ShaderStackState, rowRadius: Dp) {
    val listState = rememberLazyListState()
    FocusedScroll(
        listState = listState,
        focusedIndex = stack.paramFocusIndex,
        isTouchMode = LocalSettingsTouchFocus.current.isTouchMode
    )
    val entry = stack.selectedEntry
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .scrollEdgeFade(listState)
    ) {
        itemsIndexed(stack.selectedShaderParams, key = { _, param -> param.name }) { index, param ->
            ShaderValueRow(
                param = param,
                currentValue = entry?.params?.get(param.name)?.toFloatOrNull() ?: param.initial,
                focused = stack.valuesFocused && stack.paramFocusIndex == index,
                radius = rowRadius,
                onClick = { manager.focusShaderParam(index) },
                onAdjust = { delta ->
                    manager.focusShaderParam(index)
                    manager.adjustShaderParam(delta)
                }
            )
        }
    }
}

@Composable
private fun ShaderValueRow(
    param: ShaderParamDef,
    currentValue: Float,
    focused: Boolean,
    radius: Dp,
    onClick: () -> Unit,
    onAdjust: (Int) -> Unit
) {
    val isSectionLabel = param.min == param.max
    ArgosyRow(
        focused = focused,
        radius = radius,
        minHeight = ComponentDefaults.ShaderChain.rowHeightDp.dp,
        onClick = onClick
    ) {
        Text(
            text = formatParamDescription(param.description, isSectionLabel),
            style = if (isSectionLabel) LocalArgosyType.current.groupHeader else LocalArgosyType.current.body,
            color = if (isSectionLabel) LocalArgosyTheme.current.textSecondary else rowLabelColor(focused),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (!isSectionLabel) {
            StepperControl(
                display = formatParamValue(currentValue, param.step),
                focused = focused,
                onDecrement = { onAdjust(-1) },
                onIncrement = { onAdjust(1) },
                numericValue = if (param.step > 0f) kotlin.math.round(currentValue / param.step).toInt() else null
            )
        }
    }
}

@Composable
private fun ShaderColumnMessage(text: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = text,
            style = LocalArgosyType.current.body,
            color = LocalArgosyTheme.current.textSecondary
        )
    }
}

@Composable
private fun ShaderChainHints(manager: ShaderChainManager, stack: ShaderStackState) {
    val resetLabel = stringResource(R.string.settings_shell_shaderstack_hint_reset)
    val removeSourceLabel = stringResource(R.string.settings_shader_picker_hint_remove_source)
    val sourceFocused = stack.showShaderPicker && stack.sourceEntry == null && stack.sourceRemoval == null &&
        remember(stack.shaderPickerFocusIndex, stack.shaderPickerCategory, stack.shaderSources, stack.pickerRevision) {
            (manager.pickerRows().getOrNull(stack.shaderPickerFocusIndex) as? ShaderPickerRow.Category)
                ?.category?.isUserSource == true
        }
    val hints = remember(stack.valuesFocused, sourceFocused, resetLabel, removeSourceLabel) {
        buildList {
            if (stack.valuesFocused) add(InputButton.Y to resetLabel)
            if (sourceFocused) add(InputButton.X to removeSourceLabel)
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(ComponentDefaults.ShaderChain.footerHeightDp.dp),
        contentAlignment = Alignment.CenterEnd
    ) {
        if (hints.isNotEmpty()) {
            HintClusterRow(
                hints = hints,
                onHintClick = { button ->
                    when (button) {
                        InputButton.Y -> manager.resetShaderParam()
                        InputButton.X -> manager.requestRemoveFocusedSource()
                        else -> Unit
                    }
                }
            )
        }
    }
}

@Composable
private fun ShaderTabOptionsMenu(manager: ShaderChainManager, stack: ShaderStackState) {
    Overlay(
        onDismiss = { manager.closeTabOptions() },
        visible = stack.isOptionsOpen,
        tier = OverlayTier.List,
        maxWidth = ComponentDefaults.ShaderChain.optionsWidthDp.dp
    ) {
        val entry = stack.selectedEntry ?: return@Overlay
        val theme = LocalArgosyTheme.current
        val type = LocalArgosyType.current
        Column(modifier = Modifier.padding(Dimens.spacingSm)) {
            Row(
                modifier = Modifier.padding(horizontal = Dimens.spacingSm, vertical = Dimens.spacingSm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ComponentDefaults.ShaderChain.tabLabelGapDp.dp)
            ) {
                Text(
                    text = (stack.selectedIndex + 1).toString(),
                    style = type.fact,
                    color = theme.textSecondary,
                    maxLines = 1
                )
                Text(
                    text = entry.displayName,
                    style = type.row.copy(fontWeight = FontWeight.Bold),
                    color = theme.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            ShaderTabOption.entries.forEachIndexed { index, option ->
                OptionItem(
                    label = stringResource(option.labelRes),
                    icon = option.icon,
                    isFocused = index == stack.optionsFocusIndex,
                    isDangerous = option == ShaderTabOption.REMOVE,
                    isEnabled = shaderTabOptionEnabled(option, stack.selectedIndex, stack.entries.size),
                    onClick = { manager.runTabOption(option) }
                )
            }
        }
    }
}

private val ShaderTabOption.labelRes: Int
    get() = when (this) {
        ShaderTabOption.MOVE_LEFT -> R.string.settings_shell_shaderstack_option_move_left
        ShaderTabOption.MOVE_RIGHT -> R.string.settings_shell_shaderstack_option_move_right
        ShaderTabOption.REMOVE -> R.string.settings_shell_shaderstack_option_remove
    }

private val ShaderTabOption.icon: ImageVector
    get() = when (this) {
        ShaderTabOption.MOVE_LEFT -> Icons.AutoMirrored.Filled.ArrowBack
        ShaderTabOption.MOVE_RIGHT -> Icons.AutoMirrored.Filled.ArrowForward
        ShaderTabOption.REMOVE -> Icons.Default.DeleteOutline
    }

@Composable
private fun ShaderSourceOverlays(
    manager: ShaderChainManager,
    shaderStack: ShaderStackState
) {
    shaderStack.sourceEntry?.let { entry ->
        TextEntryModal(
            title = stringResource(R.string.settings_shader_source_entry_title),
            label = stringResource(R.string.settings_shader_source_entry_field),
            confirmLabel = stringResource(R.string.settings_shader_source_entry_add),
            cancelLabel = stringResource(R.string.settings_shader_source_entry_cancel),
            text = entry.draft,
            onTextChange = { manager.updateSourceDraft(it) },
            onDismiss = { manager.closeSourceEntry() },
            onSubmit = { manager.submitSourceEntry() },
            focus = entry.focus,
            placeholder = stringResource(R.string.settings_shader_source_entry_placeholder),
            message = stringResource(R.string.settings_shader_source_entry_message),
            errorMessage = entry.errorRes?.let { stringResource(it) },
            keyboardType = KeyboardType.Uri
        )
    }

    shaderStack.sourceRemoval?.let { removal ->
        ArgosyConfirmModal(
            title = stringResource(R.string.settings_shader_source_remove_title, removal.label),
            message = stringResource(R.string.settings_shader_source_remove_message),
            confirmLabel = stringResource(R.string.settings_shader_source_remove_confirm),
            onConfirm = { manager.removeSource(removal.sourceKey) },
            onDismiss = { manager.cancelSourceRemoval() },
            focusedIndex = removal.focusIndex,
            destructive = true
        )
    }

    if (shaderStack.showImportBrowser) {
        FileBrowserScreen(
            mode = FileBrowserMode.FILE_SELECTION,
            title = stringResource(R.string.settings_shader_import_browser_title),
            fileFilter = FileFilter.SHADER_IMPORT,
            onPathSelected = { path -> manager.importShaderFile(path) },
            onDismiss = { manager.dismissImportBrowser() }
        )
    }
}

private val BRACKET_LABEL = Regex("""^\s*\[?\s*(.+?)\s*]?\s*$""")

private fun formatParamDescription(description: String, isSectionLabel: Boolean): String {
    if (!isSectionLabel) return description
    val inner = BRACKET_LABEL.find(description.trim())?.groupValues?.get(1)?.trim() ?: description.trim()
    return inner.ifEmpty { description }
}

private fun formatParamValue(value: Float, step: Float): String {
    return if (step >= 1f && value == value.toLong().toFloat()) {
        value.toLong().toString()
    } else {
        val decimals = step.toString().substringAfter('.', "").trimEnd('0').length
            .coerceIn(1, 3)
        String.format("%.${decimals}f", value)
    }
}

@Composable
private fun ShaderPreviewPanel(
    previewBitmap: ImageBitmap?,
    previewState: ShaderPreviewState,
    downloading: Boolean,
    modifier: Modifier = Modifier
) {
    val theme = LocalArgosyTheme.current
    val shape = RoundedCornerShape(Dimens.radiusContainer)
    val working = downloading || previewState == ShaderPreviewState.RENDERING
    var showBusy by remember { mutableStateOf(false) }
    LaunchedEffect(working) {
        if (working) {
            delay(ComponentDefaults.ShaderChain.previewBusyDelayMs.toLong())
            showBusy = true
        } else {
            showBusy = false
        }
    }
    val shown = previewBitmap?.takeIf { it.height > 0 && previewState != ShaderPreviewState.FAILED }
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (shown != null) {
            Image(
                bitmap = shown,
                contentDescription = stringResource(R.string.settings_shell_shaderstack_preview_desc),
                modifier = Modifier
                    .aspectRatio(shown.width.toFloat() / shown.height, matchHeightConstraintsFirst = true)
                    .clip(shape)
                    .alpha(if (showBusy) ComponentDefaults.ShaderChain.previewBusyAlpha else 1f),
                contentScale = ContentScale.Fit
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(theme.textPrimary.copy(alpha = ComponentDefaults.ShaderChain.paneFillAlpha), shape)
            )
        }
        when {
            showBusy -> BusyIndicator(modifier = Modifier.size(Dimens.iconLg))
            shown != null -> Unit
            previewState == ShaderPreviewState.FAILED -> Text(
                text = stringResource(R.string.settings_shell_shaderstack_preview_failed),
                style = LocalArgosyType.current.body,
                color = theme.statusCritical,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(Dimens.spacingLg)
            )
            previewState == ShaderPreviewState.NO_SOURCE -> Text(
                text = stringResource(R.string.settings_shell_shaderstack_no_preview),
                style = LocalArgosyType.current.body,
                color = theme.textSecondary
            )
            else -> BusyIndicator(modifier = Modifier.size(Dimens.iconLg))
        }
    }
}

internal fun shaderStackMaxFocusIndex(state: ShaderStackState): Int =
    (state.selectedShaderParams.size - 1).coerceAtLeast(0)
