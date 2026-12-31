package com.nendo.argosy.ui.screens.music.retro

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nendo.argosy.R
import com.nendo.argosy.ui.retro.LocalPixelLines
import com.nendo.argosy.ui.retro.LocalRetroAccent
import com.nendo.argosy.ui.retro.PixelFont
import com.nendo.argosy.ui.retro.RetroColors
import com.nendo.argosy.ui.retro.rememberRetroPulse
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private const val PAD = 14
private const val MOST_ROWS = 3
private const val BUTTON_GAP = 8
private const val LOADING_SHOWS_AFTER_MS = 400L

internal data class RetroMessage(
    val title: String,
    val body: String? = null,
    val action: String? = null,
    val actionFocused: Boolean = true
)

@Composable
internal fun RetroMusicMessage(message: RetroMessage, modifier: Modifier = Modifier, onAction: () -> Unit = {}) {
    val lines = LocalPixelLines.current
    val accent = LocalRetroAccent.current
    val pulse = rememberRetroPulse(accent, active = message.action != null && message.actionFocused)
    BoxWithConstraints(modifier) {
        val width = maxWidth.value.roundToInt()
        val height = maxHeight.value.roundToInt()
        val room = width - 2 * PAD
        val title = remember(message, room, lines) { lines.wrapped(message.title, PixelFont.BODY, room, MOST_ROWS) }
        val body = remember(message, room, lines) { lines.wrapped(message.body.orEmpty(), PixelFont.BODY, room, MOST_ROWS) }
        val button = remember(message, room, lines) {
            message.action?.let { RetroButtonText(lines.fitting(it, PixelFont.BODY, room - 2 * BUTTON_PAD)) }
        }
        val rows = title.size + body.size
        val top = (height - rows * BODY_ROW - if (button != null) BUTTON_GAP + BUTTON_HEIGHT else 0) / 2
        val buttonTop = top + rows * BODY_ROW + BUTTON_GAP
        val buttonWidth = (button?.width ?: 0) + 2 * BUTTON_PAD
        val buttonLeft = (width - buttonWidth) / 2
        Canvas(
            Modifier.fillMaxSize().retroTaps { x, y ->
                val hit = x in buttonLeft until buttonLeft + buttonWidth && y in buttonTop until buttonTop + BUTTON_HEIGHT
                if (button != null && hit) onAction()
            }
        ) {
            (title + body).forEachIndexed { row, line ->
                val color = if (row < title.size) RetroColors.white else accent.quiet
                line.drawShadowed(this, (width - line.width) / 2, top + row * BODY_ROW, color)
            }
            if (button != null) {
                retroButton(buttonLeft, buttonTop, buttonWidth, button, pulse().takeIf { message.actionFocused }, accent)
            }
        }
    }
}

@Composable
internal fun RetroMusicLoading(modifier: Modifier = Modifier) {
    var takesLong by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(LOADING_SHOWS_AFTER_MS)
        takesLong = true
    }
    RetroMusicMessage(RetroMessage(if (takesLong) stringResource(R.string.retro_music_loading) else ""), modifier)
}
