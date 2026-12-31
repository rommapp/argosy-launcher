package com.nendo.argosy.ui.screens.doodle

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.Timeline
import com.nendo.argosy.ui.primitives.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.components.withNavBarClearance
import com.nendo.argosy.ui.input.LocalInputDispatcher
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.ChoiceChip
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.OptionItem
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.screens.social.GameCover
import com.nendo.argosy.ui.screens.social.GamePickerModal
import com.nendo.argosy.ui.screens.social.SocialHeader
import com.nendo.argosy.ui.screens.social.StateDot
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.PixelLook
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.clickableNoFocus

private const val LIGHT_SWATCH_LUMINANCE = 0.5f

@Composable
fun DoodleScreen(
    onBack: () -> Unit,
    onDone: (doodleData: String, canvasSize: Int, gameId: Int?, gameTitle: String?, gameCoverPath: String?) -> Unit,
    initialGameId: Int? = null,
    initialGameTitle: String? = null,
    initialGameCoverPath: String? = null,
    initialDoodleData: String? = null,
    avatarMode: Boolean = false,
    inputRoute: String = "doodle",
    viewModel: DoodleViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(initialGameId) {
        viewModel.initGame(initialGameId, initialGameTitle, initialGameCoverPath)
    }

    LaunchedEffect(initialDoodleData) {
        viewModel.initDoodle(initialDoodleData)
    }

    LaunchedEffect(avatarMode) {
        if (avatarMode) viewModel.initAvatarMode()
    }

    val inputDispatcher = LocalInputDispatcher.current
    val inputHandler = remember(viewModel, onBack) {
        DoodleInputHandler(
            viewModel = viewModel,
            onNavigateBack = onBack
        )
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, inputHandler) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                inputDispatcher.subscribeView(inputHandler, forRoute = inputRoute)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        inputDispatcher.subscribeView(inputHandler, forRoute = inputRoute)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is DoodleEvent.Done -> onDone(
                    event.doodleData, event.canvasSize,
                    event.gameId, event.gameTitle, event.gameCoverPath
                )
                is DoodleEvent.AvatarSaved -> onBack()
                is DoodleEvent.Error -> {}
            }
        }
    }

    val tokens = ComponentDefaults.Social
    val panelWidth = ComponentDefaults.DoodleEditor.sidePanelWidthDp.dp
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                start = tokens.edgeInsetDp.dp,
                end = tokens.edgeInsetDp.dp,
                top = tokens.topInsetDp.dp,
                bottom = withNavBarClearance(tokens.topInsetDp.dp)
            )
    ) {
        val canvas: @Composable (Modifier) -> Unit = { modifier -> EditorCanvas(uiState, viewModel, modifier) }
        val tools: @Composable (Modifier) -> Unit = { modifier -> ToolPanel(uiState, viewModel, modifier) }
        val colors: @Composable (Modifier) -> Unit = { modifier ->
            ColorPanel(uiState, viewModel, modifier, onDiscard = inputHandler::discard)
        }
        if (maxWidth > maxHeight) {
            Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceBetween) {
                tools(Modifier.width(panelWidth).fillMaxHeight())
                canvas(Modifier.fillMaxHeight())
                colors(Modifier.width(panelWidth).fillMaxHeight())
            }
        } else {
            Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)) {
                canvas(Modifier.fillMaxWidth())
                Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(tokens.columnGapDp.dp)) {
                    tools(Modifier.weight(1f).fillMaxHeight())
                    colors(Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
    }

    if (uiState.showDiscardDialog) {
        DiscardDialog(
            focusIndex = uiState.discardDialogFocusIndex,
            onDiscard = {
                viewModel.hideDiscardDialog()
                onBack()
            },
            onCancel = { viewModel.hideDiscardDialog() }
        )
    }

    if (uiState.showGamePicker) {
        GamePickerModal(
            title = stringResource(R.string.doodle_game_picker_title),
            placeholder = stringResource(R.string.doodle_game_picker_search_placeholder),
            query = uiState.gamePickerQuery,
            results = uiState.gamePickerResults,
            focusIndex = uiState.gamePickerFocusIndex,
            searchFocused = uiState.gamePickerSearchFocused,
            keyboardOpen = uiState.gamePickerKeyboardOpen,
            onQueryChange = viewModel::updateGamePickerQuery,
            onOpenKeyboard = viewModel::openGamePickerKeyboard,
            onCloseKeyboard = viewModel::closeGamePickerKeyboard,
            onSelectIndex = { index ->
                viewModel.focusGamePickerList()
                viewModel.moveGamePickerFocus(index)
                viewModel.selectGame()
            },
            onDismiss = viewModel::hideGamePicker,
            clearLabel = stringResource(R.string.doodle_game_picker_no_game)
        )
    }
}

