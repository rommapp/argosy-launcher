package com.nendo.argosy.ui.components.recap

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.primitives.OverlayPanel
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.util.scrollEdgeFade
import kotlinx.coroutines.flow.collectLatest

@Composable
internal fun RecapCardFrame(
    maxWidth: Dp,
    cursor: RecapCursor,
    header: @Composable ColumnScope.() -> Unit,
    actions: (@Composable RowScope.() -> Unit)?,
    headerAction: (@Composable () -> Unit)? = null,
    margin: Dp = Dimens.spacingLg,
    inset: Dp = Dimens.spacingLg,
    verticalPadding: Dp = Dimens.spacingLg,
    body: @Composable ColumnScope.() -> Unit
) {
    val scrollState = rememberScrollState()
    RecapBodyScrollEffect(scrollState, cursor)
    OverlayPanel(
        modifier = Modifier
            .padding(margin)
            .widthIn(max = maxWidth)
            .fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = verticalPadding)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = inset),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
            ) {
                Column(modifier = Modifier.weight(1f), content = header)
                if (headerAction != null) headerAction()
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .scrollEdgeFade(
                        scrollState,
                        length = ComponentDefaults.UnlockRecap.bodyFadeHeightDp.dp,
                        start = false
                    )
                    .verticalScroll(scrollState),
                content = body
            )
            if (actions != null) {
                Spacer(modifier = Modifier.height(Dimens.spacingLg))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd, Alignment.End),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = inset),
                    content = actions
                )
            }
        }
    }
}

@Composable
private fun RecapBodyScrollEffect(scrollState: ScrollState, cursor: RecapCursor) {
    val stepPx = with(LocalDensity.current) { ComponentDefaults.UnlockRecap.scrollStepDp.dp.toPx() }
    val reduced = reducedMotion()
    val latest by rememberUpdatedState(cursor)
    LaunchedEffect(scrollState, stepPx, reduced) {
        var seen = latest.bodyScrolls
        var target = scrollState.value
        snapshotFlow { latest.bodyScrolls }.collectLatest { requests ->
            val steps = requests - seen
            seen = requests
            if (steps <= 0) return@collectLatest
            val from = if (scrollState.isScrollInProgress) target else scrollState.value
            target = RecapLayout.bodyScrollTarget(
                from = from,
                direction = latest.bodyScrollDirection,
                steps = steps,
                stepPx = stepPx,
                maxValue = scrollState.maxValue
            )
            if (reduced) scrollState.scrollTo(target) else scrollState.animateScrollTo(target)
        }
    }
}

internal fun recapAwardsLine(awards: List<RecapAwardLine>, separator: String): AnnotatedString =
    buildAnnotatedString {
        awards.forEachIndexed { index, award ->
            if (index > 0) append(separator)
            val kindStart = award.text.indexOf(award.kind)
            if (kindStart < 0 || award.kind.isEmpty()) {
                append(award.text)
            } else {
                append(award.text.substring(0, kindStart))
                withStyle(SpanStyle(color = award.color)) { append(award.kind) }
                append(award.text.substring(kindStart + award.kind.length))
            }
        }
    }

internal data class RecapAwardLine(val text: String, val kind: String, val color: Color)
