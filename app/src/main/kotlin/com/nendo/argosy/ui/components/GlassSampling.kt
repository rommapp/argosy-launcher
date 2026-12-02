package com.nendo.argosy.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.IntSize
import com.nendo.argosy.ui.theme.LocalSurfaceMaterials
import com.nendo.argosy.ui.theme.ResolvedSurfaceMaterial
import com.nendo.argosy.ui.theme.generated.ComponentDefaults
import kotlin.math.ceil

private const val MILLIS_PER_SECOND = 1000L

internal fun glassSampleSize(width: Float, height: Float, downscale: Float): IntSize {
    val factor = downscale.coerceAtLeast(1f)
    return IntSize(
        ceil(width / factor).toInt().coerceAtLeast(1),
        ceil(height / factor).toInt().coerceAtLeast(1)
    )
}

internal fun glassSampleRadius(radiusPx: Float, downscale: Float): Float =
    radiusPx / downscale.coerceAtLeast(1f)

internal fun glassFrameIntervalMs(maxHz: Int): Long =
    if (maxHz <= 0) 0L else MILLIS_PER_SECOND / maxHz

internal fun admitsGlassFrame(lastShownMs: Long, nowMs: Long, intervalMs: Long): Boolean =
    nowMs - lastShownMs >= intervalMs

@Composable
fun glassThrottleIntervalMs(): Long =
    if (LocalSurfaceMaterials.current.material == ResolvedSurfaceMaterial.GLASS) {
        glassFrameIntervalMs(ComponentDefaults.SurfaceMaterial.glassMaxBlurHz)
    } else {
        0L
    }
