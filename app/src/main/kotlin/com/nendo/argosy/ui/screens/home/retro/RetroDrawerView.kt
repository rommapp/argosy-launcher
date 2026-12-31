package com.nendo.argosy.ui.screens.home.retro

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nendo.argosy.R
import com.nendo.argosy.ui.common.savechannel.snapshot.label
import com.nendo.argosy.ui.retro.LocalPixelLines
import com.nendo.argosy.ui.retro.LocalRetroAccent
import com.nendo.argosy.ui.retro.PixelBevel
import com.nendo.argosy.ui.retro.PixelCoverSize
import com.nendo.argosy.ui.retro.PixelFont
import com.nendo.argosy.ui.retro.PixelLines
import com.nendo.argosy.ui.retro.PixelMark
import com.nendo.argosy.ui.retro.RetroColors
import com.nendo.argosy.ui.retro.RetroSkin
import com.nendo.argosy.ui.retro.pixelBevel
import com.nendo.argosy.ui.retro.pixelCover
import com.nendo.argosy.ui.retro.pixelMark
import com.nendo.argosy.ui.retro.pixelRect
import com.nendo.argosy.ui.retro.pixelRound
import com.nendo.argosy.ui.retro.pixelWidth
import com.nendo.argosy.ui.retro.rememberRetroPulse
import com.nendo.argosy.util.formatRelativeTimeShort
import kotlin.math.roundToInt

const val RETRO_DRAWER_HEIGHT = 117

private const val EDGE = 8
private const val WIDEST = 624
private const val BODY_TOP = 20
private const val BODY_HEIGHT = 86
private const val SLOT_PITCH = 116
private const val SLOT_LEFT = 28
private const val SLOT_TOP = 24
private const val METER_TOP = 109
private const val METER_PITCH = 13
private const val HEAD_TOP = 4
private const val HEAD_HEIGHT = 14
private const val FACTS_ROOM = 156
private const val FACT_PITCH = 18

/**
 * One picture of the drawer. [lead] and [trail] are the two ends of the line under it, and [tag] a
 * word in its corner, in the warning color when it [warns].
 */
data class RetroSlot(
    val key: String,
    val picture: String?,
    val lead: String = "",
    val trail: String = "",
    val tag: String? = null,
    val warns: Boolean = false,
    val isPinned: Boolean = false
)

/**
 * The drawer's words: [title] on the left, [name] in the middle, [note] on the right, and [message]
 * in place of the pictures when there are none. [facts] stand beside them.
 */
data class RetroDrawerText(
    val title: String,
    val name: String,
    val note: String = "",
    val message: String? = null,
    val facts: List<Pair<String, String>> = emptyList(),
    val turns: Boolean = false
)

/**
 * The drawer itself, [RETRO_DRAWER_HEIGHT] grid pixels tall.
 */
@Composable
fun RetroDrawerView(
    slots: List<RetroSlot>,
    index: Int,
    text: RetroDrawerText,
    covers: RetroCovers,
    skin: RetroSkin,
    onTap: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val lines = LocalPixelLines.current
    val accent = LocalRetroAccent.current
    val pulse = rememberRetroPulse(accent, active = true)
    val currentOnTap by rememberUpdatedState(onTap)
    val shown = { width: Int -> shownSlots(slots.size, index, width, hasFacts(width, text)) }
    LaunchedEffect(covers, slots, index) {
        slots.subList((index - 5).coerceAtLeast(0), (index + 6).coerceAtMost(slots.size))
            .forEach { slot -> slot.picture?.let { covers.preparePicture(it, PixelCoverSize.SLOT) } }
    }
    Canvas(
        modifier
            .fillMaxWidth()
            .height(RETRO_DRAWER_HEIGHT.dp)
            .graphicsLayer()
            .pointerInput(slots, index, text) {
                detectTapGestures { at ->
                    val width = drawerWidth((size.width / density).roundToInt())
                    val x = (at.x / density).roundToInt() - ((size.width / density).roundToInt() - width) / 2 - SLOT_LEFT
                    val range = shown(width)
                    (range.first + x.floorDiv(SLOT_PITCH)).takeIf { it in range }?.let(currentOnTap)
                }
            }
    ) {
        val width = drawerWidth(pixelWidth)
        val left = (pixelWidth - width) / 2
        frame(left, width, skin)
        head(left, width, text, lines, skin)
        val range = shown(width)
        range.forEach { place ->
            val x = left + SLOT_LEFT + (place - range.first) * SLOT_PITCH
            val rim = if (place == index) pulse() else if (slots[place].isPinned) RetroColors.signal else skin.low
            pixelRound(x - 3, BODY_TOP + 1, SLOT_WIDTH + 6, BODY_HEIGHT - 2, 3, rim)
            slot(slots[place], x, place == index, covers, lines)
        }
        if (range.first > 0) pixelMark(PixelMark.LEFT, left + 6, 60, RetroColors.signal)
        if (range.last < slots.lastIndex) {
            pixelMark(PixelMark.RIGHT, left + SLOT_LEFT + range.count() * SLOT_PITCH - 8, 60, RetroColors.signal)
        }
        if (hasFacts(width, text)) facts(left + width - FACTS_ROOM + 8, left + width - 14, text.facts, lines)
        text.message?.let { message ->
            val line = lines.fitting(message, PixelFont.BODY, width - 2 * SLOT_LEFT - if (hasFacts(width, text)) FACTS_ROOM else 0)
            val room = if (hasFacts(width, text)) width - FACTS_ROOM else width
            line.drawShadowed(this, left + (room - line.width) / 2, BODY_TOP + 34, RetroColors.white)
        }
        if (slots.isNotEmpty() && text.facts.isEmpty()) places(slots, index, left + width / 2)
    }
}

