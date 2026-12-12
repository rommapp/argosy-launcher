package com.nendo.argosy.ui.common

import android.content.res.Resources
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.core.os.ConfigurationCompat
import java.util.Locale

private val UNGROUPED_INTEGER = Regex("""%(\d+\$)?d""")

internal fun groupIntegerPlaceholders(pattern: String): String = pattern.replace(UNGROUPED_INTEGER, "%$1,d")

/**
 * A plural whose integers print with the locale's digit grouping, "3,033 games". Takes the
 * arguments of `pluralStringResource`.
 */
@Composable
@ReadOnlyComposable
fun groupedPluralResource(@PluralsRes id: Int, count: Int, vararg formatArgs: Any): String {
    val resources = localResources()
    return resources.formatGrouped(resources.getQuantityText(id, count), formatArgs)
}

/**
 * A string whose integers print with the locale's digit grouping, "1,300 of 3,033". Takes the
 * arguments of `stringResource`.
 */
@Composable
@ReadOnlyComposable
fun groupedStringResource(@StringRes id: Int, vararg formatArgs: Any): String {
    val resources = localResources()
    return resources.formatGrouped(resources.getText(id), formatArgs)
}

/**
 * [value] alone with the locale's digit grouping, "1,022".
 */
@Composable
@ReadOnlyComposable
fun groupedCount(value: Int): String = localResources().groupedCount(value)

/**
 * [value] with the locale's digit grouping, outside composition.
 */
fun Resources.groupedCount(value: Int): String = String.format(primaryLocale(), "%,d", value)

@Composable
@ReadOnlyComposable
private fun localResources(): Resources {
    LocalConfiguration.current
    return LocalContext.current.resources
}

private fun Resources.primaryLocale(): Locale =
    ConfigurationCompat.getLocales(configuration)[0] ?: Locale.getDefault()

private fun Resources.formatGrouped(pattern: CharSequence, formatArgs: Array<out Any>): String =
    String.format(primaryLocale(), groupIntegerPlaceholders(pattern.toString()), *formatArgs)
