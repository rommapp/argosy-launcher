package com.nendo.argosy.ui.screens.pattern

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.nendo.argosy.R
import com.nendo.argosy.domain.model.PatternUseKind
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.components.materialColor
import com.nendo.argosy.ui.components.withNavBarClearance
import com.nendo.argosy.ui.dualscreen.PresentOnCompanionLive
import com.nendo.argosy.ui.dualscreen.PresentationSlot
import com.nendo.argosy.ui.dualscreen.SlotOwner
import com.nendo.argosy.ui.dualscreen.presentationTakesSlotsState
import com.nendo.argosy.ui.input.LocalInputDispatcher
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.ui.primitives.FocusIndicators
import com.nendo.argosy.ui.primitives.OptionItem
import com.nendo.argosy.ui.primitives.argosyFocusIndicators
import com.nendo.argosy.ui.retro.pixelPane
import com.nendo.argosy.ui.screens.doodle.GamePickerItem
import com.nendo.argosy.ui.screens.social.GamePickerModal
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.SurfaceRole
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.clickableNoFocus
import com.nendo.argosy.ui.util.scrollEdgeFade

private typealias Sizes = ComponentDefaults.PatternEditor

private const val OPTIONS_SHARE = 2f

internal fun patternLayoutFor(width: Dp, height: Dp, hasSample: Boolean): PatternLayout = when {
    height > width -> PatternLayout.UPRIGHT
    width >= Sizes.wideFromDp.dp && width / height < Sizes.wideFromAspect && !hasSample -> PatternLayout.SPLIT
    width < Sizes.wideFromDp.dp || width / height < Sizes.wideFromAspect -> PatternLayout.COMPACT
    else -> PatternLayout.WIDE
}

/**
 * Where the player draws a backdrop for the 16-bit look and picks what it is for, with a sample that
 * follows both.
 */
@Composable
fun PatternEditorScreen(onClose: () -> Unit, viewModel: PatternEditorViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsState()
    var layout by remember { mutableStateOf(PatternLayout.WIDE) }
    PatternEditorInputEffect(viewModel) { layout }
    LaunchedEffect(viewModel) { viewModel.closed.collect { onClose() } }
    val inset = Dimens.spacingMd
    val demo = rememberPatternDemo(state)
    val ownDemo = demo.takeUnless { presentationTakesSlotsState() }
    PresentOnCompanionLive(SlotOwner("pattern-editor"), PresentationSlot.PatternDemo(demo))
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(materialColor(SurfaceRole.CANVAS))
            .padding(start = inset, end = inset, top = inset, bottom = withNavBarClearance(inset))
    ) {
        layout = patternLayoutFor(maxWidth, maxHeight, hasSample = ownDemo != null)
        PatternEditorPanes(state, ownDemo, viewModel, layout)
    }
    state.picker?.let { PickerModal(it, viewModel) }
    state.discardFocus?.let { DiscardModal(it, viewModel::answerDiscard) }
}

@Composable
private fun PatternEditorInputEffect(viewModel: PatternEditorViewModel, layout: () -> PatternLayout) {
    val dispatcher = LocalInputDispatcher.current
    val owner = LocalLifecycleOwner.current
    val input = remember(viewModel) { PatternEditorInput(viewModel, layout) }
    DisposableEffect(owner, input) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) dispatcher.subscribeView(input, forRoute = Screen.PatternEditor.route)
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
}

