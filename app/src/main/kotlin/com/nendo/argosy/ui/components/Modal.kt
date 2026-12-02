package com.nendo.argosy.ui.components

import com.nendo.argosy.ui.util.clickableNoFocus
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import com.nendo.argosy.ui.primitives.ActionButton
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.input.ModalPresenceEffect
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.generated.DimensionTokens
import com.nendo.argosy.ui.theme.LocalUiScale
import com.nendo.argosy.ui.theme.SurfaceRole

@Composable
fun Modal(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    subtitleColor: Color? = null,
    titleContent: (@Composable () -> Unit)? = null,
    baseWidth: Dp = 350.dp,
    fillHeight: Boolean = false,
    onDismiss: (() -> Unit)? = null,
    footerHints: List<Pair<InputButton, String>>? = null,
    inlineFooterHints: Boolean = false,
    onFooterHintClick: ((InputButton) -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    ModalPresenceEffect()
    val scale = LocalUiScale.current.scale
    val panelShape = RoundedCornerShape(Dimens.radiusPanel)

    ModalBackdrop(color = materialScrim(), onDismiss = onDismiss) {
        val modalWidth = modalWidth(baseWidth * scale, maxWidth)
        val modalMaxHeight = maxHeight * 0.85f

        Column(
            modifier = modifier
                .width(modalWidth)
                .then(
                    if (fillHeight) Modifier.fillMaxHeight()
                    else Modifier.heightIn(max = modalMaxHeight)
                )
                .clip(panelShape)
                .surfaceMaterial(SurfaceRole.PANEL, panelShape)
                .clickableNoFocus {}
        ) {
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .padding(Dimens.spacingLg)
            ) {
                if (titleContent != null) {
                    titleContent()
                } else {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (subtitle != null) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = subtitleColor ?: MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(Dimens.spacingMd))

                content()
            }

            if (footerHints != null) {
                if (inlineFooterHints) {
                    val shown = footerHints.filterNot { isObviousHint(it.first) }
                    if (shown.isNotEmpty()) {
                        CompositionLocalProvider(LocalFrostedBackdrop provides null) {
                            FooterBarWithState(
                                hints = shown.map { FooterHintItem(it.first, it.second) },
                                onHintClick = onFooterHintClick,
                                forceVisible = true
                            )
                        }
                    }
                } else {
                    FooterHints(hints = footerHints, onHintClick = onFooterHintClick)
                }
            }
        }
    }
}

@Composable
fun CenteredModal(
    title: String,
    modifier: Modifier = Modifier,
    baseWidth: Dp = 400.dp,
    onDismiss: (() -> Unit)? = null,
    footerHints: List<Pair<InputButton, String>>? = null,
    onHintClick: ((InputButton) -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    ModalPresenceEffect()
    val scale = LocalUiScale.current.scale

    ModalBackdrop(color = materialScrim(), onDismiss = onDismiss) {
        val modalWidth = modalWidth(baseWidth * scale, maxWidth)

        Column(
            modifier = modifier
                .width(modalWidth)
                .surfaceMaterial(SurfaceRole.PANEL, RoundedCornerShape(Dimens.radiusPanel))
                .clickableNoFocus {}
                .padding(Dimens.spacingLg),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(Dimens.spacingMd))

            content()

            if (footerHints != null) {
                ModalActions(hints = footerHints, onHintClick = onHintClick)
            }
        }
    }
}

internal fun modalWidth(scaledWidth: Dp, available: Dp): Dp {
    val ceiling = available * 0.9f
    return scaledWidth.coerceIn(minOf(DimensionTokens.Layout.modalWidthMin.dp, ceiling), ceiling)
}

/**
 * A full-screen [Scrim] of [color] that centers [content] within the screen less
 * [contentPadding]. A tap inside that padded area and outside the panel calls [onDismiss].
 */
@Composable
fun ModalBackdrop(
    color: Color,
    onDismiss: (() -> Unit)?,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
    content: @Composable BoxWithConstraintsScope.() -> Unit
) {
    Scrim(color = color, modifier = modifier.fillMaxSize()) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .clickableNoFocus(onClick = onDismiss ?: {}),
            contentAlignment = Alignment.Center,
            content = content
        )
    }
}

@Composable
private fun ModalActions(hints: List<Pair<InputButton, String>>, onHintClick: ((InputButton) -> Unit)?) {
    val actions = hints.filter { it.first == InputButton.A || it.first == InputButton.B }
        .sortedBy { if (it.first == InputButton.B) 0 else 1 }
    val others = hints.filterNot { it.first == InputButton.A || it.first == InputButton.B }
    if (actions.isNotEmpty()) {
        Spacer(modifier = Modifier.height(Dimens.spacingMd))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm, Alignment.CenterHorizontally)
        ) {
            actions.forEach { (button, label) ->
                ActionButton(
                    label = label,
                    onClick = { onHintClick?.invoke(button) },
                    primary = button == InputButton.A,
                    glyph = button
                )
            }
        }
    }
    if (others.isNotEmpty()) {
        FooterHints(hints = others, onHintClick = onHintClick)
    }
}

@Composable
fun NestedModal(
    title: String,
    modifier: Modifier = Modifier,
    baseWidth: Dp = 400.dp,
    onDismiss: (() -> Unit)? = null,
    footerHints: List<Pair<InputButton, String>>? = null,
    onHintClick: ((InputButton) -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    ModalPresenceEffect()
    val scale = LocalUiScale.current.scale

    ModalBackdrop(color = materialScrim(nested = true), onDismiss = onDismiss) {
        val modalWidth = modalWidth(baseWidth * scale, maxWidth)

        Column(
            modifier = modifier
                .width(modalWidth)
                .surfaceMaterial(SurfaceRole.PANEL, RoundedCornerShape(Dimens.radiusPanel))
                .clickableNoFocus {}
                .padding(Dimens.spacingLg),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(Dimens.radiusLg))

            content()

            if (footerHints != null) {
                ModalActions(hints = footerHints, onHintClick = onHintClick)
            }
        }
    }
}
