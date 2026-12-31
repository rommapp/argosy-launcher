package com.nendo.argosy.debugtools.retro

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nendo.argosy.R
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

data class TrialRow(val name: String, val help: String, val choices: List<String>, val chosen: Int)

val TRIAL_ROWS = listOf(
    TrialRow("Home Layout", "Changes how Home looks. 16-bit changes the look of the whole app.", listOf("Columns", "16-bit"), 1),
    TrialRow("Accent From", "Console and Cover follow the selected game.", listOf("My Color", "Console", "Cover"), 0),
    TrialRow("Cover Colors", "How many colors each cover is drawn with. Fewer looks older.", listOf("16", "48", "All"), 1),
    TrialRow("Scanlines", "Dark lines across the screen, like an old TV.", listOf("On", "Off"), 1),
    TrialRow("Console Shell", "Match Game changes the frame with the selected game.", listOf("Match Game", "Always One"), 0),
    TrialRow("Haptic Feedback", "Vibrates as you move through menus.", listOf("On", "Off"), 0),
    TrialRow("Button Icons", "How buttons are drawn on screen.", listOf("Position", "Letters", "Shapes"), 1),
    TrialRow("Reduced Motion", "Turns off most movement.", listOf("On", "Off"), 1)
)

private val sections = listOf("Theme", "Presentation", "Interface", "Controller", "Audio", "Displays", "Built-in", "Saves", "Trophies", "About")

@Composable
fun BoxScope.SettingsTrial(focused: Int) {
    Backdrop()
    Column(Modifier.offset(16.dp, 42.dp).size(142.dp, 202.dp).pixelWindow().padding(start = 26.dp, top = 9.dp)) {
        sections.forEachIndexed { index, name ->
            PixelText(name, PixelFont.BODY, if (index == 1) RetroColors.white else RetroColors.text, Modifier.padding(bottom = 2.dp), RetroColors.shadow)
        }
    }
    Column(Modifier.offset(166.dp, 42.dp).size(458.dp, 202.dp).pixelWindow().padding(horizontal = 16.dp, vertical = 9.dp)) {
        PixelText("PRESENTATION", PixelFont.LABEL, RetroColors.gold, shadow = RetroColors.shadow)
        Spacer(Modifier.height(8.dp))
        TRIAL_ROWS.forEachIndexed { index, row -> SettingRow(row, index == focused) }
    }
    Column(Modifier.offset(16.dp, 248.dp).size(608.dp, 70.dp).pixelWindow().padding(start = 14.dp, top = 6.dp)) {
        PixelText(TRIAL_ROWS[focused].name, PixelFont.BODY, RetroColors.gold, shadow = RetroColors.shadow)
        PixelText(TRIAL_ROWS[focused].help, PixelFont.BODY, RetroColors.white, shadow = RetroColors.shadow)
    }
    Shell("SETTINGS")
}

@Composable
private fun SettingRow(row: TrialRow, focused: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(21.dp)
            .drawBehind {
                if (focused) pixelRound(0, 1, (size.width / density).toInt(), 19, 3, RetroColors.focus)
            }
            .padding(start = 8.dp, top = 2.dp, end = 8.dp)
    ) {
        PixelText(row.name, PixelFont.BODY, if (focused) RetroColors.white else RetroColors.text, shadow = RetroColors.shadow)
        Spacer(Modifier.weight(1f))
        row.choices.forEachIndexed { index, choice ->
            Spacer(Modifier.width(12.dp))
            PixelText(choice, PixelFont.BODY, if (index == row.chosen) RetroColors.gold else RetroColors.dim, shadow = RetroColors.shadow)
        }
    }
}

@Composable
fun BoxScope.CoversTrial(covers: List<PixelCover>, focused: Int, fills: Int) {
    Backdrop()
    val position = remember { Animatable(0f) }
    LaunchedEffect(focused) { position.animateTo(focused.toFloat(), tween(MOVE_MS)) }
    val fill = remember { Animatable(1f) }
    LaunchedEffect(fills) {
        if (fills > 0) {
            fill.snapTo(0f)
            fill.animateTo(1f, tween(FILL_MS, easing = LinearEasing))
        }
    }
    Box(
        Modifier.fillMaxSize().drawBehind {
            covers.indices
                .filter { abs(it - position.value) < 4 }
                .sortedByDescending { abs(it - position.value) }
                .forEach { index -> card(covers[index], index - position.value, index == focused, fill.value) }
        }
    )
    PixelText("${focused + 1} OF ${covers.size}", PixelFont.LABEL, RetroColors.white, Modifier.align(Alignment.TopCenter).padding(top = 60.dp))
    Shell("HOME")
}

private fun DrawScope.card(cover: PixelCover, distance: Float, focused: Boolean, fill: Float) {
    val near = 1 - abs(distance).coerceAtMost(1f)
    val width = 150 + (near * 14).roundToInt()
    val height = 158 + (near * 14).roundToInt()
    val x = (320 + distance * 170 + sign(distance) * (1 - near) * 6 - width / 2f).roundToInt()
    val y = 190 - height / 2
    pixelRound(x + 3, y + 4, width, height, 4, Color.Black.copy(alpha = 0.55f))
    pixelRound(x, y, width, height, 4, if (focused) RetroColors.ring else RetroColors.shellLow)
    pixelRound(x + 3, y + 3, width - 6, height - 6, 3, if (focused) RetroColors.focus else RetroColors.shellDark)
    val left = x + (width - cover.color.width) / 2
    val top = y + 6 + (height - 28 - cover.color.height) / 2
    pixelRect(left - 1, top - 1, cover.color.width + 2, cover.color.height + 2, Color.Black)
    if (focused && fill < 1f) filling(cover, left, top, fill) else image(cover, false, left, top, 0, 0, cover.color.width, cover.color.height)
}