@Composable
private fun PatternEditorPanes(
    state: PatternEditorState,
    ownDemo: PatternDemo?,
    viewModel: PatternEditorViewModel,
    layout: PatternLayout
) {
    val gap = Arrangement.spacedBy(Dimens.spacingMd)
    val actions = remember(viewModel) { PatternToolActions(viewModel::press, viewModel::holdStamp) }
    val tools: @Composable (Modifier) -> Unit = { PatternToolPane(state, layout, actions, it) }
    val canvas: @Composable (Modifier) -> Unit = { EditorCanvas(state, viewModel, it) }
    when (layout) {
        PatternLayout.WIDE -> Row(Modifier.fillMaxSize(), horizontalArrangement = gap) {
            tools(Modifier.width(Sizes.toolPaneWidthDp.dp).fillMaxHeight())
            Column(
                Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = gap,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                canvas(Modifier.weight(1f, fill = false))
                PatternButtonHints()
            }
            SidePane(state, ownDemo, viewModel, Modifier.width(Sizes.optionPaneWidthDp.dp).fillMaxHeight())
        }
        PatternLayout.COMPACT -> Row(Modifier.fillMaxSize(), horizontalArrangement = gap) {
            Box(Modifier.weight(1f).fillMaxHeight()) {
                Column(
                    Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    canvas(Modifier.weight(1f, fill = false))
                    PatternButtonHints()
                }
                state.focus.drawerIn(layout)?.let { EditorDrawer(it, state, viewModel, actions) }
            }
            Column(
                Modifier.width(Sizes.compactPaneWidthDp.dp).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
            ) {
                if (ownDemo != null) {
                    EditorSample(
                        ownDemo,
                        Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = Sizes.sampleMaxHeightDp.dp).fillMaxHeight()
                    )
                }
                PatternSampleName(state, viewModel::flipSample)
                tools(Modifier)
            }
        }
        PatternLayout.SPLIT -> Column(Modifier.fillMaxSize(), verticalArrangement = gap) {
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = gap) {
                Column(
                    Modifier.fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    canvas(Modifier.weight(1f, fill = false))
                    PatternButtonHints()
                }
                SidePane(state, ownDemo, viewModel, Modifier.weight(1f).fillMaxHeight())
            }
            tools(Modifier.fillMaxWidth())
        }
        PatternLayout.UPRIGHT -> Column(
            Modifier.fillMaxSize().verticalScroll(rememberUprightScroll(state.focus)),
            verticalArrangement = gap
        ) {
            canvas(Modifier.fillMaxWidth())
            PatternButtonHints()
            tools(Modifier)
            if (ownDemo != null) EditorSample(ownDemo, Modifier.fillMaxWidth().height(Sizes.uprightSampleHeightDp.dp))
            Column(Modifier.pixelPane(), verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
                PatternSampleName(state, viewModel::flipSample)
                PatternOptionPane(state, isSampleDark(state), viewModel::press, viewModel::stepValue)
            }
        }
    }
}

@Composable
private fun rememberUprightScroll(focus: PatternFocus): ScrollState {
    val scroll = rememberScrollState()
    val isOnOptions = focus is PatternFocus.Option
    LaunchedEffect(isOnOptions, scroll.maxValue) { scroll.animateScrollTo(if (isOnOptions) scroll.maxValue else 0) }
    return scroll
}

@Composable
private fun BoxScope.EditorDrawer(
    drawer: PatternDrawer,
    state: PatternEditorState,
    viewModel: PatternEditorViewModel,
    actions: PatternToolActions
) {
    Box(Modifier.matchParentSize().clickableNoFocus { viewModel.focus(PatternFocus.Canvas) })
    val pane = Modifier
        .align(Alignment.TopEnd)
        .width(Sizes.drawerWidthDp.dp)
        .background(materialColor(SurfaceRole.CANVAS))
        .pixelPane()
    when (drawer) {
        PatternDrawer.STAMPS -> Box(pane) { PatternStampDrawer(state, PatternLayout.COMPACT, actions) }
        PatternDrawer.OPTIONS -> ScrollingOptions(state, viewModel, PatternLayout.COMPACT, pane)
    }
}

@Composable
private fun ScrollingOptions(
    state: PatternEditorState,
    viewModel: PatternEditorViewModel,
    layout: PatternLayout,
    modifier: Modifier
) {
    val scroll = rememberScrollState()
    val rows = layout.options
    val row = (state.focus as? PatternFocus.Option)?.let { focus -> rows.indexOfFirst { focus.option in it } } ?: 0
    LaunchedEffect(row, scroll.maxValue) { scroll.animateScrollTo(scroll.maxValue * row / rows.lastIndex) }
    PatternOptionPane(
        state,
        isSampleDark(state),
        viewModel::press,
        viewModel::stepValue,
        modifier.scrollEdgeFade(scroll).verticalScroll(scroll),
        rows
    )
}

@Composable
private fun SidePane(state: PatternEditorState, demo: PatternDemo?, viewModel: PatternEditorViewModel, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
        if (demo != null) {
            EditorSample(
                demo,
                Modifier.fillMaxWidth().weight(1f).heightIn(Sizes.sampleMinHeightDp.dp, Sizes.sampleMaxHeightDp.dp)
            )
        }
        Column(
            Modifier.weight(OPTIONS_SHARE, fill = false).pixelPane(),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
        ) {
            PatternSampleName(state, viewModel::flipSample)
            ScrollingOptions(state, viewModel, PatternLayout.WIDE, Modifier.weight(1f, fill = false))
        }
    }
}

