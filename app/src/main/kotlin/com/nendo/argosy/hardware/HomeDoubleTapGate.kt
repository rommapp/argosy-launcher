package com.nendo.argosy.hardware

/**
 * Lets the second press of a Home double-tap reach the system. A tap Argosy took from an
 * external game arms the gate through [onTakenRelease]; a press starting within [windowMs] of
 * that release passes through untouched, down, repeats and up alike. A hold never arms it, and
 * any press disarms it, so a third press is read as a new first press.
 */
class HomeDoubleTapGate(private val windowMs: Long) {
    private var armedAtMs: Long? = null
    private var passing = false

    fun onDown(isRepeat: Boolean, atMs: Long): Boolean {
        if (isRepeat) return passing
        val armed = armedAtMs
        armedAtMs = null
        passing = armed != null && atMs - armed in 0..windowMs
        return passing
    }

    fun onUp(): Boolean = passing.also { passing = false }

    fun onTakenRelease(atMs: Long, held: Boolean) {
        armedAtMs = if (held) null else atMs
    }

    fun reset() {
        armedAtMs = null
        passing = false
    }
}
