package com.nendo.argosy.ui.screens.social.milestones

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.nendo.argosy.R
import com.nendo.argosy.ui.components.FooterHints
import com.nendo.argosy.ui.components.InputButton
import com.nendo.argosy.ui.components.withNavBarClearance
import com.nendo.argosy.ui.dualscreen.PresentOnCompanionLive
import com.nendo.argosy.ui.dualscreen.PresentationSlot
import com.nendo.argosy.ui.dualscreen.SlotOwner
import com.nendo.argosy.ui.dualscreen.presentationTakesSlotsState
import com.nendo.argosy.ui.input.LocalInputDispatcher
import com.nendo.argosy.ui.navigation.Screen
import com.nendo.argosy.ui.primitives.IconActionButton
import com.nendo.argosy.ui.screens.social.SocialMessage
import com.nendo.argosy.ui.screens.social.SocialPanel
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.scrollEdgeFade
import com.nendo.argosy.util.formatClockTime
import kotlinx.coroutines.launch

private val Tokens = ComponentDefaults.Milestone
private val SocialTokens = ComponentDefaults.Social
private const val ROWS_PER_SCROLL = 3

/**
 * Every milestone somebody has and can still earn.
 */
@Composable
fun MilestonesScreen(onBack: () -> Unit, viewModel: MilestonesViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsState()
    val onOtherScreen = presentationTakesSlotsState()
    val detailScroll = rememberScrollState()
    val details = state.details

    LaunchedEffect(details?.milestone?.key, state.isDetailOpen) { detailScroll.scrollTo(0) }

    if (onOtherScreen && details != null) {
        val owner = remember(viewModel) { SlotOwner.of("milestones", viewModel) }
        PresentOnCompanionLive(owner, PresentationSlot.MilestoneInFocus(details))
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= SocialTokens.wideMinWidthDp.dp
        val hasRoom = maxWidth >= SocialTokens.paneMinWidthDp.dp
        val hasPane = hasRoom && !onOtherScreen
        val opensDetail = !hasRoom && !onOtherScreen
        MilestonesInput(viewModel, opensDetail, detailScroll, onBack)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = SocialTokens.edgeInsetDp.dp,
                    end = SocialTokens.edgeInsetDp.dp,
                    top = SocialTokens.topInsetDp.dp,
                    bottom = withNavBarClearance(0.dp)
                ),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
        ) {
            val showsDetail = opensDetail && state.isDetailOpen && details != null
            PageBar(
                state = state,
                isSmall = !hasRoom,
                showsTitle = !showsDetail,
                onBack = { if (showsDetail) viewModel.closeDetail() else onBack() }
            )
            when {
                state.list == null -> MilestoneGapMessage(state.gap)
                showsDetail -> MilestoneDetail(
                    details = details,
                    size = MilestoneDetailSize.PAGE,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(bottom = Tokens.paneBottomDp.dp)
                        .scrollEdgeFade(detailScroll)
                        .verticalScroll(detailScroll)
                )
                else -> Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(SocialTokens.columnGapDp.dp)
                ) {
                    GridPane(state, viewModel, opensDetail, Modifier.weight(1f))
                    if (hasPane && details != null) {
                        DetailPane(details, if (isWide) Tokens.paneWidthDp.dp else Tokens.paneNarrowWidthDp.dp, detailScroll)
                    }
                }
            }
        }
    }

    MilestoneHints(state, viewModel)
}

@Composable
private fun GridPane(state: MilestonePageState, viewModel: MilestonesViewModel, opensDetail: Boolean, modifier: Modifier) {
    BoxWithConstraints(modifier = modifier.fillMaxHeight()) {
        val gap = Tokens.gridGapDp.dp
        val columns = ((maxWidth + gap) / Tokens.gridCellDp.dp).toInt().coerceAtLeast(1)
        LaunchedEffect(columns) { viewModel.setColumns(columns) }
        MilestoneGrid(
            state = state,
            columns = columns,
            onTap = { viewModel.tap(it, opensDetail) },
            onShown = viewModel::onShown,
            modifier = Modifier.padding(bottom = if (state.isOwn && state.isLive) Tokens.paneBottomDp.dp else 0.dp)
        )
    }
}

@Composable
private fun DetailPane(details: MilestoneDetails, width: Dp, scroll: ScrollState) {
    SocialPanel(modifier = Modifier.width(width).fillMaxHeight().padding(bottom = Tokens.paneBottomDp.dp)) {
        MilestoneDetail(
            details = details,
            size = MilestoneDetailSize.PANE,
            modifier = Modifier
                .fillMaxSize()
                .padding(Dimens.spacingLg)
                .scrollEdgeFade(scroll)
                .verticalScroll(scroll)
        )
    }
}

