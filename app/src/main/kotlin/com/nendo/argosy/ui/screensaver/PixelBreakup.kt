package com.nendo.argosy.ui.screensaver

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.IntSize
import com.nendo.argosy.ui.retro.pixelStep
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.ceil

private val BLOCKS = listOf(2, 4, 8, 12, 20, 32)
private const val BLOCK_MS = 66L
private const val SETTLE_MS = 300L
private const val FRAMES_TO_RECORD = 2

/**
 * Breaks whatever [Modifier.brokenUpBy] is on into ever larger pixels, and puts it back together as
 * something else.
 */
@Stable
class PixelBreakup internal constructor(private val layer: GraphicsLayer) {
    private var isRecording by mutableStateOf(false)
    internal var blocks by mutableStateOf<ImageBitmap?>(null)
        private set

    /**
     * Runs the whole change, with [change] called while nothing can be made out.
     */
    suspend fun run(change: () -> Unit) {
        isRecording = true
        try {
            val before = picture()
            for (size in BLOCKS) show(before, size)
            change()
            delay(SETTLE_MS)
            val after = picture()
            for (size in BLOCKS.asReversed()) show(after, size)
        } finally {
            blocks = null
            isRecording = false
        }
    }

    private suspend fun picture(): Bitmap {
        repeat(FRAMES_TO_RECORD) { withFrameNanos { } }
        val shot = layer.toImageBitmap().asAndroidBitmap()
        return withContext(Dispatchers.Default) { shot.copy(Bitmap.Config.ARGB_8888, false) }
    }

    private suspend fun show(picture: Bitmap, size: Int) {
        val side = size * pixelStep(picture.width, picture.height)
        blocks = withContext(Dispatchers.Default) {
            val columns = ceil(picture.width / side.toFloat()).toInt().coerceAtLeast(1)
            val rows = ceil(picture.height / side.toFloat()).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(picture, columns, rows, true).asImageBitmap()
        }
        delay(BLOCK_MS)
    }

    internal fun Modifier.recorded(): Modifier = drawWithContent {
        if (!isRecording) {
            drawContent()
            return@drawWithContent
        }
        layer.record { this@drawWithContent.drawContent() }
        drawLayer(layer)
    }
}

@Composable
fun rememberPixelBreakup(): PixelBreakup {
    val layer = rememberGraphicsLayer()
    return remember(layer) { PixelBreakup(layer) }
}

fun Modifier.brokenUpBy(breakup: PixelBreakup): Modifier = with(breakup) { this@brokenUpBy.recorded() }

@Composable
fun PixelBlocks(breakup: PixelBreakup) {
    val blocks = breakup.blocks ?: return
    Canvas(Modifier.fillMaxSize()) {
        drawImage(
            image = blocks,
            dstSize = IntSize(size.width.toInt(), size.height.toInt()),
            filterQuality = FilterQuality.None
        )
    }
}
