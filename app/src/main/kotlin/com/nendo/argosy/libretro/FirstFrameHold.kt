package com.nendo.argosy.libretro

import android.view.View
import android.view.ViewTreeObserver

/**
 * Keeps this window from drawing its first frame until [ready], so what was on screen before stays.
 */
fun View.holdDrawingUntil(ready: () -> Boolean) {
    viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
        override fun onPreDraw(): Boolean {
            if (!ready()) return false
            viewTreeObserver.removeOnPreDrawListener(this)
            return true
        }
    })
}
