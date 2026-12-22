package com.nendo.argosy.hardware.pad

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import kotlin.io.path.createTempDirectory

class PlayerLightsTest {

    @Test
    fun `seats one to four fill the lights from the left`() {
        assertEquals(listOf(0x1, 0x3, 0x7, 0xF), (1..4).map(PlayerLights::mask))
    }

    @Test
    fun `a kernel-driven pad shows the same pattern as its seat`() {
        val root = createTempDirectory("leds").toFile()
        val hid = File(root, "devices/usb/0003:057E:2009.001C").apply { mkdirs() }
        val event = File(hid, "input/input308/event18").apply { mkdirs() }
        (1..4).forEach { File(hid, "leds/0003:057E:2009.001C:green:player-$it").mkdirs() }
        File(hid, "leds/0003:057E:2009.001C:blue:player-5").mkdirs()
        val classInput = File(root, "class/input").apply { mkdirs() }
        Files.createSymbolicLink(File(classInput, "event18").toPath(), event.toPath())

        assertTrue(PlayerLights.light("/dev/input/event18", 2, classInput))

        val lit = (1..4).map { File(hid, "leds/0003:057E:2009.001C:green:player-$it/brightness").readText() }
        assertEquals(listOf("1", "1", "0", "0"), lit)
        assertFalse(File(hid, "leds/0003:057E:2009.001C:blue:player-5/brightness").exists())
        root.deleteRecursively()
    }

    @Test
    fun `a pad without player lights reports none`() {
        val root = createTempDirectory("leds").toFile()
        val event = File(root, "devices/virtual/input/input9/event9").apply { mkdirs() }
        val classInput = File(root, "class/input").apply { mkdirs() }
        Files.createSymbolicLink(File(classInput, "event9").toPath(), event.toPath())

        assertFalse(PlayerLights.light("/dev/input/event9", 1, classInput))
        root.deleteRecursively()
    }
}
