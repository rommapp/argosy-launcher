package com.nendo.argosy.hardware.vpad

import com.nendo.argosy.util.RootShell
import org.json.JSONObject
import java.io.File

/**
 * Moves a running gatekeeper daemon onto the installed APK after an update: the daemon reads
 * `restartFor` from `config.json` and restarts when that is the APK in `launch.env`, which its next
 * start runs from, and it runs from another one.
 */
object VpadRestart {
    const val KEY = "restartFor"
    private const val APK_LINE = "APK="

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
     * The APK [configJson] asks a daemon running from [ownApk] to restart onto, or null. A request
     * for any APK but the one `launch.env` in [dir] names is not one a restart can fulfil.
     */
    fun requested(configJson: String?, ownApk: String, dir: File): String? =
        requestIn(configJson)?.takeIf { it != ownApk && it == nextApk(dir) }

    /**
     * Why a daemon has to start again, and the code it exits with for the loop.
     */
    class Due(val reason: String, val exit: Int)

    /**
     * The restart [configJson] asks of a daemon in [mode] that runs from [ownApk], or null.
     */
    fun due(configJson: String?, ownApk: String, dir: File, mode: VpadMode): Due? {
        requested(configJson, ownApk, dir)?.let { return Due("APK $it", VpadFiles.EXIT_UPDATED) }
        val wanted = VpadConfig.mode(configJson)
        return if (wanted == mode) null else Due("mode ${wanted.token}", VpadFiles.EXIT_RESTART)
    }

    /**
     * Whether [configJson] holds a request that is fulfilled by the daemon in [statusJson], or
     * names an APK other than [installedApk].
     */
    fun isOver(configJson: String?, statusJson: String?, installedApk: String): Boolean {
        val request = requestIn(configJson) ?: return false
        return request != installedApk || statusJson?.let { textIn(it, "apk") } == installedApk
    }

    fun write(dir: File, apk: String) = VpadConfig.update(dir) { VpadConfig.merge(it, ConfigOwner.MAIN, mapOf(KEY to apk)) }

    fun clear(dir: File) = VpadConfig.update(dir) { VpadConfig.merge(it, ConfigOwner.MAIN, mapOf(KEY to null)) }

    fun apkLine(apk: String): String = APK_LINE + RootShell.quote(apk)

    private fun nextApk(dir: File): String? =
        runCatching { File(dir, VpadFiles.LAUNCH_ENV).readLines() }.getOrNull()?.firstOrNull { it.startsWith(APK_LINE) }
            ?.removePrefix(APK_LINE)?.removeSurrounding("'")?.replace("'\\''", "'")

    private fun requestIn(configJson: String?): String? = configJson?.let { textIn(it, KEY) }

    private fun textIn(json: String, key: String): String? =
        runCatching { JSONObject(json).optString(key) }.getOrNull()?.takeIf { it.isNotEmpty() }
}
