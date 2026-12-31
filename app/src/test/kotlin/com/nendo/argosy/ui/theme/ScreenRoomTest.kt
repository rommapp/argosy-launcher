package com.nendo.argosy.ui.theme

import com.nendo.argosy.data.preferences.ScreenRoom
import com.nendo.argosy.data.preferences.UiScaleStep
import com.nendo.argosy.domain.model.HomeLayoutKind
import com.nendo.argosy.domain.model.HomeLayoutSettings
import org.junit.Assert.assertEquals
import org.junit.Test

class ScreenRoomTest {

    private class Screen(val name: String, val width: Int, val height: Int, val ydpi: Float, val densityDpi: Int) {
        val room get() = ScreenRoom(largestUiScaleStep(width, height, ydpi, densityDpi))
    }

    private val tiny = listOf(
        Screen("RG Rotate", 720, 720, 295f, 240),
        Screen("3.5in 640x480", 640, 480, 229f, 229),
        Screen("3.5in 480x640", 480, 640, 229f, 229),
        Screen("3.5in 960x720", 960, 720, 343f, 343)
    )

    private val others = listOf(
        Screen("4.5in 1280x960", 1280, 960, 356f, 356),
        Screen("5in 1280x720", 1280, 720, 294f, 294),
        Screen("3.92in 1240x1080", 1240, 1080, 419f, 419),
        Screen("6in 1920x1080", 1920, 1080, 367f, 367),
        Screen("6in 1080x1920", 1080, 1920, 367f, 367)
    )

    private val grids = listOf(HomeLayoutKind.AUTO_GRID, HomeLayoutKind.CUSTOM_GRID)

    private fun stored(kind: HomeLayoutKind) = HomeLayoutSettings(selected = kind)

    @Test
    fun `a tiny screen offers every scale up to Large, and the grids alone`() {
        tiny.forEach { screen ->
            assertEquals(screen.name, UiScaleStep.LARGE, screen.room.largestUiScale)
            HomeLayoutKind.entries.forEach { kind ->
                val shown = stored(kind).onScreen(screen.room.fitsEveryHomeLayout)
                assertEquals(screen.name, grids, shown.offeredKinds)
                assertEquals(screen.name, if (kind in grids) kind else HomeLayoutKind.AUTO_GRID, shown.selected)
            }
        }
    }

    @Test
    fun `every other screen offers every scale and every layout`() {
        others.forEach { screen ->
            assertEquals(screen.name, UiScaleStep.EXTRA_LARGE, screen.room.largestUiScale)
            HomeLayoutKind.entries.forEach { kind ->
                val shown = stored(kind).onScreen(screen.room.fitsEveryHomeLayout)
                assertEquals(screen.name, HomeLayoutKind.entries - HomeLayoutKind.RETRO, shown.offeredKinds)
                assertEquals(screen.name, kind, shown.selected)
            }
        }
    }

    @Test
    fun `a layout saved on a tiny screen survives and returns on a bigger one`() {
        tiny.forEach { screen ->
            HomeLayoutKind.entries.forEach { kind ->
                val saved = stored(kind).onScreen(screen.room.fitsEveryHomeLayout).toJson()
                val elsewhere = HomeLayoutSettings.fromJson(saved).onScreen(others.first().room.fitsEveryHomeLayout)
                assertEquals(screen.name, kind, elsewhere.selected)
            }
        }
    }

    @Test
    fun `every offered step is drawn larger than the one before, down from the largest`() {
        (tiny + others).forEach { screen ->
            val scales = UiScaleStep.upTo(screen.room.largestUiScale).filter { it >= UiScaleStep.DEFAULT }
                .map { canvasPxPerUnit(screen.width, screen.height, screen.ydpi, screen.densityDpi, it) }
            assertEquals(screen.name, scales.distinct().sorted(), scales)
        }
    }

    @Test
    fun `a step past the largest draws at the largest`() {
        tiny.forEach { screen ->
            assertEquals(
                screen.name,
                canvasPxPerUnit(screen.width, screen.height, screen.ydpi, screen.densityDpi, UiScaleStep.LARGE),
                canvasPxPerUnit(screen.width, screen.height, screen.ydpi, screen.densityDpi, UiScaleStep.EXTRA_LARGE),
                0f
            )
        }
    }

    @Test
    fun `Default is offered however small the screen is`() {
        assertEquals(UiScaleStep.DEFAULT, largestUiScaleStep(320, 240, 300f, 300))
    }
}