@Composable
private fun EditorCanvas(uiState: DoodleUiState, viewModel: DoodleViewModel, modifier: Modifier) {
    val shape = RoundedCornerShape(Dimens.radiusSmall)
    DoodleCanvas(
        canvasSize = uiState.canvasSize,
        pixels = uiState.pixels,
        cursorX = uiState.cursorX,
        cursorY = uiState.cursorY,
        showCursor = uiState.currentSection == DoodleSection.CANVAS,
        linePreview = uiState.linePreview,
        selectedColor = uiState.selectedColor,
        zoomLevel = uiState.zoomLevel,
        panOffsetX = uiState.panOffsetX,
        panOffsetY = uiState.panOffsetY,
        onTap = { x, y ->
            viewModel.setSection(DoodleSection.CANVAS)
            viewModel.tapAt(x, y)
        },
        onDrag = { x, y -> viewModel.drawAt(x, y) },
        showCircleGuide = uiState.avatarMode,
        modifier = modifier
            .aspectRatio(1f)
            .argosyFocusIndicators(
                focused = uiState.currentSection == DoodleSection.CANVAS,
                indicators = FocusIndicators.Ring,
                ringThickness = ComponentDefaults.DoodleEditor.canvasBorderDp.dp,
                shape = shape
            )
            .clip(shape)
    )
}

@Composable
private fun ToolPanel(uiState: DoodleUiState, viewModel: DoodleViewModel, modifier: Modifier) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val section = uiState.currentSection
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
        SocialHeader(title = stringResource(R.string.doodle_header_tool), glyph = InputButton.X)
        DoodleTool.entries.forEachIndexed { index, tool ->
            ToolRow(
                tool = tool,
                selected = tool == uiState.selectedTool,
                focused = section == DoodleSection.TOOL && index == uiState.toolFocusIndex,
                onClick = { viewModel.selectTool(tool) }
            )
        }
        SocialHeader(title = stringResource(R.string.doodle_header_canvas), modifier = Modifier.padding(top = Dimens.spacingMd))
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
            uiState.availableSizes.forEach { size ->
                ChoiceChip(
                    label = size.pixels.toString(),
                    selected = size == uiState.canvasSize,
                    focused = section == DoodleSection.SIZE && size.sizeEnum == uiState.sizeFocusIndex,
                    onClick = { viewModel.setCanvasSize(size) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        if (uiState.zoomLevel != ZoomLevel.FIT) {
            Text(
                text = stringResource(R.string.doodle_zoom_value, uiState.zoomLevel.scale.toInt()),
                style = type.fact,
                color = theme.textFaint,
                maxLines = 1
            )
        }
        if (!uiState.avatarMode) {
            GameRow(
                title = uiState.linkedGameTitle,
                coverPath = uiState.linkedGameCoverPath,
                focused = section == DoodleSection.GAME,
                onClick = { viewModel.showGamePicker() }
            )
        }
        Spacer(modifier = Modifier.weight(1f))
        ActionButton(
            label = stringResource(R.string.doodle_action_clear),
            icon = Icons.Default.CleaningServices,
            enabled = uiState.hasContent,
            focused = section == DoodleSection.CLEAR,
            onClick = { viewModel.clearCanvas() },
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
            ActionButton(
                label = stringResource(R.string.doodle_undo_redo_undo_label),
                icon = Icons.AutoMirrored.Filled.Undo,
                enabled = uiState.canUndo,
                focused = section == DoodleSection.UNDO,
                onClick = { viewModel.undo() },
                modifier = Modifier.weight(1f).height(ComponentDefaults.DoodleEditor.actionHeightDp.dp)
            )
            ActionButton(
                label = stringResource(R.string.doodle_undo_redo_redo_label),
                icon = Icons.AutoMirrored.Filled.Redo,
                enabled = uiState.canRedo,
                focused = section == DoodleSection.REDO,
                onClick = { viewModel.redo() },
                modifier = Modifier.weight(1f).height(ComponentDefaults.DoodleEditor.actionHeightDp.dp)
            )
        }
    }
}

@Composable
private fun ToolRow(tool: DoodleTool, selected: Boolean, focused: Boolean, onClick: () -> Unit) {
    val theme = LocalArgosyTheme.current
    val shape = RoundedCornerShape(Dimens.radiusControl)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(ComponentDefaults.DoodleEditor.toolRowHeightDp.dp)
            .background(if (selected) theme.surfaceRaised else Color.Transparent, shape)
            .argosyFocusIndicators(focused = focused, indicators = FocusIndicators.ListRow, shape = shape)
            .clip(shape)
            .clickableNoFocus(onClick = onClick)
            .padding(horizontal = Dimens.spacingMd),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
    ) {
        Icon(
            imageVector = when (tool) {
                DoodleTool.PEN -> Icons.Default.Edit
                DoodleTool.LINE -> Icons.Default.Timeline
                DoodleTool.FILL -> Icons.Default.FormatColorFill
            },
            contentDescription = null,
            tint = if (focused) theme.accent else if (selected) theme.textPrimary else theme.textSecondary,
            modifier = Modifier.size(ComponentDefaults.DoodleEditor.toolIconDp.dp)
        )
        Text(
            text = stringResource(
                when (tool) {
                    DoodleTool.PEN -> R.string.doodle_tool_pen
                    DoodleTool.LINE -> R.string.doodle_tool_line
                    DoodleTool.FILL -> R.string.doodle_tool_fill
                }
            ),
            style = LocalArgosyType.current.row.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold),
            color = if (selected || focused) theme.textPrimary else theme.textSecondary,
            maxLines = 1,
            modifier = Modifier.weight(1f)
        )
        if (selected) StateDot(color = if (focused) theme.accent else theme.textPrimary)
    }
}

