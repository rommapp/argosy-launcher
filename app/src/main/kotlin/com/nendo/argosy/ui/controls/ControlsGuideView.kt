package com.nendo.argosy.ui.controls

import androidx.annotation.StringRes
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.ui.dualscreen.selectSwapModeState
import com.nendo.argosy.ui.input.LocalButtonGlyphs
import com.nendo.argosy.ui.primitives.GroupHeader
import com.nendo.argosy.ui.primitives.InputGlyph
import com.nendo.argosy.ui.screens.setup.components.FullControllerDiagram
import com.nendo.argosy.ui.screens.setup.components.PadReading
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.util.isTelevision

/**
 * Everything the buttons do, for the pad in use or for a TV remote when a television has no pad
 * connected. [showArt] off leaves out the controller drawing, for a page whose other screen shows it.
 */
@Composable
fun ControlsGuideView(
    state: ControlsGuideState,
    gamepadConnected: Boolean,
    modifier: Modifier = Modifier,
    showArt: Boolean = true
) {
    val context = LocalContext.current
    val television = remember(context) { context.isTelevision() }
    if (television && !gamepadConnected) {
        RemoteGuideView(jobs = remember(state) { remoteGuide(state) }, modifier = modifier)
        return
    }
    val selectSwap = selectSwapModeState()
    val guide = remember(state, selectSwap) { controllerGuide(state, selectSwap) }
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier.widthIn(max = ComponentDefaults.ControlsGuide.maxWidthDp.dp),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
        ) {
            if (showArt) {
                GuideRow(verticalAlignment = Alignment.CenterVertically) {
                    GuideArt(modifier = Modifier.weight(1f))
                    JobGroup(R.string.controls_guide_group_moving, guide.moving, Modifier.weight(1f))
                }
            }
            GuideRow(verticalAlignment = Alignment.Top) {
                JobGroup(R.string.controls_guide_group_games, guide.games, Modifier.weight(1f))
                JobGroup(R.string.controls_guide_group_menus, guide.menus, Modifier.weight(1f))
            }
            if (!showArt) JobGroup(R.string.controls_guide_group_moving, guide.moving, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun GuideRow(
    verticalAlignment: Alignment.Vertical,
    content: @Composable RowScope.() -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXl),
        verticalAlignment = verticalAlignment,
        content = content
    )
}

@Composable
private fun GuideArt(modifier: Modifier) {
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        FullControllerDiagram(
            reading = remember { PadReading() },
            glyphs = LocalButtonGlyphs.current,
            swapped = emptySet(),
            artWidth = minOf(maxWidth, ComponentDefaults.ControlsGuide.maxArtWidthDp.dp),
            compact = true
        )
    }
}

@Composable
private fun JobGroup(@StringRes title: Int, jobs: List<ControlJob>, modifier: Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
        GroupHeader(title = stringResource(title), inset = false)
        jobs.forEach { JobRow(it) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun JobRow(job: ControlJob) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(job.label),
            style = LocalArgosyType.current.body,
            color = LocalArgosyTheme.current.textPrimary,
            modifier = Modifier.weight(1f)
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingXs)
        ) {
            job.bindings.forEach { Binding(it) }
        }
    }
}

@Composable
private fun Binding(binding: ControlBinding) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (binding.gesture == BindingGesture.HOLD) BindingText(R.string.controls_guide_hold)
        binding.buttons.forEachIndexed { index, button ->
            if (index > 0 && binding.gesture == BindingGesture.TOGETHER) BindingText(R.string.controls_guide_combo_join)
            InputGlyph(button = button, size = Dimens.iconSm, tint = LocalArgosyTheme.current.textPrimary)
        }
    }
}

@Composable
private fun BindingText(@StringRes text: Int) {
    Text(
        text = stringResource(text),
        style = LocalArgosyType.current.caption,
        color = LocalArgosyTheme.current.textSecondary
    )
}

@Composable
private fun RemoteGuideView(jobs: List<RemoteJob>, modifier: Modifier) {
    val defaults = ComponentDefaults.ControlsGuide
    val theme = LocalArgosyTheme.current
    val keyShape = RoundedCornerShape(Dimens.radiusControl)
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier.widthIn(max = defaults.remoteWidthDp.dp),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
        ) {
            jobs.forEach { job ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacingMd),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(job.key),
                        style = LocalArgosyType.current.body,
                        color = theme.textPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .width(defaults.remoteKeyWidthDp.dp)
                            .border(Dimens.borderThin, theme.hairlineHigh, keyShape)
                            .padding(horizontal = Dimens.spacingMd, vertical = Dimens.spacingSm)
                    )
                    Text(
                        text = stringResource(job.job),
                        style = LocalArgosyType.current.body,
                        color = theme.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
