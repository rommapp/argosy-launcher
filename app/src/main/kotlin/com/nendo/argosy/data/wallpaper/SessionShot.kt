package com.nendo.argosy.data.wallpaper

import android.graphics.Bitmap
import com.nendo.argosy.data.emulator.ActiveSession
import java.time.Instant

internal class SessionShot(val gameId: Long, val startTime: Instant, val bitmap: Bitmap) {
    fun belongsTo(session: ActiveSession): Boolean =
        session.gameId == gameId && session.startTime == startTime && !bitmap.isRecycled
}