private fun DrawScope.image(cover: PixelCover, grey: Boolean, left: Int, top: Int, x: Int, y: Int, width: Int, height: Int) {
    if (width <= 0 || height <= 0) return
    val step = density.roundToInt()
    drawImage(
        image = if (grey) cover.grey else cover.color,
        srcOffset = IntOffset(x, y),
        srcSize = IntSize(width, height),
        dstOffset = IntOffset((left + x) * step, (top + y) * step),
        dstSize = IntSize(width * step, height * step),
        filterQuality = FilterQuality.None
    )
}

private fun DrawScope.filling(cover: PixelCover, left: Int, top: Int, fill: Float) {
    val step = density.roundToInt()
    val cell = PixelCover.CELL
    val height = cover.color.height
    val airborne = (cover.order.size * AIRBORNE).toInt()
    val at = fill * (cover.order.size + airborne) - airborne
    val landed = at.toInt().coerceAtLeast(0)
    val heights = IntArray(cover.columns)
    image(cover, true, left, top, 0, 0, cover.color.width, height)
    for (index in 0 until landed) heights[cover.order[index]]++
    heights.forEachIndexed { column, count ->
        val x = column * cell
        val y = (height - count * cell).coerceAtLeast(0)
        image(cover, false, left, top, x, y, minOf(cell, cover.color.width - x), height - y)
    }
    for (index in landed until minOf(cover.order.size, (at + airborne).toInt())) {
        val column = cover.order[index]
        val x = column * cell
        val y = height - (++heights[column]) * cell
        val fall = 1 - (index - at) / airborne
        if (y < 0 || fall <= 0 || x + cell > cover.color.width) continue
        drawImage(
            image = cover.color,
            srcOffset = IntOffset(x, y),
            srcSize = IntSize(cell, cell),
            dstOffset = IntOffset((left + x) * step, (top + (fall * fall * y / cell).roundToInt() * cell) * step),
            dstSize = IntSize(cell * step, cell * step),
            filterQuality = FilterQuality.None
        )
    }
}

@Composable
fun BoxScope.TextTrial() {
    val sample = "Pokemon Crystal Version, 3h 9m played. Quick Save."
    Column(Modifier.fillMaxSize().padding(start = 24.dp, top = 24.dp)) {
        PixelText("Ours, sharp edges", PixelFont.LABEL, RetroColors.gold)
        PixelText(sample, PixelFont.BODY, RetroColors.white)
        PixelText("Super Mario World", PixelFont.HEADLINE, RetroColors.white, Modifier.padding(top = 8.dp))
        PixelText("Settings  Library  Music", PixelFont.TITLE, RetroColors.white, Modifier.padding(top = 8.dp))
        PixelText("FINAL FANTASY V ADVANCE", PixelFont.LABEL, RetroColors.white, Modifier.padding(top = 8.dp, bottom = 24.dp))
        PixelText("Ours, smooth edges", PixelFont.LABEL, RetroColors.gold)
        PixelText(sample, PixelFont.BODY, RetroColors.white, smooth = true)
        PixelText("Super Mario World", PixelFont.HEADLINE, RetroColors.white, Modifier.padding(top = 8.dp, bottom = 24.dp), smooth = true)
        PixelText("Android's own text", PixelFont.LABEL, RetroColors.gold)
        Text(sample, color = RetroColors.white, style = TextStyle(fontFamily = FontFamily(Font(R.font.pixel_body)), fontSize = (56f / 3f).sp))
        Text("Super Mario World", color = RetroColors.white, style = TextStyle(fontFamily = FontFamily(Font(R.font.pixel_title)), fontSize = 16.sp))
    }
}

@Composable
private fun BoxScope.Backdrop() {
    var time by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { while (true) withFrameMillis { time = it } }
    Box(
        Modifier.matchParentSize().drawBehind {
            val shift = (time / DRIFT_MS_PER_PIXEL % TILE).toInt()
            for (y in -TILE until GRID_HEIGHT step TILE) for (x in -TILE until SCREEN_WIDTH step TILE) {
                pixelRound(x + TILE - shift, y + shift, 24, 24, 4, Color(0xFF2C2358))
                pixelRound(x + TILE - shift + 5, y + shift + 5, 14, 14, 3, RetroColors.ground)
            }
        }
    )
}

@Composable
private fun BoxScope.Shell(title: String) {
    Box(
        Modifier.matchParentSize().drawBehind {
            pixelRect(0, 0, SCREEN_WIDTH, 34, RetroColors.shell)
            pixelRect(0, 0, SCREEN_WIDTH, 2, RetroColors.shellLight)
            pixelRect(0, 32, SCREEN_WIDTH, 2, RetroColors.shellDark)
            pixelRect(0, 322, SCREEN_WIDTH, 38, RetroColors.shell)
            pixelRect(0, 322, SCREEN_WIDTH, 2, RetroColors.shellLight)
            pixelRect(0, 356, SCREEN_WIDTH, 4, RetroColors.shellLow)
            pixelRound(24, 8, 108, 17, 3, RetroColors.shellDark)
        }
    )
    PixelText(title, PixelFont.LABEL, RetroColors.white, Modifier.offset(34.dp, 12.dp), RetroColors.shadow)
    PixelText("ARGOSY", PixelFont.HEADLINE, RetroColors.shellDark, Modifier.align(Alignment.TopCenter).padding(top = 330.dp))
}

private const val MOVE_MS = 220
private const val FILL_MS = 2_000
private const val AIRBORNE = 0.18f
private const val TILE = 32
private const val DRIFT_MS_PER_PIXEL = 33
