package com.nendo.argosy.libretro.touch

import android.content.res.Configuration.ORIENTATION_PORTRAIT
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.nendo.argosy.data.preferences.UiScaleStep
import com.nendo.argosy.ui.theme.canvasPxPerUnit

internal class TestPhone(val name: String, val shortPx: Int, val longPx: Int, val dpi: Float, val cutoutPx: Int) {
    private val pxPerUnit = canvasPxPerUnit(shortPx, longPx, dpi, dpi.toInt(), UiScaleStep.DEFAULT)
    val mmPerUnit = pxPerUnit / dpi * 25.4f

    fun screen(orientation: Int): DpSize {
        val short = (shortPx / pxPerUnit).dp
        val long = (longPx / pxPerUnit).dp
        return if (orientation == ORIENTATION_PORTRAIT) DpSize(short, long) else DpSize(long, short)
    }

    fun insets(orientation: Int): DpSize {
        val cutout = (cutoutPx / pxPerUnit).dp
        return if (orientation == ORIENTATION_PORTRAIT) DpSize(0.dp, cutout) else DpSize(cutout, 0.dp)
    }

    fun stage(orientation: Int, sizeScale: Float = 1f): TouchStage =
        TouchStage(fitTouchStage(screen(orientation), insets(orientation), orientation).area, sizeScale)
}

internal val SMALL_PHONES = listOf(
    TestPhone("phone-5.5in", shortPx = 1080, longPx = 1920, dpi = 401f, cutoutPx = 0),
    TestPhone("phone-5.8in", shortPx = 1080, longPx = 2340, dpi = 443f, cutoutPx = 80)
)

internal val DRAWN_PHONES = listOf(
    TestPhone("phone-6.2in", shortPx = 1080, longPx = 2340, dpi = 416f, cutoutPx = 90),
    TestPhone("phone-6.8in", shortPx = 1440, longPx = 3120, dpi = 505f, cutoutPx = 120)
)
