package com.nendo.argosy.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.nendo.argosy.ui.theme.backdrop.BackdropRole
import com.nendo.argosy.ui.theme.backdrop.surfaceBackdrop

/**
 * The theme backdrop filling this box, recorded as the screen sample that glass surfaces under
 * [LocalFrostedBackdrop] blur. Draw it before the screen content and keep that content out of it.
 */
@Composable
fun BoxScope.ScreenBackdropLayer(role: BackdropRole, modifier: Modifier = Modifier) {
    val backdrop = LocalFrostedBackdrop.current
    Box(
        modifier = modifier
            .matchParentSize()
            .then(if (backdrop != null) Modifier.frostedBackdropSource(backdrop) else Modifier)
            .surfaceBackdrop(role)
    )
}
