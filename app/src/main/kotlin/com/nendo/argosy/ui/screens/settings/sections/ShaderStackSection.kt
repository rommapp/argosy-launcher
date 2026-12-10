package com.nendo.argosy.ui.screens.settings.sections

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.input.KeyboardType
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.FocusedScroll
import com.nendo.argosy.libretro.shader.ShaderChainManager
import com.nendo.argosy.libretro.shader.ShaderSource
import com.nendo.argosy.ui.components.TextEntryModal
import com.nendo.argosy.ui.filebrowser.FileBrowserMode
import com.nendo.argosy.ui.filebrowser.FileBrowserScreen
import com.nendo.argosy.ui.filebrowser.FileFilter
import com.nendo.argosy.ui.primitives.ArgosyConfirmModal
import com.nendo.argosy.ui.screens.settings.ShaderRemoteStatus
import com.nendo.argosy.ui.screens.settings.ShaderParamDef
import com.nendo.argosy.ui.screens.settings.ShaderStackEntry
import com.nendo.argosy.ui.screens.settings.ShaderStackState
import com.nendo.argosy.ui.screens.settings.components.LocalSettingsTouchFocus
import com.nendo.argosy.ui.screens.settings.components.ShaderPickerModal
import com.nendo.argosy.ui.primitives.StepperControl
import com.nendo.argosy.ui.primitives.currentTabUnderline
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalUiScale
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.modalScrim
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.clickableNoFocus

@Composable
fun ShaderStackSection(
    manager: ShaderChainManager
) {
    val listState = rememberLazyListState()
    val shaderStack = manager.shaderStack
    val entries = shaderStack.entries
    val params = shaderStack.selectedShaderParams
    val previewBitmap = manager.previewBitmap

    FocusedScroll(
        listState = listState,
        focusedIndex = shaderStack.paramFocusIndex,
        isTouchMode = LocalSettingsTouchFocus.current.isTouchMode
    )

    val pickerBlur = if (shaderStack.showShaderPicker && !reducedMotion()) Motion.blurRadiusModal else 0.dp

    val sideBySide = LocalUiScale.current.aspectRatioClass.isWide
    val paramsPane: @Composable (Modifier) -> Unit = { paneModifier ->
            Column(modifier = paneModifier) {
                if (entries.isEmpty()) {
                    ShaderStackEmptyState()
                } else {
                    ShaderTabBar(
                        entries = entries,
                        selectedIndex = shaderStack.selectedIndex,
                        heldIndex = shaderStack.reorder?.heldIndex,
                        onTabTap = { index ->
                            if (shaderStack.isReordering) {
                                manager.moveHeldShaderTo(index)
                            } else {
                                manager.selectShaderInStack(index)
                            }
                        },
                        onTabLongPress = { index ->
                            if (!shaderStack.isReordering) {
                                manager.selectShaderInStack(index)
                                manager.liftShader()
                            }
                        }
                    )

                    Spacer(modifier = Modifier.height(Dimens.spacingSm))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(Dimens.spacingSm))

                    if (params.isEmpty()) {
                        ShaderNoParamsState(entries[shaderStack.selectedIndex].displayName)
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
                        ) {
                            itemsIndexed(
                                params,
                                key = { _, param -> param.name }
                            ) { index, paramDef ->
                                val entry = shaderStack.selectedEntry
                                val currentValue = entry?.params?.get(paramDef.name)
                                    ?.toFloatOrNull() ?: paramDef.initial
                                ShaderParamItem(
                                    paramDef = paramDef,
                                    currentValue = currentValue,
                                    isFocused = shaderStack.paramFocusIndex == index,
                                    onClick = { manager.moveShaderParamFocus(index - shaderStack.paramFocusIndex) },
                                    onAdjust = { delta ->
                                        if (shaderStack.paramFocusIndex == index) manager.adjustShaderParam(delta)
                                        else manager.moveShaderParamFocus(index - shaderStack.paramFocusIndex)
                                    }
                                )
                            }
                        }
                    }
                }
            }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        val chromeModifier = Modifier
            .fillMaxSize()
            .blur(pickerBlur)
            .modalScrim(shaderStack.showShaderPicker)
            .padding(Dimens.spacingMd)
        if (sideBySide) {
            Row(modifier = chromeModifier, horizontalArrangement = Arrangement.spacedBy(Dimens.spacingLg)) {
                paramsPane(Modifier.weight(0.4f).fillMaxHeight())
                ShaderPreviewPanel(previewBitmap = previewBitmap, modifier = Modifier.weight(0.6f).fillMaxHeight())
            }
        } else {
            Column(modifier = chromeModifier, verticalArrangement = Arrangement.spacedBy(Dimens.spacingLg)) {
                ShaderPreviewPanel(previewBitmap = previewBitmap, modifier = Modifier.weight(0.4f).fillMaxWidth())
                paramsPane(Modifier.weight(0.6f).fillMaxWidth())
            }
        }

        AnimatedVisibility(
            visible = shaderStack.showShaderPicker,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            val rows = remember(
                shaderStack.pickerRevision,
                shaderStack.remotePresets,
                shaderStack.shaderPickerCategory,
                shaderStack.shaderSources,
                shaderStack.sourceStatuses
            ) {
                manager.pickerRows()
            }
            val installedIds = remember(shaderStack.pickerRevision, shaderStack.downloadingShaderId) {
                manager.pickerInstalledIds()
            }
            ShaderPickerModal(
                rows = rows,
                openCategory = shaderStack.shaderPickerCategory,
                focusIndex = shaderStack.shaderPickerFocusIndex,
                installedIds = installedIds,
                downloadingShaderId = shaderStack.downloadingShaderId,
                failedShaderId = shaderStack.failedShaderId,
                libraryStatus = shaderStack.sourceStatuses[ShaderSource.LIBRETRO.key] ?: ShaderRemoteStatus.IDLE,
                importing = shaderStack.importing,
                importError = shaderStack.importError,
                onConfirm = { manager.confirmShaderPickerSelection() },
                onBack = { manager.navigateBackInShaderPicker() },
                onDismiss = { manager.dismissShaderPicker() },
                onRemoveSource = { manager.requestRemoveFocusedSource() },
                onItemTap = { index -> manager.tapShaderPickerItem(index) }
            )
        }

        ShaderSourceOverlays(manager = manager, shaderStack = shaderStack)
    }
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

