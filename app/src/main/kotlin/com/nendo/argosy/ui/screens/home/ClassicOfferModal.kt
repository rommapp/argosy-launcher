package com.nendo.argosy.ui.screens.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.core.input.SoundType
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.primitives.ActionButton
import com.nendo.argosy.ui.primitives.Overlay
import com.nendo.argosy.ui.screens.home.delegates.ClassicOfferFocus
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.isShortScreen

private const val PREVIEW_SHARE = 1.5f
private const val UPRIGHT_PREVIEW_SHARE = 0.5f

/**
 * Shows the Classic style once, as [preview], and offers to turn it on. Its input goes through
 * [ClassicOfferInputHandler], which the host pushes while it is open.
 */
@Composable
fun ClassicOfferModal(
    focus: ClassicOfferFocus,
    onAnswer: (accepted: Boolean) -> Unit,
    preview: @Composable (Modifier) -> Unit
) {
    val screenWidth = LocalConfiguration.current.screenWidthDp
    val screenHeight = LocalConfiguration.current.screenHeightDp
    val stacked = screenWidth < ComponentDefaults.InputTour.narrowScreenWidthDp
    val short = isShortScreen()
    val widthRatio = if (short || stacked) {
        ComponentDefaults.InputTour.fillRatioShort
    } else {
        ComponentDefaults.InputTour.widthRatioWide
    }
    Overlay(onDismiss = { onAnswer(false) }, maxWidth = (screenWidth * widthRatio).dp) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(if (short) Dimens.spacingMd else Dimens.spacingXl),
            verticalArrangement = Arrangement.spacedBy(if (short) Dimens.spacingSm else Dimens.spacingLg)
        ) {
            if (stacked) {
                preview(
                    Modifier
                        .fillMaxWidth(if (screenHeight > screenWidth) UPRIGHT_PREVIEW_SHARE else 1f)
                        .align(Alignment.CenterHorizontally)
                )
                OfferText()
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Dimens.spacingXl),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    preview(Modifier.weight(PREVIEW_SHARE))
                    OfferText(Modifier.weight(1f))
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Dimens.spacingSm, Alignment.End)
            ) {
                ActionButton(
                    label = stringResource(R.string.classic_offer_decline),
                    onClick = { onAnswer(false) },
                    focused = focus == ClassicOfferFocus.DECLINE,
                    icon = Icons.Default.Close
                )
                ActionButton(
                    label = stringResource(R.string.classic_offer_accept),
                    onClick = { onAnswer(true) },
                    focused = focus == ClassicOfferFocus.ACCEPT,
                    primary = true,
                    icon = Icons.Default.Check
                )
            }
        }
    }
}

@Composable
private fun OfferText(modifier: Modifier = Modifier) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Dimens.spacingSm)) {
        Text(
            text = stringResource(R.string.classic_offer_eyebrow).uppercase(),
            style = type.groupHeader,
            color = theme.accentInk
        )
        Text(text = stringResource(R.string.classic_offer_title), style = type.screenTitle, color = theme.textPrimary)
        Text(text = stringResource(R.string.classic_offer_body), style = type.body, color = theme.textPrimary)
        Text(text = stringResource(R.string.classic_offer_note), style = type.body, color = theme.textSecondary)
    }
}

/**
 * The offer's gamepad input. It claims every button, so nothing reaches Home under it.
 */
class ClassicOfferInputHandler(
    private val focus: () -> ClassicOfferFocus?,
    private val onFocus: (ClassicOfferFocus) -> Unit,
    private val onAnswer: (accepted: Boolean) -> Unit
) : InputHandler {
    override fun onLeft(): InputResult = moveTo(ClassicOfferFocus.DECLINE)

    override fun onRight(): InputResult = moveTo(ClassicOfferFocus.ACCEPT)

    override fun onConfirm(): InputResult {
        onAnswer(focus() == ClassicOfferFocus.ACCEPT)
        return InputResult.HANDLED
    }

    override fun onBack(): InputResult {
        onAnswer(false)
        return InputResult.handled(SoundType.CLOSE_MODAL)
    }

    override fun onUp(): InputResult = InputResult.HANDLED
    override fun onDown(): InputResult = InputResult.HANDLED
    override fun onMenu(): InputResult = InputResult.HANDLED
    override fun onSecondaryAction(): InputResult = InputResult.HANDLED
    override fun onContextMenu(): InputResult = InputResult.HANDLED
    override fun onPrevSection(): InputResult = InputResult.HANDLED
    override fun onNextSection(): InputResult = InputResult.HANDLED
    override fun onPrevTrigger(): InputResult = InputResult.HANDLED
    override fun onNextTrigger(): InputResult = InputResult.HANDLED
    override fun onSelect(): InputResult = InputResult.HANDLED
    override fun onLongSelect(): InputResult = InputResult.HANDLED
    override fun onLeftStickClick(): InputResult = InputResult.HANDLED
    override fun onRightStickClick(): InputResult = InputResult.HANDLED
    override fun onLongConfirm(): InputResult = InputResult.HANDLED

    private fun moveTo(next: ClassicOfferFocus): InputResult {
        if (focus() == next) return InputResult.handled(SoundType.BOUNDARY)
        onFocus(next)
        return InputResult.HANDLED
    }
}
