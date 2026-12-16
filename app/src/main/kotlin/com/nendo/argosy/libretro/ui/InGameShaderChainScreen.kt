package com.nendo.argosy.libretro.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import com.nendo.argosy.libretro.shader.ShaderChainManager
import com.nendo.argosy.ui.components.Scrim
import com.nendo.argosy.ui.components.rememberOverlayDepth
import com.nendo.argosy.ui.input.InputHandler
import com.nendo.argosy.ui.input.InputResult
import com.nendo.argosy.ui.primitives.OverlayLift
import com.nendo.argosy.ui.primitives.OverlayPanel
import com.nendo.argosy.ui.screens.settings.sections.ShaderStackSection
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.gripReserveBottomInset
import com.nendo.argosy.ui.theme.overlayDim

@Composable
fun InGameShaderChainScreen(
    manager: ShaderChainManager,
    onDismiss: () -> Unit
): InputHandler {
    val currentOnDismiss = rememberUpdatedState(onDismiss)

    val inputHandler = remember(manager) {
        val chain = manager.chainInputHandler
        object : InputHandler by chain {
            override fun onBack(): InputResult {
                val result = chain.onBack()
                if (result.handled) return result
                currentOnDismiss.value()
                return InputResult.HANDLED
            }
        }
    }

    val depth = rememberOverlayDepth()
    Scrim(
        color = overlayDim(LocalArgosyTheme.current.isDark, depth),
        depth = depth,
        modifier = Modifier
            .fillMaxSize()
            .focusProperties { canFocus = false },
        contentAlignment = Alignment.Center
    ) {
        OverlayPanel(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = gripReserveBottomInset())
                .padding(Dimens.spacingLg)
                .focusProperties { canFocus = false },
            shape = RoundedCornerShape(Dimens.radiusContainer),
            lift = OverlayLift.Modal
        ) {
            ShaderStackSection(
                manager = manager,
                onBack = { currentOnDismiss.value() }
            )
        }
    }

    return inputHandler
}
