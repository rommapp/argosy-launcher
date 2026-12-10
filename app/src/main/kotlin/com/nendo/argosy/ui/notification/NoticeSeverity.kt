package com.nendo.argosy.ui.notification

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.progressColor
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.generated.MotionTokens

enum class NotificationSeverity { INFO, SUCCESS, WARNING, ERROR, PROGRESS }

@Composable
fun NotificationSeverity.accentColor(): Color {
    val semantic = LocalArgosyTheme.current
    return when (this) {
        NotificationSeverity.INFO -> MaterialTheme.colorScheme.primary
        NotificationSeverity.SUCCESS -> semantic.statusGood
        NotificationSeverity.WARNING -> semantic.statusWarning
        NotificationSeverity.ERROR -> semantic.statusCritical
        NotificationSeverity.PROGRESS -> semantic.progressColor
    }
}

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