private val SLOT_WIDTH = PixelCoverSize.SLOT.width
private val SLOT_HEIGHT = PixelCoverSize.SLOT.height

private fun drawerWidth(screen: Int): Int = minOf(WIDEST, screen - 2 * EDGE)

private fun hasFacts(width: Int, text: RetroDrawerText): Boolean = text.facts.isNotEmpty() && width >= 2 * FACTS_ROOM + SLOT_PITCH

private fun shownSlots(count: Int, index: Int, width: Int, facts: Boolean): IntRange {
    val room = (width - 2 * SLOT_LEFT + SLOT_PITCH - SLOT_WIDTH - if (facts) FACTS_ROOM - SLOT_LEFT else 0) / SLOT_PITCH
    val fits = minOf(count, room.coerceAtLeast(1))
    val first = (index - fits / 2).coerceIn(0, count - fits)
    return first until first + fits
}

private fun DrawScope.frame(left: Int, width: Int, skin: RetroSkin) {
    pixelRound(left, 0, width, RETRO_DRAWER_HEIGHT + 12, 6, skin.ink)
    pixelRound(left + 1, 1, width - 2, RETRO_DRAWER_HEIGHT + 10, 6, skin.bright)
    pixelRound(left + 2, 2, width - 4, RETRO_DRAWER_HEIGHT + 8, 6, skin.shell)
    pixelRect(left + 3, BODY_TOP, width - 6, BODY_HEIGHT, RetroColors.ink)
}

private fun DrawScope.head(left: Int, width: Int, text: RetroDrawerText, lines: PixelLines, skin: RetroSkin) {
    val middle = left + width / 2
    lines.line(text.title, PixelFont.LABEL).drawTo(this, left + 16, HEAD_TOP + 2, skin.ink)
    val note = lines.line(text.note, PixelFont.LABEL)
    note.drawTo(this, left + width - 16 - note.width, HEAD_TOP + 2, skin.ink)
    val name = lines.fitting(text.name, PixelFont.LABEL, width / 3)
    val box = name.width + 26
    val well = PixelBevel(high = skin.ink, face = skin.ink, low = skin.bright, edge = skin.ink, corner = 3)
    pixelBevel(middle - box / 2, HEAD_TOP, box, HEAD_HEIGHT, well)
    name.drawTo(this, middle - name.width / 2, HEAD_TOP + 2, RetroColors.white)
    if (text.turns) {
        pixelMark(PixelMark.LEFT, middle - box / 2 - 9, HEAD_TOP + 4, skin.ink, shadow = false)
        pixelMark(PixelMark.RIGHT, middle + box / 2 + 6, HEAD_TOP + 4, skin.ink, shadow = false)
    }
}

