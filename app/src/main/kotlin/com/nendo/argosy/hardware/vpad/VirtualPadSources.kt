package com.nendo.argosy.hardware.vpad

import android.os.FileObserver
import android.view.InputDevice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File

/**
 * The physical pad the gatekeeper daemon has seated behind an Argosy Pn, as `status.json` names
 * it.
 */
data class VirtualPadSource(
    val vendorId: Int,
    val productId: Int,
    val name: String,
    val isBuiltIn: Boolean
)

/**
 * The physical pad behind each Argosy P1..P4, keyed by player number, read from the daemon's
 * `status.json` and followed as it changes. Empty while no daemon is running.
 */
object VirtualPadSources {
    private const val WATCHED_EVENTS = FileObserver.CLOSE_WRITE or FileObserver.MOVED_TO or
        FileObserver.DELETE or FileObserver.CREATE

    private val _sources = MutableStateFlow<Map<Int, VirtualPadSource>>(emptyMap())
    val sources: StateFlow<Map<Int, VirtualPadSource>> = _sources.asStateFlow()

    @Volatile
    private var observer: FileObserver? = null

    /**
     * Loads `status.json` from [filesDir]'s vpad folder and follows its changes. Blocking; call it
     * off the main thread, once per process.
     */
    fun watch(filesDir: File) {
        if (observer != null) return
        val directory = File(filesDir, VpadFiles.DIR).apply { mkdirs() }
        val file = File(directory, VpadFiles.STATUS)
        @Suppress("DEPRECATION")
        val watcher = object : FileObserver(directory.absolutePath, WATCHED_EVENTS) {
            override fun onEvent(event: Int, path: String?) {
                if (path == VpadFiles.STATUS) reload(file)
            }
        }
        watcher.startWatching()
        observer = watcher
        reload(file)
    }

    /**
     * The physical pad seated behind [device] when it is an Argosy Pn, else null.
     */
    fun sourceOf(device: InputDevice): VirtualPadSource? {
        if (device.vendorId != VirtualPadLayout.VENDOR_ID) return null
        if (device.productId !in 1..VirtualPadLayout.PAD_COUNT) return null
        return _sources.value[device.productId]
    }

    internal fun parse(json: String): Map<Int, VirtualPadSource> {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return emptyMap()
        if (root.optString("state") != VpadState.RUNNING) return emptyMap()
        val pads = root.optJSONArray("pads") ?: return emptyMap()
        return (0 until pads.length()).mapNotNull { index ->
            val pad = pads.optJSONObject(index) ?: return@mapNotNull null
            val player = pad.optInt("player")
            if (player !in 1..VirtualPadLayout.PAD_COUNT) return@mapNotNull null
            val ids = pad.optString("controllerId").split(':')
            val vendor = ids.getOrNull(0)?.toIntOrNull() ?: return@mapNotNull null
            val product = ids.getOrNull(1)?.toIntOrNull() ?: return@mapNotNull null
            player to VirtualPadSource(vendor, product, pad.optString("name"), pad.optBoolean("builtIn"))
        }.toMap()
    }

    @Synchronized
    private fun reload(file: File) {
        _sources.value = runCatching { parse(file.readText()) }.getOrDefault(emptyMap())
    }
}
