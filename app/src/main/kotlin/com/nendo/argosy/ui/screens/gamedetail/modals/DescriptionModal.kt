package com.nendo.argosy.ui.screens.gamedetail.modals

import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nendo.argosy.ui.components.Modal
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.input.ModalInputEffect
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.reducedMotion
import com.nendo.argosy.ui.util.scrollEdgeFade
import kotlinx.coroutines.launch

private const val SCROLL_FRACTION = 0.5f

@Composable
fun DescriptionModal(title: String, description: String, credits: String, onDismiss: () -> Unit) {
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val dismiss by rememberUpdatedState(onDismiss)
    val reduced by rememberUpdatedState(reducedMotion())
    val handler = remember {
        object : InputHandler {
            private fun scrolled(direction: Int): InputResult {
                val step = scroll.viewportSize * SCROLL_FRACTION * direction
                scope.launch { if (reduced) scroll.scrollBy(step) else scroll.animateScrollBy(step) }
                return InputResult.HANDLED
            }

            private fun closed(): InputResult {
                dismiss()
                return InputResult.HANDLED
            }

            override fun onUp(): InputResult = scrolled(-1)
            override fun onDown(): InputResult = scrolled(1)
            override fun onRightStickUp(): InputResult = scrolled(-1)
            override fun onRightStickDown(): InputResult = scrolled(1)
            override fun onLeft(): InputResult = InputResult.HANDLED
            override fun onRight(): InputResult = InputResult.HANDLED
            override fun onConfirm(): InputResult = closed()
            override fun onBack(): InputResult = closed()
            override fun onMenu(): InputResult = InputResult.HANDLED
            override fun onSecondaryAction(): InputResult = InputResult.HANDLED
            override fun onContextMenu(): InputResult = InputResult.HANDLED
            override fun onPrevSection(): InputResult = InputResult.HANDLED
            override fun onNextSection(): InputResult = InputResult.HANDLED
            override fun onPrevTrigger(): InputResult = InputResult.HANDLED
            override fun onNextTrigger(): InputResult = InputResult.HANDLED
        }
    }
    ModalInputEffect(active = true, handler = handler)
    Modal(
        title = title,
        baseWidth = ComponentDefaults.GameDetail.descriptionModalWidthDp.dp,
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .fillMaxWidth()
                .scrollEdgeFade(scroll)
                .verticalScroll(scroll)
                .padding(horizontal = ComponentDefaults.Overlay.modalTitleInsetDp.dp),
            verticalArrangement = Arrangement.spacedBy(Dimens.spacingMd)
        ) {
            val type = LocalArgosyType.current
            val theme = LocalArgosyTheme.current
            Text(text = description, style = type.body, color = theme.textSecondary)
            if (credits.isNotEmpty()) {
                Text(
                    text = credits,
                    style = type.body.copy(fontWeight = FontWeight.SemiBold),
                    color = theme.textPrimary
                )
            }
        }
    }
}
