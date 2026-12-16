package com.nendo.argosy.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.core.game.AchievementUi
import com.nendo.argosy.core.locale.LocaleHelper
import java.text.NumberFormat
import java.util.Locale

private const val PERCENT = 100.0

@Composable
fun AchievementUi.titleText(): String =
    if (isConcealed) stringResource(R.string.gamedetail_achievement_hidden_title) else title

@Composable
fun AchievementUi.descriptionText(): String? =
    if (isConcealed) stringResource(R.string.gamedetail_achievement_hidden_hint) else description?.takeIf { it.isNotBlank() }

/**
 * The share of players who have a Steam achievement, or the points of a RetroAchievements one.
 */
@Composable
fun AchievementUi.worthText(): String? {
    val locale = LocaleHelper.effectiveLocale(LocalContext.current)
    return globalPercent?.let { playerShareText(it, locale) }
        ?: points?.let { pluralStringResource(R.plurals.gamedetail_achievement_strip_points, it, it) }
}

/**
 * [percent], from 0 to 100, with one decimal in [locale]'s own notation.
 */
fun playerShareText(percent: Float, locale: Locale): String =
    NumberFormat.getPercentInstance(locale).apply {
        minimumFractionDigits = 1
        maximumFractionDigits = 1
    }.format(percent / PERCENT)
