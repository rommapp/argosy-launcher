package com.nendo.argosy.ui.components.tuning

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.hardware.ClockLimits
import com.nendo.argosy.hardware.ClockSteps
import com.nendo.argosy.hardware.stepIndexAtOrBelow
import java.util.Locale
import kotlin.math.roundToInt

/**
 * One clock-limit row: the steps it moves along, ascending, in kHz for a CPU group and Hz for the
 * GPU. [cpus] is empty for the GPU row.
 */
data class ClockLimitRow(
    val cpus: List<Int>,
    val steps: List<Int>,
    val index: Int
) {
    val isGpu: Boolean get() = cpus.isEmpty()
    val value: Int get() = steps[index]
    val isStock: Boolean get() = index == steps.lastIndex
    val fraction: Float get() = if (steps.size > 1) index.toFloat() / steps.lastIndex else 1f
}

/**
 * [ClockLimits] for rows holding every CPU group in order and exactly one GPU row.
 */
fun List<ClockLimitRow>.toClockLimits(): ClockLimits =
    ClockLimits(filterNot { it.isGpu }.map { it.value }, first { it.isGpu }.value)

/**
 * These rows with [row] moved to step [index], clamped to its steps; unchanged when [row] is out of
 * range.
 */
fun List<ClockLimitRow>.withLimitIndex(row: Int, index: Int): List<ClockLimitRow> =
    mapIndexed { i, limit -> if (i == row) limit.copy(index = index.coerceIn(limit.steps.indices)) else limit }

/**
 * These rows with [row] moved to the step nearest [fraction] of its track.
 */
fun List<ClockLimitRow>.withLimitFraction(row: Int, fraction: Float): List<ClockLimitRow> {
    val limit = getOrNull(row) ?: return this
    return withLimitIndex(row, (fraction.coerceIn(0f, 1f) * limit.steps.lastIndex).roundToInt())
}

/**
 * These rows with [row] moved [delta] steps, or null when [row] is out of range or already sits
 * at that end of its steps.
 */
fun List<ClockLimitRow>.withLimitStepped(row: Int, delta: Int): List<ClockLimitRow>? {
    val limit = getOrNull(row) ?: return null
    val next = limit.index + delta
    return if (next in limit.steps.indices) withLimitIndex(row, next) else null
}

data class ClockLimitStrings(
    @StringRes val gpu: Int,
    @StringRes val core: Int,
    @StringRes val cores: Int,
    @StringRes val stock: Int,
    @StringRes val mhz: Int,
    @StringRes val ghz: Int
)

private const val KHZ_PER_GHZ = 1_000_000.0
private const val HZ_PER_MHZ = 1_000_000

fun formatGhz(khz: Int, locale: Locale): String = String.format(locale, "%.2f", khz / KHZ_PER_GHZ)

fun gpuMhz(hz: Int): Int = hz / HZ_PER_MHZ

fun cpuLimitRows(cpuMaxKhz: List<Int>, steps: ClockSteps): List<ClockLimitRow> =
    steps.cpuGroups.mapIndexed { i, group ->
        val value = cpuMaxKhz.getOrNull(i) ?: group.stepsKhz.last()
        ClockLimitRow(group.cpus, steps = group.stepsKhz, index = stepIndexAtOrBelow(group.stepsKhz, value))
    }

fun gpuLimitRow(gpuMaxHz: Int, steps: ClockSteps): ClockLimitRow =
    ClockLimitRow(emptyList(), steps = steps.gpuHz, index = stepIndexAtOrBelow(steps.gpuHz, gpuMaxHz))

fun clockLimitRows(cpuMaxKhz: List<Int>, gpuMaxHz: Int, steps: ClockSteps): List<ClockLimitRow> =
    cpuLimitRows(cpuMaxKhz, steps) + gpuLimitRow(gpuMaxHz, steps)

fun joinCpuGhz(resources: Resources, cpuMaxKhz: List<Int>, locale: Locale): String =
    cpuMaxKhz.joinToString(resources.getString(R.string.settings_perf_profiles_summary_separator)) {
        formatGhz(it, locale)
    }

@Composable
fun clockLimitLabel(limit: ClockLimitRow, strings: ClockLimitStrings): String = when {
    limit.isGpu -> stringResource(strings.gpu)
    limit.cpus.size == 1 -> stringResource(strings.core, limit.cpus.first())
    else -> stringResource(strings.cores, limit.cpus.first(), limit.cpus.last())
}

@Composable
fun clockLimitValue(limit: ClockLimitRow, strings: ClockLimitStrings): String = when {
    limit.isStock -> stringResource(strings.stock)
    limit.isGpu -> stringResource(strings.mhz, gpuMhz(limit.value))
    else -> stringResource(strings.ghz, formatGhz(limit.value, Locale.getDefault()))
}
