package com.nendo.argosy.ui.screens.setup.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nendo.argosy.R
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.generated.DimensionTokens
import java.util.Locale

@Composable
fun SetupStepBody(
    lead: SetupStepLead,
    actions: List<SetupAction>,
    onAction: (actionIndex: Int) -> Unit,
    modifier: Modifier = Modifier,
    contextOnCompanion: Boolean = false,
    stackLead: Boolean = false,
    scroll: ScrollState? = null,
    context: (@Composable () -> Unit)? = null,
    leadTrailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val pageContent: @Composable ColumnScope.() -> Unit = if (scroll == null) {
        content
    } else {
        { Column(modifier = Modifier.fillMaxWidth().verticalScroll(scroll), content = content) }
    }
    val frame = LocalSetupStepFrame.current
    val reduced = reducedMotion()
    val keyboardPadding by animateDpAsState(
        targetValue = if (frame.docked) frame.dockedHeight else 0.dp,
        animationSpec = if (reduced) snap() else compactionTween(),
        label = "setup-keyboard-padding",
    )
    val shownActions = remember(actions, frame.docked) {
        actions.withIndex().filter { !frame.docked || !it.value.hiddenWhenDocked }
    }
    val companionHoldsContext = contextOnCompanion && context != null
    val shownContext = context.takeUnless { contextOnCompanion }
    if (frame.layout == SetupLayout.WIDE && !stackLead) {
        WideBody(
            lead = lead,
            frame = frame,
            reduced = reduced,
            keyboardPadding = keyboardPadding,
            actions = shownActions,
            onAction = onAction,
            contextOnCompanion = companionHoldsContext,
            context = shownContext,
            leadTrailing = leadTrailing,
            modifier = modifier,
            content = pageContent,
        )
    } else {
        StackedBody(
            lead = lead,
            frame = frame,
            reduced = reduced,
            keyboardPadding = keyboardPadding,
            actions = shownActions,
            onAction = onAction,
            contextOnCompanion = companionHoldsContext,
            context = shownContext.takeUnless { frame.compact },
            leadTrailing = leadTrailing,
            modifier = modifier,
            content = pageContent,
        )
    }
}

@Composable
private fun WideBody(
    lead: SetupStepLead,
    frame: SetupStepFrame,
    reduced: Boolean,
    keyboardPadding: Dp,
    actions: List<IndexedValue<SetupAction>>,
    onAction: (Int) -> Unit,
    contextOnCompanion: Boolean,
    context: (@Composable () -> Unit)?,
    leadTrailing: (@Composable () -> Unit)?,
    modifier: Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val leadWidth = DimensionTokens.Layout.setupLeadColumnWidth.dp
    val tvCap = leadWidth + Dimens.spacingXl + DimensionTokens.Layout.setupContentMaxWidth.dp
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Row(
            modifier = Modifier
                .then(if (frame.isTv) Modifier.widthIn(max = tvCap) else Modifier)
                .fillMaxSize()
                .padding(horizontal = Dimens.spacingXl)
                .padding(bottom = Dimens.spacingLg + keyboardPadding),
        ) {
            AnimatedVisibility(
                visible = !frame.docked,
                enter = if (reduced) EnterTransition.None else fadeIn(compactionTween()) + expandHorizontally(compactionTween()),
                exit = if (reduced) ExitTransition.None else fadeOut(compactionTween()) + shrinkHorizontally(compactionTween()),
            ) {
                Row {
                    Column(modifier = Modifier.width(leadWidth).fillMaxHeight()) {
                        LeadBlock(lead = lead, rail = frame.rail, trailing = leadTrailing)
                        if (contextOnCompanion) {
                            CompanionContextNote()
                        } else if (context != null) {
                            ContextWell(context)
                        }
                    }
                    Spacer(modifier = Modifier.width(Dimens.spacingXl))
                }
            }
            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    content = content,
                )
                SetupActionRow(actions = actions, onAction = onAction, stacked = false)
            }
        }
    }
}

