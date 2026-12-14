package com.nendo.argosy.data.wallpaper

import android.graphics.Bitmap
import android.graphics.Canvas
import com.nendo.argosy.data.preferences.LockScreenStyle

internal interface LibraryPicture {
    val moves: Boolean

    fun draw(canvas: Canvas, seconds: Float)
}

internal class LibraryPlan(
    val coverHeights: List<Int>,
    val compose: (List<Bitmap>) -> LibraryPicture
) {
    companion object {
        fun of(style: LockScreenStyle, width: Int, height: Int): LibraryPlan = when (style) {
            LockScreenStyle.STILL_MOSAIC -> LockScreenArtRenderer.plan(width, height, moves = false)
            LockScreenStyle.MOSAIC -> LockScreenArtRenderer.plan(width, height, moves = true)
            LockScreenStyle.GAME_HALL -> HallLayout(width, height).plan()
        }
    }
}
