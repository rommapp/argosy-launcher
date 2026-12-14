package com.nendo.argosy.hardware

import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.hardware.HardwareBuffer
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.annotation.RequiresApi
import java.io.File
import kotlin.system.exitProcess

internal data class RootTaskEntry(val displayId: Int, val taskIds: List<Int>, val taskNames: List<String>)

/**
 * Entry point of a one-shot root process, run through `app_process` with Argosy's APK on the class
 * path. Writes a JPEG of one app's own window, without the notification shade or anything else
 * drawn over it. Arguments are the package, the display to prefer and the file to write. Exits 0
 * only when a picture was written, so an app that is not on screen gives none.
 */
object AppWindowCaptureMain {

    private const val TAG = "AppWindowCapture"
    private const val SERVICE = "activity_task"
    private const val QUALITY = 95

    @JvmStatic
    fun main(args: Array<String>) {
        val written = runCatching {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && capture(args[0], args[1].toInt(), File(args[2]))
        }.onFailure { Log.w(TAG, "capture failed", it) }.getOrDefault(false)
        exitProcess(if (written) 0 else 1)
    }

    internal fun taskIdsOf(packageName: String, preferredDisplayId: Int, roots: List<RootTaskEntry>): List<Int> =
        roots.sortedByDescending { it.displayId == preferredDisplayId }
            .flatMap { root -> root.taskIds.zip(root.taskNames) }
            .filter { (_, name) -> name.substringBefore('/') == packageName }
            .map { (id, _) -> id }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun capture(packageName: String, displayId: Int, target: File): Boolean {
        val binder = Class.forName("android.os.ServiceManager")
            .getMethod("getService", String::class.java).invoke(null, SERVICE) as IBinder
        val tasks = Class.forName("android.app.IActivityTaskManager\$Stub")
            .getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!
        val methods = Class.forName("android.app.IActivityTaskManager").methods
        val take = methods.firstOrNull { it.name == "takeTaskSnapshot" } ?: run {
            Log.i(TAG, "this Android version cannot capture one app")
            return false
        }
        val roots = (methods.first { it.name == "getAllRootTaskInfos" }.invoke(tasks) as List<*>).filterNotNull().map(::entryOf)
        val snapshot = taskIdsOf(packageName, displayId, roots).firstNotNullOfOrNull { taskId ->
            if (take.parameterCount == 1) take.invoke(tasks, taskId) else take.invoke(tasks, taskId, false)
        } ?: run {
            Log.i(TAG, "$packageName is not on screen")
            return false
        }
        return write(snapshot, target)
    }

    private fun entryOf(info: Any): RootTaskEntry {
        val type = info.javaClass
        return RootTaskEntry(
            displayId = type.getField("displayId").getInt(info),
            taskIds = (type.getField("childTaskIds").get(info) as IntArray).toList(),
            taskNames = (type.getField("childTaskNames").get(info) as Array<*>).map { it?.toString().orEmpty() }
        )
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun write(snapshot: Any, target: File): Boolean {
        val type = snapshot.javaClass
        if (type.getMethod("isRealSnapshot").invoke(snapshot) != true) return false
        val buffer = type.getMethod("getHardwareBuffer").invoke(snapshot) as HardwareBuffer
        val colorSpace = type.getMethod("getColorSpace").invoke(snapshot) as ColorSpace?
        val bitmap = Bitmap.wrapHardwareBuffer(buffer, colorSpace)?.copy(Bitmap.Config.ARGB_8888, false) ?: return false
        return target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, QUALITY, it) }
    }
}
