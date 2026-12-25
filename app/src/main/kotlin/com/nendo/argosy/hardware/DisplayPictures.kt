package com.nendo.argosy.hardware

import android.graphics.Bitmap
import android.graphics.Point
import android.hardware.HardwareBuffer
import android.os.Build
import android.os.IBinder
import androidx.annotation.RequiresApi
import java.lang.reflect.Method

@RequiresApi(Build.VERSION_CODES.S)
internal class DisplayPictures private constructor(private val capture: () -> Any?) {

    fun take(): Bitmap? {
        val screenshot = capture() ?: return null
        val buffer = screenshot.javaClass.getMethod("getHardwareBuffer").invoke(screenshot) as HardwareBuffer
        return buffer.use {
            val shared = Bitmap.wrapHardwareBuffer(it, null) ?: return null
            shared.copy(Bitmap.Config.ARGB_8888, false).also { shared.recycle() }
        }
    }

    companion object {
        private const val PANEL_PREFIX = "local:"

        fun of(displayId: Int): DisplayPictures = DisplayPictures(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                throughWindowManager(displayId)
            } else {
                throughPanel(displayId)
            }
        )

        private fun throughWindowManager(displayId: Int): () -> Any? {
            val type = Class.forName("android.view.IWindowManager")
            val binder = Class.forName("android.os.ServiceManager")
                .getMethod("getService", String::class.java).invoke(null, "window") as IBinder
            val windowManager = Class.forName("android.view.IWindowManager\$Stub")
                .getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!
            val size = Point()
            type.getMethod("getInitialDisplaySize", Int::class.java, Point::class.java).invoke(windowManager, displayId, size)
            val builderType = Class.forName("android.window.ScreenCapture\$CaptureArgs\$Builder")
            val builder = builderType.getConstructor().newInstance()
            builderType.getMethod("setFrameScale", Float::class.java)
                .invoke(builder, ScreenColorFrames.PICTURE_SIZE.toFloat() / maxOf(size.x, size.y))
            val captureArgs = builderType.getMethod("build").invoke(builder)
            val captureDisplay = type.methods.first { it.name == "captureDisplay" }
            val newListener = Class.forName("android.window.ScreenCapture").getMethod("createSyncCaptureListener")
            var getBuffer: Method? = null
            return {
                val listener = newListener.invoke(null)!!
                captureDisplay.invoke(windowManager, displayId, captureArgs, listener)
                val read = getBuffer
                    ?: listener.javaClass.getMethod("getBuffer").apply { isAccessible = true }.also { getBuffer = it }
                read.invoke(listener)
            }
        }

        private fun throughPanel(displayId: Int): () -> Any? {
            val surfaceControl = Class.forName("android.view.SurfaceControl")
            val token = surfaceControl.getMethod("getPhysicalDisplayToken", Long::class.java).invoke(null, panelIdOf(displayId))
            val builderType = Class.forName("android.view.SurfaceControl\$DisplayCaptureArgs\$Builder")
            val builder = builderType.getConstructor(IBinder::class.java).newInstance(token)
            builderType.getMethod("setSize", Int::class.java, Int::class.java)
                .invoke(builder, ScreenColorFrames.PICTURE_SIZE, ScreenColorFrames.PICTURE_SIZE)
            val captureArgs = builderType.getMethod("build").invoke(builder)!!
            val captureDisplay = surfaceControl.getMethod("captureDisplay", captureArgs.javaClass)
            return { captureDisplay.invoke(null, captureArgs) }
        }

        private fun panelIdOf(displayId: Int): Long {
            val displays = Class.forName("android.hardware.display.DisplayManagerGlobal")
            val info = displays.getMethod("getDisplayInfo", Int::class.java)
                .invoke(displays.getMethod("getInstance").invoke(null), displayId)
            val uniqueId = info?.javaClass?.getField("uniqueId")?.get(info) as? String
            return checkNotNull(panelIdIn(uniqueId)) { "display $displayId is not a panel: $uniqueId" }
        }

        internal fun panelIdIn(uniqueId: String?): Long? =
            uniqueId?.takeIf { it.startsWith(PANEL_PREFIX) }?.removePrefix(PANEL_PREFIX)?.toULongOrNull()?.toLong()
    }
}