@Composable
private fun ShaderTabBar(
    entries: List<ShaderStackEntry>,
    selectedIndex: Int,
    heldIndex: Int?,
    onTabTap: (Int) -> Unit,
    onTabLongPress: (Int) -> Unit
) {
    val scrollState = rememberScrollState()
    val tabWidths = remember { mutableMapOf<Int, Int>() }
    val spacingPx = with(androidx.compose.ui.platform.LocalDensity.current) { Dimens.spacingXs.roundToPx() }

    LaunchedEffect(selectedIndex, tabWidths.size) {
        if (tabWidths.size < entries.size) return@LaunchedEffect
        var targetScroll = 0
        for (i in 0 until selectedIndex) {
            targetScroll += (tabWidths[i] ?: 0) + spacingPx
        }
        val selectedWidth = tabWidths[selectedIndex] ?: 0
        val viewportWidth = scrollState.viewportSize
        val centeredScroll = (targetScroll + selectedWidth / 2 - viewportWidth / 2)
            .coerceIn(0, scrollState.maxValue)
        scrollState.animateScrollTo(centeredScroll)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
    ) {
        entries.forEachIndexed { index, entry ->
            val isSelected = index == selectedIndex
            val isHeld = index == heldIndex
            val focusAccent = LocalArgosyTheme.current.accent
            val bgColor = if (isHeld) {
                focusAccent.copy(alpha = 0.3f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            }
            val textColor = if (isSelected) LocalArgosyTheme.current.accentInk else MaterialTheme.colorScheme.onSurfaceVariant

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(Dimens.radiusControl))
                    .background(bgColor)
                    .currentTabUnderline(
                        visible = isSelected && !isHeld,
                        color = focusAccent,
                        thickness = Dimens.borderThick,
                        inset = Dimens.spacingMd
                    )
                    .then(
                        if (isHeld) {
                            Modifier.border(
                                width = Dimens.borderThin,
                                color = focusAccent,
                                shape = RoundedCornerShape(Dimens.radiusControl)
                            )
                        } else {
                            Modifier
                        }
                    )
                    .clickableNoFocus(
                        onClick = { onTabTap(index) },
                        onLongClick = { onTabLongPress(index) }
                    )
                    .padding(horizontal = Dimens.spacingMd, vertical = Dimens.spacingSm)
                    .onSizeChanged { size -> tabWidths[index] = size.width }
            ) {
                Text(
                    text = stringResource(
                        R.string.settings_shell_shaderstack_tab_label,
                        index + 1,
                        entry.displayName
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = textColor,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun ShaderParamItem(
    paramDef: ShaderParamDef,
    currentValue: Float,
    isFocused: Boolean,
    onClick: () -> Unit,
    onAdjust: (Int) -> Unit
) {
    val bgColor = if (isFocused) {
        LocalArgosyTheme.current.accent.copy(alpha = 0.15f)
            .compositeOver(MaterialTheme.colorScheme.surface)
    } else {
        MaterialTheme.colorScheme.surface
    }
    val textColor = if (isFocused) {
        LocalArgosyTheme.current.focusLabel
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    val displayValue = formatParamValue(currentValue, paramDef.step)
    val isSectionLabel = paramDef.min == paramDef.max
    val displayName = formatParamDescription(paramDef.description, isSectionLabel)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Dimens.radiusControl))
            .background(bgColor)
            .clickableNoFocus(onClick = onClick)
            .padding(Dimens.spacingMd),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = displayName,
            style = if (isSectionLabel) MaterialTheme.typography.labelMedium
                    else MaterialTheme.typography.titleMedium,
            color = if (isSectionLabel) LocalArgosyTheme.current.accentInk else textColor,
            modifier = Modifier.weight(1f)
        )
        if (!isSectionLabel) {
            StepperControl(
                display = displayValue,
                focused = isFocused,
                onDecrement = { onAdjust(-1) },
                onIncrement = { onAdjust(1) },
                numericValue = if (paramDef.step > 0f) kotlin.math.round(currentValue / paramDef.step).toInt() else null
            )
        }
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
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(Dimens.radiusContainer))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
        contentAlignment = Alignment.Center
    ) {
        if (previewBitmap != null) {
            Image(
                bitmap = previewBitmap,
                contentDescription = stringResource(R.string.settings_shell_shaderstack_preview_desc),
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(Dimens.radiusContainer)),
                contentScale = ContentScale.Fit
            )
        } else {
            Text(
                text = stringResource(R.string.settings_shell_shaderstack_no_preview),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ShaderStackEmptyState() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(Dimens.spacingLg),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = stringResource(R.string.settings_shell_shaderstack_empty),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ShaderNoParamsState(shaderName: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(Dimens.spacingLg),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = stringResource(R.string.settings_shell_shaderstack_no_params),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

internal fun shaderStackMaxFocusIndex(state: ShaderStackState): Int =
    (state.selectedShaderParams.size - 1).coerceAtLeast(0)
