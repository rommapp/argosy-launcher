package com.nendo.argosy.hardware.vpad

import android.content.Context
import com.nendo.argosy.padshim.PadShim
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.RootShell
import java.io.File

/**
 * Why [VpadLauncher.start] did not start the parent loop.
 */
enum class VpadStartRefusal { NO_ROOT, NOT_64_BIT, LIBRARY_MISSING, ROOT_FAILED }

/**
 * Starts and stops the root parent loop that runs the gatekeeper daemon. Blocking; call it off the
 * main thread.
 */
object VpadLauncher {
    private const val TAG = "VpadLauncher"

    fun directory(context: Context): File = File(context.filesDir, VpadFiles.DIR)

    /**
     * Writes `launch.env` and `loop.sh` and starts the loop. Returns null once the loop is asked
     * to start; the loop itself reports in `loop.state`.
     */
    fun start(context: Context): VpadStartRefusal? {
        if (!RootShell.isAvailable) return VpadStartRefusal.NO_ROOT
        if (!android.os.Process.is64Bit()) return VpadStartRefusal.NOT_64_BIT
        val library = File(context.applicationInfo.nativeLibraryDir, PadShim.LIBRARY_FILE)
        if (!library.isFile) return VpadStartRefusal.LIBRARY_MISSING
        val dir = directory(context).apply { mkdirs() }
        writeLaunchEnv(context, dir, library)
        val script = File(dir, VpadFiles.LOOP_SCRIPT)
        script.writeText(
            VpadLoopScript.render(dir.absolutePath, context.packageName, context.applicationInfo.uid, context.dataDir.absolutePath)
        )
        script.setReadable(true, false)
        val result = RootShell.run(context, VpadLoopScript.startCommand(script.absolutePath))
        if (result?.succeeded != true) {
            Logger.warn(TAG, "loop start failed | exit=${result?.exitCode} output=${result?.output}")
            return VpadStartRefusal.ROOT_FAILED
        }
        Logger.info(TAG, "loop start requested from ${context.applicationInfo.sourceDir}")
        return null
    }

    /**
     * Rewrites `launch.env` with the installed APK, so the next daemon start runs from it.
     */
    fun refreshLaunchEnv(context: Context) {
        val dir = directory(context)
        if (!dir.isDirectory) return
        writeLaunchEnv(context, dir, File(context.applicationInfo.nativeLibraryDir, PadShim.LIBRARY_FILE))
    }

    /**
     * Asks a daemon still running from an earlier APK to restart onto the installed one, unless
     * [gameLive], since a restart briefly unplugs Argosy P1-P4.
     */
    fun requestRestartIfStale(context: Context, gameLive: Boolean) {
        val dir = directory(context)
        if (!dir.isDirectory) return
        val apk = VpadRestart.target(status(context), context.applicationInfo.sourceDir, gameLive) ?: return
        Logger.info(TAG, "daemon runs from an earlier APK, asking it to restart onto $apk")
        VpadRestart.write(dir, apk)
    }

    fun stop(context: Context): Boolean =
        RootShell.run(context, VpadLoopScript.stopCommand(directory(context).absolutePath, context.packageName))?.succeeded == true

    fun loopState(context: Context): String? =
        runCatching { File(directory(context), VpadFiles.LOOP_STATE).readText().trim() }.getOrNull()

    fun status(context: Context): String? =
        runCatching { File(directory(context), VpadFiles.STATUS).readText() }.getOrNull()

    private fun writeLaunchEnv(context: Context, dir: File, library: File) {
        val env = File(dir, VpadFiles.LAUNCH_ENV)
        val tmp = File(dir, "${VpadFiles.LAUNCH_ENV}.tmp")
        tmp.writeText(
            "APK=${RootShell.quote(context.applicationInfo.sourceDir)}\n" +
                "LIB=${RootShell.quote(library.absolutePath)}\n"
        )
        tmp.setReadable(true, false)
        tmp.renameTo(env)
    }
}
