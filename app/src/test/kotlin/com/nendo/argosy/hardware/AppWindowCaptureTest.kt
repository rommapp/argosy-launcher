package com.nendo.argosy.hardware

import org.junit.Assert.assertEquals
import org.junit.Test

class AppWindowCaptureTest {

    private val roots = listOf(
        RootTaskEntry(0, listOf(10), listOf("com.android.settings/.Settings")),
        RootTaskEntry(0, listOf(11), listOf("com.retroarch.aarch64/com.retroarch.Main")),
        RootTaskEntry(4, listOf(12, 13), listOf("com.retroarch/.Main", "com.retroarch.aarch64/.Second"))
    )

    @Test
    fun `only the emulator's own windows are captured, whatever else is on screen`() {
        assertEquals(listOf(11, 13), AppWindowCaptureMain.taskIdsOf("com.retroarch.aarch64", 0, roots))
        assertEquals(listOf(12), AppWindowCaptureMain.taskIdsOf("com.retroarch", 0, roots))
        assertEquals(emptyList<Int>(), AppWindowCaptureMain.taskIdsOf("org.azahar_emu.azahar", 0, roots))
    }

    @Test
    fun `the window on the emulator's display is tried first`() {
        assertEquals(listOf(13, 11), AppWindowCaptureMain.taskIdsOf("com.retroarch.aarch64", 4, roots))
    }

    @Test
    fun `the capture runs from the installed APK with every path quoted`() {
        assertEquals(
            "app_process -Djava.class.path='/data/app/a b/base.apk' /system/bin " +
                "com.nendo.argosy.hardware.AppWindowCaptureMain 'com.retroarch' 4 '/cache/shot.jpg'",
            SaveScreenshotCapture.windowScript("/data/app/a b/base.apk", "com.retroarch", 4, "/cache/shot.jpg")
        )
    }
}
