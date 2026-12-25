package com.nendo.argosy.hardware

import android.os.Build
import android.os.IBinder
import android.os.Process
import android.os.ResultReceiver
import android.os.SystemClock
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import android.system.StructPollfd
import android.util.Log
import androidx.annotation.RequiresApi
import java.io.FileDescriptor
import java.lang.reflect.InvocationTargetException
import kotlin.system.exitProcess

/**
 * Entry point of the root screen reader, run through `app_process` with Argosy's APK on the class
 * path. Writes [ScreenColorFrames] of one display to a pipe whenever they change, and puts the LED
 * settings [LedSettingPipe] sends back into Android's settings. Ends when Argosy closes either pipe.
 * Arguments are the display to read, the path of the color pipe and the path of the setting pipe.
 */
object ScreenColorMain {

    private const val TAG = "ScreenColorMain"
    private const val FAILURES_ALLOWED = 20
    private const val INTERVAL_MS = 1000L / ScreenColorFrames.FRAMES_PER_SECOND

    @JvmStatic
    fun main(args: Array<String>) {
        val finished = runCatching {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && run(args[0].toInt(), args[1], args[2])
        }.onFailure { Log.w(TAG, "screen reader failed", causeOf(it)) }.getOrDefault(false)
        exitProcess(if (finished) 0 else 1)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun run(displayId: Int, colorPath: String, settingPath: String): Boolean {
        val settings = Os.open(settingPath, OsConstants.O_RDONLY or OsConstants.O_NONBLOCK, 0)
        val colors = Os.open(colorPath, OsConstants.O_WRONLY or OsConstants.O_NONBLOCK, 0)
        Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
        val pictures = DisplayPictures.of(displayId)
        var last: ByteArray? = null
        var failures = 0
        while (hasReader(colors)) {
            val nextAt = SystemClock.uptimeMillis() + INTERVAL_MS
            val frame = pictures.take()?.let { picture ->
                val (left, right) = ScreenColorExtractor.extract(picture)
                picture.recycle()
                ScreenColorFrames.encode(left, right)
            }
            if (frame == null) {
                if (++failures > FAILURES_ALLOWED) return false
            } else {
                failures = 0
                if (!frame.contentEquals(last) && send(colors, frame)) last = frame
            }
            if (!putSettingsUntil(nextAt, settings)) return true
        }
        return true
    }

    private fun hasReader(pipe: FileDescriptor): Boolean {
        val poll = StructPollfd().apply { fd = pipe }
        Os.poll(arrayOf(poll), 0)
        return poll.revents.toInt() and OsConstants.POLLERR == 0
    }

    private fun send(pipe: FileDescriptor, frame: ByteArray): Boolean = try {
        Os.write(pipe, frame, 0, frame.size) == frame.size
    } catch (e: ErrnoException) {
        if (e.errno != OsConstants.EAGAIN && e.errno != OsConstants.EPIPE) throw e
        false
    }

    private fun putSettingsUntil(deadline: Long, pipe: FileDescriptor): Boolean {
        val bytes = ByteArray(READ_SIZE)
        val poll = StructPollfd().apply {
            fd = pipe
            events = OsConstants.POLLIN.toShort()
        }
        while (true) {
            val left = deadline - SystemClock.uptimeMillis()
            if (left <= 0) return true
            Os.poll(arrayOf(poll), left.toInt())
            val signals = poll.revents.toInt()
            if (signals and OsConstants.POLLIN != 0) {
                val text = String(bytes, 0, Os.read(pipe, bytes, 0, bytes.size))
                LedSettingPipe.lastValuesIn(text).forEach { (key, value) -> putSetting(key, value) }
            } else if (signals and OsConstants.POLLHUP != 0) {
                return false
            }
        }
    }

    private val settingsService by lazy {
        Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, "settings") as IBinder
    }
    private val nowhere by lazy { Os.open("/dev/null", OsConstants.O_RDWR, 0) }
    private val shellCallback by lazy { Class.forName("android.os.ShellCallback") }
    private val shellCommand by lazy { IBinder::class.java.methods.first { it.name == "shellCommand" } }

    private fun putSetting(key: String, value: String) {
        shellCommand.invoke(
            settingsService, nowhere, nowhere, nowhere, arrayOf("put", "system", key, value),
            shellCallback.getConstructor().newInstance(), ResultReceiver(null)
        )
    }

    private fun causeOf(error: Throwable): Throwable = (error as? InvocationTargetException)?.targetException ?: error

    private const val READ_SIZE = 4096
}
