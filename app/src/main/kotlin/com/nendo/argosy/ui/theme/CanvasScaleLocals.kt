package com.nendo.argosy.ui.theme

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.nendo.argosy.data.preferences.UiScaleStep
import com.nendo.argosy.ui.components.LocalHostOverlayGlass
import com.nendo.argosy.ui.components.LocalOverlayGlass
import com.nendo.argosy.ui.components.LocalOverlayPortal
import kotlin.math.roundToInt

private const val DP_PER_INCH = 160f

/**
 * The canvas scale in force: the density that makes one dp one canvas unit, the Configuration
 * whose dp sizes are restated in those units, and the largest step the window has room for.
 */
class CanvasScaleState(
    val density: Density,
    val configuration: Configuration,
    val largestStep: UiScaleStep
)

val LocalCanvasScale = staticCompositionLocalOf<CanvasScaleState?> { null }

private class CanvasWindow(
    val widthPx: Int,
    val heightPx: Int,
    val ydpi: Float,
    val densityDpi: Int
)

/**
 * Scales [content] to the reference canvas for the window of the display hosting it.
 *
 * Nested calls for the same window and [step] keep the scale already in force.
 */
@Composable
fun ProvideCanvasScale(step: UiScaleStep, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val inherited = LocalCanvasScale.current
    val scale = remember(context, configuration, step, inherited) {
        val window = readCanvasWindow(context)
        val pxPerUnit = canvasPxPerUnit(
            widthPx = window.widthPx,
            heightPx = window.heightPx,
            ydpi = window.ydpi,
            densityDpi = window.densityDpi,
            step = step
        )
        if (inherited != null && inherited.density.density == pxPerUnit) {
            inherited
        } else {
            CanvasScaleState(
                density = Density(density = pxPerUnit, fontScale = 1f),
                configuration = canvasConfiguration(configuration, window, pxPerUnit),
                largestStep = largestUiScaleStep(window.widthPx, window.heightPx, window.ydpi, window.densityDpi)
            )
        }
    }
    CompositionLocalProvider(
        LocalCanvasScale provides scale,
        LocalDensity provides scale.density,
        LocalConfiguration provides scale.configuration,
        content = content
    )
}

/**
 * Re-applies the canvas scale in force inside a Popup or Dialog, whose own window resets
 * LocalDensity and LocalConfiguration to the system values. Overlays in that window draw in
 * place over the glass of the host that opened it.
 */
@Composable
fun KeepCanvasScale(content: @Composable () -> Unit) {
    val scale = LocalCanvasScale.current
    val glass = LocalHostOverlayGlass.current ?: LocalOverlayGlass.current
    if (scale == null) {
        CompositionLocalProvider(
            LocalOverlayPortal provides null,
            LocalOverlayGlass provides glass,
            content = content
        )
        return
    }
    CompositionLocalProvider(
        LocalDensity provides scale.density,
        LocalConfiguration provides scale.configuration,
        LocalOverlayPortal provides null,
        LocalOverlayGlass provides glass,
        content = content
    )
}

/**
 * A Popup whose content keeps the canvas scale in force.
 */
@Composable
fun CanvasPopup(
    properties: PopupProperties = PopupProperties(),
    onDismissRequest: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Popup(onDismissRequest = onDismissRequest, properties = properties) {
        KeepCanvasScale(content)
    }
}

/**
 * A positioned Popup whose content keeps the canvas scale in force.
 */
@Composable
fun CanvasPopup(
    popupPositionProvider: PopupPositionProvider,
    onDismissRequest: (() -> Unit)? = null,
    properties: PopupProperties = PopupProperties(),
    content: @Composable () -> Unit
) {
    Popup(
        popupPositionProvider = popupPositionProvider,
        onDismissRequest = onDismissRequest,
        properties = properties
    ) {
        KeepCanvasScale(content)
    }
}

private fun canvasConfiguration(source: Configuration, window: CanvasWindow, pxPerUnit: Float): Configuration {
    val sourceDensity = source.densityDpi / DP_PER_INCH
    val shorterSidePx = minOf(window.widthPx, window.heightPx)
    return Configuration(source).apply {
        screenWidthDp = canvasUnitsFor(source.screenWidthDp, sourceDensity, window.widthPx, pxPerUnit)
        screenHeightDp = canvasUnitsFor(source.screenHeightDp, sourceDensity, window.heightPx, pxPerUnit)
        smallestScreenWidthDp =
            canvasUnitsFor(source.smallestScreenWidthDp, sourceDensity, shorterSidePx, pxPerUnit)
        densityDpi = (pxPerUnit * DP_PER_INCH).roundToInt()
    }
}

@Suppress("DEPRECATION")
private fun readCanvasWindow(context: Context): CanvasWindow {
    val resourceMetrics = context.resources.displayMetrics
    val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
    if (windowManager != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val bounds = runCatching { windowManager.currentWindowMetrics.bounds }.getOrNull()
        if (bounds != null && !bounds.isEmpty) {
            return CanvasWindow(bounds.width(), bounds.height(), resourceMetrics.ydpi, resourceMetrics.densityDpi)
        }
    }
    val realMetrics = DisplayMetrics()
    val display = windowManager?.defaultDisplay
    if (display != null) {
        display.getRealMetrics(realMetrics)
        if (realMetrics.widthPixels > 0 && realMetrics.heightPixels > 0) {
            return CanvasWindow(
                realMetrics.widthPixels,
                realMetrics.heightPixels,
                realMetrics.ydpi,
                resourceMetrics.densityDpi
            )
        }
    }
    return CanvasWindow(
        resourceMetrics.widthPixels,
        resourceMetrics.heightPixels,
        resourceMetrics.ydpi,
        resourceMetrics.densityDpi
    )
}
