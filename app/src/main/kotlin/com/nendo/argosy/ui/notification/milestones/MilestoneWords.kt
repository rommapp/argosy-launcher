package com.nendo.argosy.ui.notification.milestones

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.core.os.ConfigurationCompat
import com.nendo.argosy.R
import com.nendo.argosy.core.notification.MilestoneNotice
import com.nendo.argosy.ui.common.fact
import com.nendo.argosy.ui.common.milestoneName
import com.nendo.argosy.ui.components.milestones.rememberMilestoneColors
import com.nendo.argosy.ui.theme.LocalArgosyTheme
import com.nendo.argosy.ui.theme.LocalArgosyType
import com.nendo.argosy.ui.theme.Motion
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.min

private val Tokens = ComponentDefaults.Milestone
private val Band = ComponentDefaults.NoticeBand

private const val MOST_BEHIND = 4
private const val MOST_BEHIND_SHORT = 2
private const val MOST_BEHIND_PILE = 3
private const val RESIZE_MS = 250
private const val SHRINK_DELAY_MS = 120
private const val NEXT_LINE_DELAY_MS = 100
private const val NEXT_LINE_MS = 160
private const val LAST_LINE_MS = 120

internal data class MilestoneLine(val title: String, val subtitle: String?, val tally: String?, val fromMs: Int)

internal data class BandLayout(
    val fit: MilestoneRowFit,
    val pitch: Int,
    val lines: List<MilestoneLine>,
    val earlyWidth: Float,
    val lastWidth: Float,
    val resizeAtMs: Int
) {
    fun widthAt(elapsedMs: Float, isStill: Boolean): Float = when {
        lastWidth == earlyWidth || elapsedMs < resizeAtMs -> earlyWidth
        isStill -> lastWidth
        else -> earlyWidth + (lastWidth - earlyWidth) *
            Motion.standardEase.transform(progress(elapsedMs, resizeAtMs, RESIZE_MS))
    }
}

@Composable
internal fun rememberBandLayout(notice: MilestoneNotice, timeline: MilestoneTimeline, form: BandForm): BandLayout {
    val count = notice.items.size
    val named = if (timeline.namesFirst) notice.items.take(timeline.starts.size) else emptyList()
    val names = notice.items.map { milestoneName(it.key, it.name) }
    val facts = named.map { it.fact() }
    val tallies = named.indices.map { stringResource(R.string.milestone_notice_tally, it + 1, count) }
    val total = pluralStringResource(R.plurals.milestone_notice_count, count, count)
    val closingNote = when {
        notice.isIntroduction -> stringResource(R.string.milestone_notice_introduction)
        !timeline.namesFirst -> null
        count == 2 -> stringResource(R.string.milestone_notice_two, names[0], names[1])
        form.inGame && count > timeline.starts.size ->
            pluralStringResource(R.plurals.milestone_notice_more, count - 1, names[0], count - 1)
        else -> null
    }
    val measure = rememberLineWidth()
    val bandRoom = milestoneBandRoom()

    return remember(notice, timeline, form, names, facts, bandRoom, measure) {
        val pitch = when {
            form.isPile -> Tokens.noticePilePitchDp
            form.isNarrow -> Tokens.noticePitchNarrowDp
            else -> Tokens.noticePitchDp
        }
        val room = { behind: Int -> bandRoom - Tokens.noticeMedalDp - pitch * behind }
        val most = min(
            timeline.icons - 1,
            when {
                form.isPile -> MOST_BEHIND_PILE
                form.isNarrow || form.inGame -> MOST_BEHIND_SHORT
                else -> MOST_BEHIND
            }
        )
        fun namedLines(showsTally: Boolean) = named.indices.map { index ->
            MilestoneLine(names[index], facts[index], tallies[index].takeIf { showsTally && count > 1 }, timeline.starts[index])
        }
        val fit = if (named.isEmpty()) {
            MilestoneRowFit(most, showsTally = false)
        } else {
            fitMilestoneRow(
                most = most,
                fewest = if (form.isPile) most else min(1, most),
                widthWithTally = namedLines(showsTally = true).maxOf(measure),
                widthWithout = namedLines(showsTally = false).maxOf(measure),
                room = room
            )
        }
        val limit = room(fit.behind)
        val closing = timeline.closingAt?.let { closingAt ->
            val note = closingNote?.takeIf { measure(MilestoneLine(it, null, null, 0)) <= limit || notice.isIntroduction }
            MilestoneLine(total, note, null, closingAt)
        }
        val lines = namedLines(fit.showsTally) + listOfNotNull(closing)
        val widths = lines.map { min(limit, measure(it)) }
        val closes = closing != null && lines.size > 1
        val early = if (closes) widths.dropLast(1).max() else widths.max()
        val last = if (closes) widths.last() else early
        BandLayout(
            fit = fit,
            pitch = pitch,
            lines = lines,
            earlyWidth = early,
            lastWidth = last,
            resizeAtMs = (timeline.closingAt ?: timeline.totalMs) + if (last < early) SHRINK_DELAY_MS else 0
        )
    }
}