@Composable
private fun MilestonesInput(viewModel: MilestonesViewModel, opensDetail: Boolean, scroll: ScrollState, onBack: () -> Unit) {
    val inputDispatcher = LocalInputDispatcher.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val reduced = reducedMotion()
    val currentOpensDetail by rememberUpdatedState(opensDetail)
    val currentOnBack by rememberUpdatedState(onBack)
    val stepPx = with(LocalDensity.current) { (Tokens.factRowHeightDp.dp * ROWS_PER_SCROLL).toPx() }
    val handler = remember(viewModel, stepPx, reduced) {
        MilestonesInputHandler(
            viewModel = viewModel,
            opensDetail = { currentOpensDetail },
            onScroll = { step -> scope.launch { if (reduced) scroll.scrollBy(step * stepPx) else scroll.animateScrollBy(step * stepPx) } },
            onBack = { currentOnBack() }
        )
    }
    DisposableEffect(lifecycleOwner, handler) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) inputDispatcher.subscribeView(handler, forRoute = Screen.ROUTE_MILESTONES)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        inputDispatcher.subscribeView(handler, forRoute = Screen.ROUTE_MILESTONES)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
}

@Composable
private fun PageBar(state: MilestonePageState, isSmall: Boolean, showsTitle: Boolean, onBack: () -> Unit) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val list = state.list
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
    ) {
        IconActionButton(
            icon = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.milestone_list_back),
            onClick = onBack
        )
        val total = list?.takeIf { showsTitle }?.let { stringResource(R.string.milestone_list_total, it.earnedCount, it.milestones.size) }
        val isOffline = list != null && !state.isLive
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
        ) {
            if (showsTitle) {
                Text(
                    text = pageTitle(state),
                    style = if (isSmall) type.sectionTitle else type.screenTitle,
                    color = theme.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
            if (isOffline && total != null) PageFact(total)
        }
        if (isOffline) {
            PageFact(offlineText(state.updatedAtMillis.takeUnless { isSmall && showsTitle }))
        } else if (total != null) {
            PageFact(total)
        }
    }
}

@Composable
private fun pageTitle(state: MilestonePageState): String {
    val name = state.ownerName.takeUnless { state.isOwn } ?: return stringResource(R.string.milestone_list_title)
    return stringResource(R.string.milestone_list_title_friend, name)
}

@Composable
private fun PageFact(text: String) {
    Text(text = text, style = LocalArgosyType.current.fact, color = LocalArgosyTheme.current.textSecondary, maxLines = 1)
}

@Composable
internal fun offlineText(updatedAtMillis: Long?): String {
    val context = LocalContext.current
    return if (updatedAtMillis == null) {
        stringResource(R.string.milestone_list_offline)
    } else {
        stringResource(R.string.milestone_list_offline_since, formatClockTime(context, updatedAtMillis))
    }
}

@Composable
private fun MilestoneGapMessage(gap: MilestoneGap) {
    when (gap) {
        MilestoneGap.LOADING -> SocialMessage(title = stringResource(R.string.milestone_list_loading), busy = true)
        MilestoneGap.UNREACHABLE -> SocialMessage(title = stringResource(R.string.milestone_list_unreachable))
        MilestoneGap.SIGNED_OUT -> SocialMessage(
            title = stringResource(R.string.milestone_list_signed_out_title),
            body = stringResource(R.string.milestone_list_signed_out_body)
        )
    }
}

@Composable
private fun MilestoneHints(state: MilestonePageState, viewModel: MilestonesViewModel) {
    val hints = when {
        state.isLifted -> listOf(
            InputButton.DPAD_HORIZONTAL to stringResource(R.string.milestone_hint_move),
            InputButton.A to stringResource(R.string.milestone_hint_done),
            InputButton.B to stringResource(R.string.milestone_hint_cancel)
        )
        state.canPin -> listOfNotNull(
            (InputButton.X to stringResource(R.string.milestone_hint_reorder)).takeIf { state.canReorder },
            InputButton.Y to stringResource(if (state.isFocusedPinned) R.string.milestone_hint_unpin else R.string.milestone_hint_pin)
        )
        else -> emptyList()
    }
    FooterHints(
        hints = hints,
        onHintClick = { button ->
            viewModel.enterTouchMode()
            when (button) {
                InputButton.A -> viewModel.drop()
                InputButton.B -> viewModel.cancelLift()
                InputButton.X -> viewModel.lift()
                InputButton.Y -> viewModel.togglePin()
                else -> Unit
            }
        },
        forced = state.isLifted
    )
}