@Composable
private fun EditorSample(demo: PatternDemo, modifier: Modifier) {
    val shape = RoundedCornerShape(Dimens.radiusSmall)
    Box(modifier.clip(shape).border(Dimens.borderMedium, LocalArgosyTheme.current.hairlineHigh, shape).padding(Dimens.borderMedium)) {
        PatternDemoPicture(demo, Modifier.fillMaxSize())
    }
}

@Composable
private fun EditorCanvas(state: PatternEditorState, viewModel: PatternEditorViewModel, modifier: Modifier) {
    val focused = state.focus == PatternFocus.Canvas
    val touch = remember(viewModel) { PatternTouch(viewModel::touch, viewModel::drag, viewModel::endTouch) }
    Box(modifier, contentAlignment = Alignment.TopCenter) {
        PatternCanvas(
            sketch = state.sketch,
            showsCursor = focused,
            touch = touch,
            modifier = Modifier
                .aspectRatio(1f)
                .argosyFocusIndicators(
                    focused = focused,
                    indicators = FocusIndicators.Ring,
                    ringThickness = ComponentDefaults.DoodleEditor.canvasBorderDp.dp,
                    shape = RoundedCornerShape(Dimens.radiusSmall)
                )
        )
    }
}

@Composable
private fun PickerModal(picker: PatternPicker, viewModel: PatternEditorViewModel) {
    val items = picker.choices.map { choice ->
        val id = choice.use.key.toLongOrNull().takeIf { choice.use.kind == PatternUseKind.GAME }
        GamePickerItem(
            id = id ?: -choice.use.key.hashCode().toLong(),
            igdbId = null,
            title = choice.use.label,
            platform = if (id != null) null else pluralStringResource(R.plurals.pattern_picker_games, choice.games, choice.games),
            coverPath = id?.let(picker.covers::get)
        )
    }
    GamePickerModal(
        title = stringResource(
            when (picker.kind) {
                PatternUseKind.GAME -> R.string.pattern_picker_game_title
                PatternUseKind.SERIES -> R.string.pattern_picker_series_title
                PatternUseKind.NAME -> R.string.pattern_picker_name_title
                PatternUseKind.PLATFORM -> R.string.pattern_picker_platform_title
            }
        ),
        placeholder = stringResource(R.string.pattern_picker_search),
        query = picker.query,
        results = items,
        focusIndex = picker.focusIndex,
        searchFocused = picker.searchFocused,
        keyboardOpen = picker.keyboardOpen,
        onQueryChange = viewModel::search,
        onOpenKeyboard = viewModel::openKeyboard,
        onCloseKeyboard = viewModel::closeKeyboard,
        onSelectIndex = viewModel::pick,
        onDismiss = viewModel::closePicker,
        clearLabel = if (picker.takesQuery) stringResource(R.string.pattern_picker_name_use, picker.query.trim()) else null,
        emptyLabel = stringResource(R.string.pattern_picker_empty)
    )
}

@Composable
private fun DiscardModal(focusIndex: Int, onAnswer: (Int) -> Unit) {
    Modal(
        title = stringResource(R.string.pattern_discard_title),
        onDismiss = { onAnswer(PatternEditorViewModel.KEEP_EDITING) }
    ) {
        Text(
            text = stringResource(R.string.pattern_discard_message),
            style = LocalArgosyType.current.body,
            color = LocalArgosyTheme.current.textSecondary,
            modifier = Modifier.padding(bottom = Dimens.spacingSm)
        )
        OptionItem(
            icon = Icons.Default.Delete,
            label = stringResource(R.string.pattern_discard_confirm),
            isFocused = focusIndex == PatternEditorViewModel.DISCARD,
            isDangerous = true,
            onClick = { onAnswer(PatternEditorViewModel.DISCARD) }
        )
        OptionItem(
            icon = Icons.Default.Edit,
            label = stringResource(R.string.pattern_discard_keep),
            isFocused = focusIndex == PatternEditorViewModel.KEEP_EDITING,
            onClick = { onAnswer(PatternEditorViewModel.KEEP_EDITING) }
        )
    }
}
