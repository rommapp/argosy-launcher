package com.nendo.argosy.data.netplay

import com.nendo.argosy.util.Logger
import com.swordfish.libretrodroid.GLRetroView
import kotlin.math.abs

internal class NetplayStates(private val retroView: GLRetroView, private val tag: String) {
    private var saveLoggedAt = -QUIET_FRAMES
    private var loadLoggedAt = -QUIET_FRAMES

    fun save(frame: Long): ByteArray? {
        val result = runCatching { retroView.serializeState() }
        val state = result.getOrNull()
        if (state != null && state.isNotEmpty()) return state
        if (abs(frame - saveLoggedAt) >= QUIET_FRAMES) {
            saveLoggedAt = frame
            Logger.warn(tag, "couldn't save the state at frame $frame", result.exceptionOrNull())
        }
        return null
    }

    fun load(state: ByteArray, frame: Long): Boolean {
        val result = runCatching { retroView.unserializeState(state) }
        if (result.getOrDefault(false)) return true
        if (abs(frame - loadLoggedAt) >= QUIET_FRAMES) {
            loadLoggedAt = frame
            Logger.warn(tag, "couldn't load the state of frame $frame", result.exceptionOrNull())
        }
        return false
    }

    companion object {
        const val QUIET_FRAMES = 600L
    }
}