@Composable
private fun GameRow(title: String?, coverPath: String?, focused: Boolean, onClick: () -> Unit) {
    val theme = LocalArgosyTheme.current
    val shape = RoundedCornerShape(Dimens.radiusControl)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .argosyFocusIndicators(focused = focused, indicators = FocusIndicators.ListRow, shape = shape)
            .clip(shape)
            .clickableNoFocus(onClick = onClick)
            .padding(Dimens.spacingSm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
    ) {
        GameCover(thumb = null, path = coverPath, modifier = Modifier.height(Dimens.iconLg), contentDescription = title)
        Text(
            text = title ?: stringResource(R.string.doodle_game_section_fallback),
            style = LocalArgosyType.current.body,
            color = if (title != null) theme.textPrimary else theme.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ColorPanel(uiState: DoodleUiState, viewModel: DoodleViewModel, modifier: Modifier, onDiscard: () -> Unit) {
    val section = uiState.currentSection
    val gap = ComponentDefaults.DoodleEditor.swatchGapDp.dp
    val shape = RoundedCornerShape(Dimens.radiusSmall)
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(gap)) {
        SocialHeader(title = stringResource(R.string.doodle_header_color), glyph = InputButton.Y)
        DoodleColor.entries.chunked(PALETTE_COLUMNS).forEach { rowColors ->
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                rowColors.forEach { color ->
                    val swatch = color.color
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .argosyFocusIndicators(
                                focused = section == DoodleSection.PALETTE && color.index == uiState.paletteFocusIndex,
                                indicators = FocusIndicators.Ring,
                                shape = shape
                            )
                            .clip(shape)
                            .background(swatch)
                            .clickableNoFocus { viewModel.selectColor(color) },
                        contentAlignment = Alignment.Center
                    ) {
                        if (color == uiState.selectedColor) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = stringResource(R.string.doodle_color_selected_desc),
                                tint = if (swatch.luminance() > LIGHT_SWATCH_LUMINANCE) Color.Black else Color.White,
                                modifier = Modifier.size(Dimens.iconMd)
                            )
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
            ActionButton(
                label = stringResource(R.string.doodle_action_discard),
                icon = Icons.Default.Close.takeUnless { PixelLook.isOn },
                focused = section == DoodleSection.DISCARD,
                onClick = onDiscard,
                modifier = Modifier.weight(1f).height(ComponentDefaults.DoodleEditor.actionHeightDp.dp)
            )
            ActionButton(
                label = stringResource(R.string.doodle_action_done),
                icon = Icons.Default.Check,
                glyph = InputButton.START,
                primary = true,
                enabled = uiState.canFinish,
                focused = section == DoodleSection.DONE,
                onClick = { viewModel.done() },
                modifier = Modifier.weight(1f).height(ComponentDefaults.DoodleEditor.actionHeightDp.dp)
            )
        }
    }
}

@Composable
private fun DiscardDialog(
    focusIndex: Int,
    onDiscard: () -> Unit,
    onCancel: () -> Unit
) {
    Modal(title = stringResource(R.string.doodle_discard_dialog_title)) {
        Text(
            text = stringResource(R.string.doodle_discard_dialog_message),
            style = LocalArgosyType.current.body,
            color = LocalArgosyTheme.current.textSecondary,
            modifier = Modifier.padding(bottom = Dimens.spacingSm)
        )
        OptionItem(
            icon = Icons.Default.Delete,
            label = stringResource(R.string.doodle_discard_dialog_discard),
            isFocused = focusIndex == 0,
            isDangerous = true,
            onClick = onDiscard
        )
        OptionItem(
            icon = Icons.Default.Edit,
            label = stringResource(R.string.doodle_discard_dialog_keep_editing),
            isFocused = focusIndex == 1,
            onClick = onCancel
        )
    }
}