private fun DrawScope.slot(slot: RetroSlot, x: Int, focused: Boolean, covers: RetroCovers, lines: PixelLines) {
    pixelRect(x, SLOT_TOP, SLOT_WIDTH, SLOT_HEIGHT, RetroColors.card)
    val picture = slot.picture?.let { covers.picture(it, PixelCoverSize.SLOT) }
    if (picture != null) {
        pixelCover(picture, x, SLOT_TOP, grey = false, fill = null)
    } else {
        pixelRound(x + SLOT_WIDTH / 2 - 16, SLOT_TOP + 20, 32, 24, 3, RetroColors.empty)
        pixelRect(x + SLOT_WIDTH / 2 - 12, SLOT_TOP + 24, 24, 16, RetroColors.card)
    }
    if (!focused) pixelRect(x, SLOT_TOP, SLOT_WIDTH, SLOT_HEIGHT, RetroColors.dimmed)
    if (slot.lead.isNotEmpty() || slot.trail.isNotEmpty()) {
        pixelRect(x, SLOT_TOP + SLOT_HEIGHT - 11, SLOT_WIDTH, 11, RetroColors.strip)
        val trail = lines.line(slot.trail, PixelFont.LABEL)
        trail.drawTo(this, x + SLOT_WIDTH - 2 - trail.width, SLOT_TOP + SLOT_HEIGHT - 9, RetroColors.white)
        lines.fitting(slot.lead, PixelFont.LABEL, SLOT_WIDTH - 10 - trail.width)
            .drawTo(this, x + 3, SLOT_TOP + SLOT_HEIGHT - 9, RetroColors.hint)
    }
    if (slot.isPinned) {
        pixelRect(x + 2, SLOT_TOP + 2, 11, 11, RetroColors.well)
        pixelMark(PixelMark.PIN, x + 5, SLOT_TOP + 4, RetroColors.signal, shadow = false)
    }
    slot.tag?.let {
        val tag = lines.line(it, PixelFont.LABEL)
        pixelRect(x + SLOT_WIDTH - tag.width - 4, SLOT_TOP, tag.width + 4, 11, if (slot.warns) RetroColors.signal else RetroColors.tag)
        val ink = if (slot.warns) RetroColors.signalInk else RetroColors.white
        tag.drawTo(this, x + SLOT_WIDTH - tag.width - 2, SLOT_TOP + 2, ink)
    }
}

private fun DrawScope.facts(left: Int, right: Int, facts: List<Pair<String, String>>, lines: PixelLines) {
    facts.forEachIndexed { row, (label, value) ->
        val y = BODY_TOP + 8 + row * FACT_PITCH
        lines.line(label, PixelFont.BODY).drawTo(this, left, y, RetroColors.hint.copy(alpha = 0.7f))
        val line = lines.line(value, PixelFont.BODY)
        line.drawTo(this, right - line.width, y, RetroColors.white)
    }
}

private fun DrawScope.places(slots: List<RetroSlot>, index: Int, middle: Int) {
    val shown = minOf(slots.size, 40)
    val left = middle - shown * METER_PITCH / 2
    clipRect {
        for (place in 0 until shown) {
            val x = left + place * METER_PITCH
            if (place == index) pixelRect(x - 1, METER_TOP - 1, METER_PITCH - 1, 7, RetroColors.white)
            pixelRect(x, METER_TOP, METER_PITCH - 3, 5, if (slots[place].isPinned) RetroColors.signal else RetroColors.empty)
        }
    }
}

@Composable
fun retroSlots(drawer: RetroDrawer): List<RetroSlot> {
    val context = LocalContext.current
    val latest = stringResource(R.string.retro_drawer_latest)
    val here = stringResource(R.string.retro_drawer_in_use)
    if (drawer.page == RetroDrawerPage.PREVIEW) return remember(drawer.shots) { drawer.shots.map { RetroSlot(it, it) } }
    val unsent = stringResource(R.string.retro_drawer_not_synced)
    val thisDevice = stringResource(R.string.retro_drawer_this_device)
    val devices = drawer.saves.saves.map { if (it.cacheId != null) thisDevice else it.device?.label().orEmpty() }
    return remember(drawer.saves.saves, devices, latest, here, unsent) {
        drawer.saves.saves.mapIndexed { index, save ->
            RetroSlot(
                key = save.key,
                picture = save.picture,
                lead = devices[index],
                trail = save.savedAt?.let { formatRelativeTimeShort(context, it) }.orEmpty(),
                tag = when {
                    !save.isOnServer -> unsent
                    save.isActive -> here
                    else -> latest.takeIf { save.isLatest }
                },
                warns = !save.isOnServer,
                isPinned = save.isPinned
            )
        }
    }
}