@Composable
private fun rememberLineWidth(): (MilestoneLine) -> Float {
    val measurer = rememberTextMeasurer()
    val type = LocalArgosyType.current
    val density = LocalDensity.current.density
    val locale = currentLocale()
    return remember(measurer, type, density, locale) {
        { line ->
            fun widthOf(text: String, style: TextStyle) = ceil(measurer.measure(text, style, maxLines = 1).size.width / density) + 1f
            val title = widthOf(line.title.uppercase(locale), type.groupHeader)
            val tally = line.tally?.let { Tokens.noticeTallyGapDp + widthOf(it, type.caption) } ?: 0f
            maxOf(title + tally, line.subtitle?.let { widthOf(it, type.caption) } ?: 0f)
        }
    }
}

@Composable
private fun currentLocale(): Locale = ConfigurationCompat.getLocales(LocalConfiguration.current)[0] ?: Locale.getDefault()

@Composable
internal fun MilestoneWords(
    layout: BandLayout,
    clock: State<Float>,
    isStill: Boolean,
    edgeSign: Float,
    barLeft: () -> Float
) {
    val accent = rememberMilestoneColors().accent
    val current by remember(layout, clock) {
        derivedStateOf { layout.lines.indexOfLast { clock.value >= it.fromMs }.coerceAtLeast(0) }
    }
    val width by remember(layout, clock, isStill) { derivedStateOf { layout.widthAt(clock.value, isStill) } }
    Box(
        modifier = Modifier
            .layout { measurable, constraints ->
                val widthPx = width.dp.roundToPx()
                val placeable = measurable.measure(Constraints.fixed(widthPx, constraints.constrainHeightTo(Band.textHeightDp.dp.roundToPx())))
                layout(widthPx, placeable.height) { placeable.place(0, 0) }
            }
            .drawBehind {
                if (isStill) return@drawBehind
                val bar = Band.barHeightDp.dp.toPx()
                val y = size.height + Band.barGapDp.dp.toPx() + bar / 2f
                drawLine(accent.copy(alpha = Band.barTrackAlpha), Offset(0f, y), Offset(size.width, y), bar)
                val left = size.width * barLeft()
                val from = if (edgeSign > 0f) 0f else size.width - left
                if (left > 0f) drawLine(accent, Offset(from, y), Offset(from + left, y), bar)
            }
    ) {
        listOf(current - 1, current).filter { it >= 0 }.forEach { index ->
            val line = layout.lines[index]
            key(index) {
                WordsLine(
                    line = line,
                    modifier = Modifier.graphicsLayer {
                        val since = clock.value - layout.lines[current].fromMs
                        alpha = when {
                            index < current -> 1f - progress(since, 0, LAST_LINE_MS)
                            current == 0 -> 1f
                            else -> progress(since, NEXT_LINE_DELAY_MS, NEXT_LINE_MS)
                        }
                    }
                )
            }
        }
    }
}

private fun Constraints.constrainHeightTo(height: Int): Int = height.coerceIn(minHeight, maxHeight)

@Composable
private fun WordsLine(line: MilestoneLine, modifier: Modifier) {
    val theme = LocalArgosyTheme.current
    val type = LocalArgosyType.current
    Column(modifier = modifier.fillMaxSize().height(Band.textHeightDp.dp), verticalArrangement = Arrangement.Center) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Tokens.noticeTallyGapDp.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = line.title.uppercase(currentLocale()),
                style = type.groupHeader,
                color = theme.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (line.tally != null) {
                Text(text = line.tally, style = type.caption, color = theme.textSecondary, maxLines = 1, softWrap = false)
            }
        }
        if (line.subtitle != null) {
            Text(
                text = line.subtitle,
                style = type.caption,
                color = theme.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
