package com.nendo.argosy.hardware.vpad

import android.content.Context
import com.nendo.argosy.hardware.pad.MutedPadDevices
import com.nendo.argosy.padshim.PadShim
import com.nendo.argosy.util.Logger
import com.nendo.argosy.util.RootShell
import java.io.File

/**
 * Why [VpadLauncher.start] did not start the parent loop.
 */
enum class VpadStartRefusal { NO_ROOT, NOT_64_BIT, LIBRARY_MISSING, ROOT_FAILED }

/**
 * Starts and stops the root parent loop that runs the pad daemon. Blocking; call it off the main
 * thread.
 */
object VpadLauncher {
    private const val TAG = "VpadLauncher"
    private const val APP_PROCESS = "app_process"
    private const val APP_PROCESS_32 = "app_process32"

    private val lock = Any()

    fun directory(context: Context): File = File(context.filesDir, VpadFiles.DIR)

    /**
     * Writes `launch.env` and `loop.sh` and starts the loop, first switching `config.json` to
     * [mode] when given. A loop already running keeps running and restarts its daemon into a new
     * mode. The first start on an install also runs [LegacyPadDriver.retireScript]. Returns null
     * once the loop is asked to start; the loop itself reports in `loop.state`.
     */
    fun start(context: Context, mode: VpadMode? = null): VpadStartRefusal? = synchronized(lock) {
        startLocked(context, mode)?.also { if (it != VpadStartRefusal.NO_ROOT) Logger.info(TAG, "loop not started: $it") }
    }

    private fun startLocked(context: Context, mode: VpadMode?): VpadStartRefusal? {
        if (!RootShell.isAvailable) return VpadStartRefusal.NO_ROOT
        val dir = directory(context).apply { mkdirs() }
        val effective = mode ?: VpadConfig.mode(VpadConfig.read(dir))
        if (effective == VpadMode.GATEKEEPER && !android.os.Process.is64Bit()) return VpadStartRefusal.NOT_64_BIT
        val library = File(context.applicationInfo.nativeLibraryDir, PadShim.LIBRARY_FILE)
        if (!library.isFile) return VpadStartRefusal.LIBRARY_MISSING
        if (mode != null) VpadConfig.writeMode(dir, mode)
        writeLaunchEnv(context, dir, library)
        val script = File(dir, VpadFiles.LOOP_SCRIPT)
        val tmp = File(dir, "${VpadFiles.LOOP_SCRIPT}.tmp")
        tmp.writeText(
            VpadLoopScript.render(
                dir.absolutePath,
                context.packageName,
                context.applicationInfo.uid,
                context.dataDir.absolutePath,
                File(context.filesDir, MutedPadDevices.FILE_NAME).absolutePath
            )
        )
        tmp.setReadable(true, false)
        tmp.renameTo(script)
        val retired = File(dir, VpadFiles.LEGACY_DRIVER_RETIRED)
        val retire = !retired.exists()
        val command = listOfNotNull(
            LegacyPadDriver.retireScript().takeIf { retire },
            VpadLoopScript.startCommand(script.absolutePath)
        ).joinToString("\n")
        val result = RootShell.run(context, command)
        if (result?.succeeded != true) {
            Logger.warn(TAG, "loop start failed | exit=${result?.exitCode} output=${result?.output}")
            return VpadStartRefusal.ROOT_FAILED
        }
        if (retire) runCatching { retired.writeText("") }
        Logger.info(TAG, "loop start requested from ${context.applicationInfo.sourceDir} mode=${effective.token}")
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
     * [gameLive], since a restart briefly unplugs Argosy P1-P4. Clears a request that is over.
     */
    fun requestRestartIfStale(context: Context, gameLive: Boolean) {
        val dir = directory(context)
        if (!dir.isDirectory) return
        val installed = context.applicationInfo.sourceDir
        val status = status(context)
        if (VpadRestart.isOver(VpadConfig.read(dir), status, installed)) {
            Logger.info(TAG, "clearing a restart request that is over")
            VpadRestart.clear(dir)
        }
        val apk = VpadRestart.target(status, installed, gameLive) ?: return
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
        val appProcess = if (android.os.Process.is64Bit()) APP_PROCESS else APP_PROCESS_32
        tmp.writeText(
            "${VpadRestart.apkLine(context.applicationInfo.sourceDir)}\n" +
                "LIB=${RootShell.quote(library.absolutePath)}\n" +
                "APP_PROCESS=$appProcess\n"
        )
        tmp.setReadable(true, false)
        tmp.renameTo(env)
    }
}

/**
 * The root pad driver earlier releases ran as `app_process` [DRIVER_CLASS]. It muted NSO pads
 * through sysfs `inhibited`, which a killed driver leaves set.
 */
object LegacyPadDriver {
    const val DRIVER_CLASS = "com.nendo.argosy.hardware.pad.PadDriverMain"
    private const val LOG_PATH = "/data/local/tmp/paddriver.log"
    private const val SETTLE_SECONDS = 1

    /**
     * Kills every `app_process` running [DRIVER_CLASS], then clears `inhibited` on every input
     * device that still has it set, and removes the driver's log.
     */
    fun retireScript(): String =
        "killed=\n" +
            "for p in /proc/[0-9]*; do\n" +
            "  c=\$(tr '\\000' ' ' < \"\$p/cmdline\" 2>/dev/null)\n" +
            "  case \"\${c%% *}\" in app_process*|*/app_process*) ;; *) continue ;; esac\n" +
            "  case \" \$c \" in *\" $DRIVER_CLASS \"*) kill \"\${p#/proc/}\" && killed=1 ;; esac\n" +
            "done\n" +
            "[ -n \"\$killed\" ] && sleep $SETTLE_SECONDS\n" +
            "for f in /sys/class/input/input*/inhibited; do\n" +
            "  [ \"\$(cat \"\$f\" 2>/dev/null)\" = 1 ] && echo 0 > \"\$f\"\n" +
            "done\n" +
            "rm -f $LOG_PATH"
}
