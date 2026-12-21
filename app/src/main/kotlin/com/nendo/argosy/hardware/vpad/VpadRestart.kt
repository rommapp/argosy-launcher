package com.nendo.argosy.hardware.vpad

import org.json.JSONObject
import java.io.File

/**
 * Moves a running gatekeeper daemon onto the installed APK after an update: the daemon reads
 * `restartFor` from `config.json` and restarts when it runs from any other APK.
 */
object VpadRestart {
    const val KEY = "restartFor"

    /**
     * The APK to ask the daemon in [statusJson] to restart onto, or null when it already runs
     * from [installedApk], is not running, or a game is live and would lose its pads.
     */
    fun target(statusJson: String?, installedApk: String, gameLive: Boolean): String? {
        if (gameLive || statusJson == null) return null
        val status = runCatching { JSONObject(statusJson) }.getOrNull() ?: return null
        if (status.optString("state") != VpadState.RUNNING) return null
        val running = status.optString("apk")
        if (running.isEmpty() || running == installedApk) return null
        return installedApk
    }

    /**
     * The APK [configJson] asks a daemon running from [ownApk] to restart onto, or null.
     */
    fun requested(configJson: String?, ownApk: String): String? {
        if (configJson == null) return null
        val wanted = runCatching { JSONObject(configJson).optString(KEY) }.getOrNull().orEmpty()
        return wanted.takeIf { it.isNotEmpty() && it != ownApk }
    }

    fun write(dir: File, apk: String) {
        val config = File(dir, VpadFiles.CONFIG)
        val current = runCatching { JSONObject(config.readText()) }.getOrNull() ?: JSONObject().put("schema", 1)
        if (current.optString(KEY) == apk) return
        val tmp = File(dir, "${VpadFiles.CONFIG}.tmp")
        tmp.writeText(current.put(KEY, apk).toString())
        tmp.setReadable(true, false)
        tmp.renameTo(config)
    }
}
