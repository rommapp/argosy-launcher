package com.nendo.argosy.ui.notification

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.Info
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.progressColor
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.generated.MotionTokens

enum class NotificationSeverity { INFO, SUCCESS, WARNING, ERROR, PROGRESS }

@Composable
fun NotificationSeverity.accentColor(): Color {
    val semantic = LocalArgosyTheme.current
    return when (this) {
        NotificationSeverity.INFO -> semantic.accent
        NotificationSeverity.SUCCESS -> semantic.statusGood
        NotificationSeverity.WARNING -> semantic.statusWarning
        NotificationSeverity.ERROR -> semantic.statusCritical
        NotificationSeverity.PROGRESS -> semantic.progressColor
    }
}

internal val NotificationSeverity.glyph: ImageVector
    get() = when (this) {
        NotificationSeverity.INFO -> Icons.Outlined.Info
        NotificationSeverity.SUCCESS -> Icons.Filled.Check
        NotificationSeverity.WARNING -> Icons.Filled.WarningAmber
        NotificationSeverity.ERROR -> Icons.Filled.ErrorOutline
        NotificationSeverity.PROGRESS -> Icons.Filled.Sync
    }

/**
 * The art a notice with no image, avatar or icon of its own draws: the glyph of its severity.
 */
fun NotificationSeverity.fallbackArt(): NoticeBandArt = NoticeBandArt.Glyph(glyph)

internal fun noticeAlphaSpec(entering: Boolean, reduced: Boolean): FiniteAnimationSpec<Float> = when {
    reduced -> tween(Motion.durationContent)
    entering -> tween(MotionTokens.Tween.noticeFadeMs)
    else -> tween(
        durationMillis = MotionTokens.Tween.noticeFadeMs,
        delayMillis = MotionTokens.Tween.noticeRevealMs - MotionTokens.Tween.noticeFadeMs
    )
}

/**
 * Stands in a notice body for the button glyph the band draws there. Passed as the format argument
 * of a body string that names a button.
 */
const val NOTICE_GLYPH_MARKER = ""