@Composable
private fun StackedBody(
    lead: SetupStepLead,
    frame: SetupStepFrame,
    reduced: Boolean,
    keyboardPadding: Dp,
    actions: List<IndexedValue<SetupAction>>,
    onAction: (Int) -> Unit,
    contextOnCompanion: Boolean,
    context: (@Composable () -> Unit)?,
    leadTrailing: (@Composable () -> Unit)?,
    modifier: Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val enter = if (reduced) EnterTransition.None else fadeIn(compactionTween()) + expandVertically(compactionTween())
    val exit = if (reduced) ExitTransition.None else fadeOut(compactionTween()) + shrinkVertically(compactionTween())
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = Dimens.spacingXl)
            .padding(bottom = Dimens.spacingLg + keyboardPadding),
    ) {
        AnimatedVisibility(visible = !frame.docked, enter = enter, exit = exit) {
            Column(modifier = Modifier.padding(bottom = if (frame.compact) Dimens.spacingSm else Dimens.spacingMd)) {
                if (frame.compact) {
                    CompactLead(lead = lead, showTitle = !frame.titleInHeader, trailing = leadTrailing)
                } else {
                    LeadBlock(lead = lead, rail = frame.rail, trailing = leadTrailing)
                }
                if (contextOnCompanion) CompanionContextNote()
            }
        }
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            content = content,
        )
        if (context != null) {
            AnimatedVisibility(visible = !frame.docked, enter = enter, exit = exit) {
                ContextStrip(context)
            }
        }
        SetupActionRow(
            actions = actions,
            onAction = onAction,
            stacked = frame.layout == SetupLayout.TALL,
        )
    }
}

@Composable
private fun LeadBlock(lead: SetupStepLead, rail: SetupRailState, trailing: (@Composable () -> Unit)?) {
    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)) {
        LeadText(lead = lead, rail = rail, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

@Composable
private fun CompactLead(lead: SetupStepLead, showTitle: Boolean, trailing: (@Composable () -> Unit)?) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)) {
            if (showTitle) Text(text = stringResource(lead.title), style = type.row, color = theme.textPrimary)
            lead.purpose?.let { Text(text = stringResource(it), style = type.caption, color = theme.textSecondary) }
        }
        trailing?.invoke()
    }
}

@Composable
private fun LeadText(lead: SetupStepLead, rail: SetupRailState, modifier: Modifier) {
    val theme = LocalArgosyTheme.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
        if (rail.stepCount > 0) {
            Text(
                text = stringResource(R.string.setup_lead_eyebrow, rail.stepNumber, rail.stepCount)
                    .uppercase(Locale.getDefault()),
                style = setupLabelStyle().copy(
                    letterSpacing = ComponentDefaults.QuickPanel.sectionLabelTrackingSp.sp,
                ),
                color = theme.textSecondary,
            )
        }
        Text(
            text = stringResource(lead.title),
            style = LocalArgosyType.current.sectionTitle,
            color = theme.textPrimary,
        )
        if (lead.purpose != null) {
            Text(
                text = stringResource(lead.purpose),
                style = LocalArgosyType.current.body,
                color = theme.textSecondary,
            )
        }
    }
}

@Composable
private fun CompanionContextNote() {
    Text(
        text = stringResource(R.string.setup_lead_context_on_other_screen),
        style = LocalArgosyType.current.caption,
        color = LocalArgosyTheme.current.textSecondary,
        modifier = Modifier.padding(top = Dimens.spacingMd),
    )
}

@Composable
private fun ContextWell(context: @Composable () -> Unit) {
    val theme = LocalArgosyTheme.current
    val shape = RoundedCornerShape(Dimens.radiusContainer)
    Box(
        modifier = Modifier
            .padding(top = Dimens.spacingMd)
            .fillMaxWidth()
            .clip(shape)
            .background(theme.surfaceRaised)
            .padding(horizontal = Dimens.spacingMd, vertical = Dimens.spacingSm),
    ) {
        ContextText(context)
    }
}

@Composable
private fun ContextStrip(context: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Dimens.spacingSm),
    ) {
        ContextText(context)
    }
}

@Composable
private fun ContextText(context: @Composable () -> Unit) {
    CompositionLocalProvider(LocalContentColor provides LocalArgosyTheme.current.textSecondary) {
        ProvideTextStyle(LocalArgosyType.current.caption) {
            context()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SetupActionRow(
    actions: List<IndexedValue<SetupAction>>,
    onAction: (Int) -> Unit,
    stacked: Boolean,
) {
    if (actions.isEmpty()) return
    if (stacked) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = Dimens.spacingMd),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd),
        ) {
            actions.asReversed().forEach { (index, action) ->
                ActionButton(
                    label = setupActionLabel(action),
                    icon = action.icon,
                    onClick = { onAction(index) },
                    modifier = Modifier.fillMaxWidth(),
                    focused = action.focused,
                    primary = action.primary,
                )
            }
        }
    } else {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = Dimens.spacingMd),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
        ) {
            actions.forEach { (index, action) ->
                ActionButton(
                    label = setupActionLabel(action),
                    icon = action.icon,
                    onClick = { onAction(index) },
                    focused = action.focused,
                    primary = action.primary,
                )
            }
        }
    }
}

@Composable
private fun setupActionLabel(action: SetupAction): String {
    val count = action.labelCount
    val arg = action.labelArg
    return when {
        count != null -> stringResource(action.label, count)
        arg != null -> stringResource(action.label, arg)
        else -> stringResource(action.label)
    }
}
