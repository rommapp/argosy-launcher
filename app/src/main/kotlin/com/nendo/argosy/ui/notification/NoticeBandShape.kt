package com.nendo.argosy.ui.notification

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.nendo.argosy.data.preferences.NoticeCorner
import com.nendo.argosy.ui.theme.Dimens

/**
 * A notice's ground: round at its inner end and flat at the screen edge of [corner], where it runs
 * on past the edge so its outline has no line there.
 */
data class NoticeBandShape(val corner: NoticeCorner) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val past = with(density) { Dimens.borderThin.toPx() } * 2
        val round = CornerRadius(size.height / 2)
        return Outline.Rounded(
            if (corner.edgeSign(layoutDirection) < 0f) {
                RoundRect(-past, 0f, size.width, size.height, topRightCornerRadius = round, bottomRightCornerRadius = round)
            } else {
                RoundRect(0f, 0f, size.width + past, size.height, topLeftCornerRadius = round, bottomLeftCornerRadius = round)
            }
        )
    }
}
