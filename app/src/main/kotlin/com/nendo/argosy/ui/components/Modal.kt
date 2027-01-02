package com.nendo.argosy.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.input.LocalHintTapDispatch
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.Overlay
import com.nendo.argosy.ui.primitives.OverlayTier
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

/**
 * The one modal chrome, drawn in an [Overlay] of [tier]. [centered] centres the content column
 * and draws the A and B hints as action buttons, B first, ahead of any [actions]. It captures no
 * input; the caller pairs it with a modal input handler. [contentPadding] insets the modal from
 * the screen edges.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Modal(
    title: String? = null,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    subtitleColor: Color? = null,
    titleContent: (@Composable () -> Unit)? = null,
    visible: Boolean = true,
    tier: OverlayTier = OverlayTier.List,
    baseWidth: Dp = ComponentDefaults.Overlay.modalWidthDp.dp,
    fillHeight: Boolean = false,
    centered: Boolean = false,
    onDismiss: (() -> Unit)? = null,
    footerHints: List<Pair<InputButton, String>>? = null,
    onHintClick: ((InputButton) -> Unit)? = null,
    actions: (@Composable RowScope.() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(),
    content: @Composable ColumnScope.() -> Unit
) {
    val hints = footerHints.orEmpty()
    val hintTap = onHintClick ?: LocalHintTapDispatch.current ?: {}
    val buttonHints = if (centered) {
        hints.filter { it.first.isActionHint() }.sortedBy { it.first == InputButton.A }
    } else {
        emptyList()
    }
    Overlay(
        onDismiss = onDismiss,
        visible = visible,
        tier = tier,
        maxWidth = baseWidth,
        fillHeight = fillHeight,
        contentPadding = contentPadding
    ) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .then(if (fillHeight || tier != OverlayTier.List) Modifier.fillMaxHeight() else Modifier)
                .modalChromePadding()
        ) {
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth(),
                horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start
            ) {
                ModalHeading(title, subtitle, subtitleColor, titleContent)
                content()
            }
            if (actions != null || buttonHints.isNotEmpty()) {
                Spacer(modifier = Modifier.height(ComponentDefaults.Overlay.modalActionsGapDp.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)
                ) {
                    buttonHints.forEach { (button, label) ->
                        ActionButton(
                            label = label,
                            onClick = { hintTap(button) },
                            primary = button == InputButton.A,
                            glyph = button,
                            icon = if (button == InputButton.A) Icons.Default.Check else Icons.Default.Close
                        )
                    }
                    actions?.invoke(this)
                }
            }
            ModalHints(hints = hints.filterNot { isNeverHinted(it.first) }, onHintClick = hintTap)
        }
    }
}

internal fun Modifier.modalChromePadding(): Modifier {
    val side = ComponentDefaults.Overlay.modalPaddingDp.dp
    return padding(start = side, end = side, top = ComponentDefaults.Overlay.modalPaddingTopDp.dp, bottom = side)
}

@Composable
internal fun ModalHeading(
    title: String?,
    subtitle: String? = null,
    subtitleColor: Color? = null,
    titleContent: (@Composable () -> Unit)? = null
) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    val inset = Modifier.padding(horizontal = ComponentDefaults.Overlay.modalTitleInsetDp.dp)
    when {
        titleContent != null -> titleContent()
        title != null -> {
            Text(text = title, style = type.screenTitle, color = theme.textPrimary, modifier = inset)
            if (subtitle != null) {
                Spacer(modifier = Modifier.height(Dimens.spacingXs))
                Text(
                    text = subtitle,
                    style = type.body,
                    color = subtitleColor ?: theme.textSecondary,
                    modifier = inset
                )
            }
        }
        else -> return
    }
    Spacer(modifier = Modifier.height(Dimens.spacingMd))
}

@Composable
private fun ColumnScope.ModalHints(
    hints: List<Pair<InputButton, String>>,
    onHintClick: ((InputButton) -> Unit)?
) {
    if (hints.isEmpty()) return
    Spacer(modifier = Modifier.height(Dimens.spacingSm))
    HintCluster(hints = hints, modifier = Modifier.align(Alignment.End), onHintClick = onHintClick)
}

private fun InputButton.isActionHint(): Boolean = this == InputButton.A || this == InputButton.B
