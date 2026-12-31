package com.nendo.argosy.ui.primitives

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpSize
import com.nendo.argosy.ui.retro.pixelated
import com.nendo.argosy.ui.theme.Dimens
import com.nendo.argosy.ui.theme.PixelLook

/**
 * The app's icon. It is Material's, drawn in whole pixels while the 16-bit look is on.
 */
@Composable
fun Icon(
    imageVector: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current
) = Icon(rememberVectorPainter(imageVector), contentDescription, modifier, tint)

@Composable
fun Icon(
    painter: Painter,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current
) {
    if (!PixelLook.isOn) {
        androidx.compose.material3.Icon(painter, contentDescription, modifier, tint)
        return
    }
    val spoken = if (contentDescription == null) {
        Modifier
    } else {
        Modifier.semantics {
            this.contentDescription = contentDescription
            role = Role.Image
        }
    }
    val natural = natural(painter)
    Box(modifier.then(spoken).defaultMinSize(natural.width, natural.height).pixelated(painter, tint))
}

@Composable
private fun natural(painter: Painter): DpSize {
    val size = painter.intrinsicSize
    if (!size.isSpecified || size.width.isInfinite() || size.height.isInfinite()) return DpSize(Dimens.iconMd, Dimens.iconMd)
    return with(LocalDensity.current) { size.toDpSize() }
}
