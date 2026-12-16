package com.nendo.argosy.ui.primitives

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import com.nendo.argosy.ui.theme.generated.ComponentDefaults

/**
 * The two shapes an enum row takes: a sliding pill showing every option, or the current value
 * with a down chevron that opens the full list.
 */
enum class EnumForm { Pill, List }

/**
 * The width class of the surface an enum row sits on. [Narrow] is the quick panel and 4:3
 * layouts.
 */
enum class EnumHost { Wide, Narrow }

/**
 * The width one option takes in a sliding pill, in character widths: its length plus the segment
 * padding, and never less than the minimum segment.
 */
fun pillOptionCost(label: String): Int =
    (label.codePointCount(0, label.length) + ComponentDefaults.Segmented.optionPaddingChars)
        .coerceAtLeast(ComponentDefaults.Segmented.optionMinChars)

fun pillCost(labels: List<String>): Int = labels.sumOf(::pillOptionCost)

fun pillBudget(host: EnumHost): Int = when (host) {
    EnumHost.Wide -> ComponentDefaults.Segmented.budgetCharsWide
    EnumHost.Narrow -> ComponentDefaults.Segmented.budgetCharsNarrow
}

/**
 * The form an enum with these option [labels] takes on [host]. Width decides, not the number of
 * options: the set is a pill while its total cost fits the host's budget, and a list above it.
 */
fun enumForm(labels: List<String>, host: EnumHost = EnumHost.Wide): EnumForm =
    if (pillCost(labels) <= pillBudget(host)) EnumForm.Pill else EnumForm.List

/**
 * A counter a host bumps each time Confirm lands on its focused row. The focused enum row in
 * list form opens its list on a bump; a pill and every other row ignore it.
 */
val LocalFocusedEnumPickerToken = compositionLocalOf { 0 }

/**
 * Runs [onOpen] when [LocalFocusedEnumPickerToken] is bumped while this row holds focus and
 * [canOpen] is true. A bump made before the row was composed is ignored.
 */
@Composable
fun FocusedEnumPickerRequest(isFocused: Boolean, canOpen: Boolean, onOpen: () -> Unit) {
    val token = LocalFocusedEnumPickerToken.current
    var consumedToken by remember { mutableIntStateOf(token) }
    val open by rememberUpdatedState(onOpen)
    LaunchedEffect(token) {
        if (canOpen && isFocused && token > consumedToken) open()
        consumedToken = token
    }
}
