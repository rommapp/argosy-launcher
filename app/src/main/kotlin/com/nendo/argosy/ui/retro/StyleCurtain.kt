package com.nendo.argosy.ui.retro

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.nendo.argosy.domain.model.AppStyle
import com.nendo.argosy.ui.theme.PixelLook
import com.nendo.argosy.ui.theme.reducedMotion
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

private const val SHUT_MS = 200
private const val LONGEST_CHANGE_MS = 1_200L
private const val SETTLE_MS = 160L

/**
 * The black halves that shut over the whole app while its style changes.
 */
object StyleCurtain {
    internal val shut = MutableStateFlow(false)
    private val turn = Mutex()

    /**
     * Shuts, runs [change], which moves the app to [style], and opens once the new look is drawn.
     * It does nothing while another change is under way.
     */
    suspend fun changeTo(style: AppStyle, change: suspend () -> Unit) {
        if (!turn.tryLock()) return
        withContext(NonCancellable) {
            try {
                shut.value = true
                delay(SHUT_MS.toLong())
                change()
                withTimeoutOrNull(LONGEST_CHANGE_MS) {
                    snapshotFlow { PixelLook.isOn }.first { it == (style == AppStyle.CLASSIC) }
                    delay(SETTLE_MS)
                }
            } finally {
                shut.value = false
                turn.unlock()
            }
        }
    }
}

/**
 * What is drawn over everything else in the app: the scanlines, and the halves of [StyleCurtain].
 */
@Composable
fun PixelTopLayer() {
    PixelScanlines()
    CurtainHalves()
}

@Composable
private fun CurtainHalves() {
    val shut by StyleCurtain.shut.collectAsState()
    val closed by animateFloatAsState(
        targetValue = if (shut && !reducedMotion()) 1f else 0f,
        animationSpec = tween(SHUT_MS, easing = FastOutSlowInEasing),
        label = "style-curtain"
    )
    if (closed == 0f) return
    Canvas(Modifier.fillMaxSize()) {
        inPixels(pixelStep(size.width.roundToInt(), size.height.roundToInt())) {
            val rows = wipeRows(pixelHeight + 1, closed)
            pixelRect(0, 0, pixelWidth + 1, rows, Color.Black)
            pixelRect(0, pixelHeight + 1 - rows, pixelWidth + 1, rows, Color.Black)
        }
    }
}
