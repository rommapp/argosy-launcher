package com.nendo.argosy.ui.components.keyboard

import com.nendo.argosy.data.preferences.SystemKeyboardSize
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import com.nendo.argosy.ui.theme.generated.DimensionTokens
import kotlin.math.floor

enum class KeyboardPlacement { DOCKED, HALF_SCREEN, FULL_SCREEN }

val SystemKeyboardSize.placement: KeyboardPlacement
    get() = when (this) {
        SystemKeyboardSize.COMFORT -> KeyboardPlacement.DOCKED
        SystemKeyboardSize.HALF_SCREEN -> KeyboardPlacement.HALF_SCREEN
        SystemKeyboardSize.FULL_SCREEN -> KeyboardPlacement.FULL_SCREEN
    }

data class KeyboardSizing(
    val placement: KeyboardPlacement,
    val compact: Boolean,
    val keyHeightDp: Float,
    val echoHeightDp: Float,
    val sheetHeightDp: Float,
    val sheetWidthDp: Float,
    val paddingDp: Float,
    val gapDp: Float
)

/**
 * Sizes the sheet for the [requested] placement. A docked or half-screen sheet that cannot fit
 * its rows at the minimum key height falls back to full screen; a half-screen sheet reports
 * [KeyboardPlacement.DOCKED], since it draws as a docked sheet with taller keys.
 */
fun keyboardSizing(windowWidthDp: Float, windowHeightDp: Float, requested: KeyboardPlacement): KeyboardSizing {
    val tokens = ComponentDefaults.ControllerKeyboard
    val rows = tokens.sizingRowCount
    val gap = DimensionTokens.Spacing.Xs.base.toFloat()
    val minKey = tokens.keyHeightMinDp.toFloat()
    val rowHeight = DimensionTokens.Layout.menuRowHeight.toFloat()
    val rowHeightLg = DimensionTokens.Layout.menuRowHeightLg.toFloat()
    val compact = windowHeightDp <= tokens.compactMaxWindowHeightDp
    if (requested != KeyboardPlacement.FULL_SCREEN) {
        val half = requested == KeyboardPlacement.HALF_SCREEN
        val echo = if (compact) rowHeight else rowHeightLg
        val padding = (if (compact) DimensionTokens.Spacing.Xs.base else DimensionTokens.Spacing.Sm.base).toFloat()
        val chrome = echo + padding * 3 + gap * (rows - 1)
        val targetPercent = if (half) tokens.halfScreenHeightPercent else tokens.sheetTargetHeightPercent
        val maxPercent = if (half) tokens.halfScreenHeightPercent else tokens.sheetMaxHeightPercent
        val maxKey = if (half) tokens.halfScreenKeyHeightMaxDp.toFloat() else rowHeight
        val target = windowHeightDp * targetPercent / 100f
        val key = floor((target - chrome) / rows).coerceIn(minKey, maxKey)
        val sheet = chrome + rows * key
        if (sheet <= windowHeightDp * maxPercent / 100f) {
            return KeyboardSizing(
                placement = KeyboardPlacement.DOCKED,
                compact = compact,
                keyHeightDp = key,
                echoHeightDp = echo,
                sheetHeightDp = sheet,
                sheetWidthDp = windowWidthDp,
                paddingDp = padding,
                gapDp = gap
            )
        }
    }
    val padding = DimensionTokens.Spacing.Sm.base.toFloat()
    val fixed = padding * 3 + gap * (rows - 1)
    val echoMax = rowHeightLg + (tokens.echoFullMaxLines - 1) * tokens.echoFullExtraLineDp
    val key = floor((windowHeightDp - echoMax - fixed) / rows)
        .coerceIn(minKey, tokens.fullScreenKeyHeightMaxDp.toFloat())
    val echo = (windowHeightDp - fixed - rows * key).coerceAtLeast(0f)
    return KeyboardSizing(
        placement = KeyboardPlacement.FULL_SCREEN,
        compact = false,
        keyHeightDp = key,
        echoHeightDp = echo,
        sheetHeightDp = windowHeightDp,
        sheetWidthDp = windowWidthDp,
        paddingDp = padding,
        gapDp = gap
    )
}
