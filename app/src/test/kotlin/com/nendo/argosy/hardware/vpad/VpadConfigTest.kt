package com.nendo.argosy.hardware.vpad

import android.view.KeyEvent
import com.nendo.argosy.data.repository.InputSource
import com.nendo.argosy.data.repository.RetroButton
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class VpadConfigTest {

    @Test
    fun `a missing file, field or unknown token runs nso only`() {
        assertEquals(VpadMode.NSO_ONLY, VpadConfig.mode(null))
        assertEquals(VpadMode.NSO_ONLY, VpadConfig.mode("{}"))
        assertEquals(VpadMode.NSO_ONLY, VpadConfig.mode("not json"))
        assertEquals(VpadMode.NSO_ONLY, VpadConfig.mode(JSONObject().put(VpadConfig.MODE_KEY, "GATEKEEPER").toString()))
    }

    @Test
    fun `each mode reads back from its token`() {
        VpadMode.entries.forEach { mode ->
            assertEquals(mode, VpadConfig.mode(JSONObject().put(VpadConfig.MODE_KEY, mode.token).toString()))
        }
    }

    @Test
    fun `the saved order round-trips and keeps the mode`() {
        val dir = createTempDirectory("vpad_order").toFile()
        VpadConfig.writeMode(dir, VpadMode.GATEKEEPER)
        val order = mapOf("1406:8201:abc" to 0, "11720:24577:def" to 1)

        VpadConfig.writeSavedOrder(dir, order)

        val config = VpadConfig.read(dir)
        assertEquals(order, VpadConfig.savedOrder(config))
        assertEquals(VpadMode.GATEKEEPER, VpadConfig.mode(config))
    }

    @Test
    fun `a missing or malformed saved order reads as none`() {
        assertEquals(emptyMap<String, Int>(), VpadConfig.savedOrder(null))
        assertEquals(emptyMap<String, Int>(), VpadConfig.savedOrder("{}"))
        assertEquals(emptyMap<String, Int>(), VpadConfig.savedOrder("""{"savedOrder":{"a":-1,"b":"x"}}"""))
    }

    @Test
    fun `writing the mode keeps the other config fields`() {
        val dir = createTempDirectory("vpad_config").toFile()
        File(dir, VpadFiles.CONFIG).writeText(
            JSONObject().put("schema", 1).put("seq", 7).put(VpadRestart.KEY, "/data/app/a/base.apk").toString()
        )

        VpadConfig.writeMode(dir, VpadMode.GATEKEEPER)

        val written = JSONObject(File(dir, VpadFiles.CONFIG).readText())
        assertEquals(VpadMode.GATEKEEPER.token, written.getString(VpadConfig.MODE_KEY))
        assertEquals(8, written.getInt("seq"))
        assertEquals("/data/app/a/base.apk", written.getString(VpadRestart.KEY))
        assertEquals(VpadMode.GATEKEEPER, VpadConfig.mode(VpadConfig.read(dir)))
        dir.deleteRecursively()
    }

    @Test
    fun `an update that changes nothing leaves the file untouched`() {
        val dir = createTempDirectory("vpad_config").toFile()
        val config = File(dir, VpadFiles.CONFIG)
        config.writeText(JSONObject().put("schema", 1).put(VpadConfig.MODE_KEY, VpadMode.NSO_ONLY.token).toString())
        config.setLastModified(1_000L)

        VpadConfig.writeMode(dir, VpadMode.NSO_ONLY)

        assertEquals(1_000L, config.lastModified())
        dir.deleteRecursively()
    }

    @Test
    fun `the first write creates the file with a schema`() {
        val dir = createTempDirectory("vpad_config").toFile()

        VpadConfig.writeMode(dir, VpadMode.NSO_ONLY)

        val written = JSONObject(File(dir, VpadFiles.CONFIG).readText())
        assertEquals(1, written.getInt("schema"))
        assertTrue(written.has(VpadConfig.MODE_KEY))
        assertFalse(File(dir, "${VpadFiles.CONFIG}.tmp").exists())
        dir.deleteRecursively()
    }

    @Test
    fun `a writer cannot set a field another writer owns`() {
        val config = JSONObject()

        assertThrows(IllegalArgumentException::class.java) {
            VpadConfig.merge(config, ConfigOwner.MAIN, mapOf(VpadConfig.MAPPINGS_KEY to JSONObject()))
        }
        assertThrows(IllegalArgumentException::class.java) {
            VpadConfig.merge(config, ConfigOwner.SLOT, mapOf(VpadConfig.MODE_KEY to VpadMode.GATEKEEPER.token))
        }
        assertEquals(0, config.length())
    }

    @Test
    fun `no field is owned twice`() {
        assertTrue((ConfigOwner.MAIN.keys intersect ConfigOwner.SLOT.keys).isEmpty())
    }

    @Test
    fun `a session write keeps main's fields and a foreground-only write keeps the last mapping`() {
        val dir = createTempDirectory("vpad_session").toFile()
        VpadConfig.writeMode(dir, VpadMode.GATEKEEPER)
        VpadConfig.writeHotkeys(dir, setOf(KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_BUTTON_SELECT))
        val pads = VpadPadSession("snes", 42L, mapOf(PAD to swapped))

        VpadConfig.writeSession(dir, VpadForeground(active = true, packageName = "com.example.emu"), pads)
        VpadConfig.writeSession(dir, VpadForeground(active = false), null)

        val config = VpadConfig.read(dir)
        val session = VpadSessionJson.parse(config)
        assertEquals(VpadMode.GATEKEEPER, VpadConfig.mode(config))
        assertEquals(setOf(KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_BUTTON_SELECT), session.hotkeys)
        assertEquals(pads, session.pads)
        assertFalse(session.foreground.active)
        assertNull(session.remapFor(PAD))
        dir.deleteRecursively()
    }

    @Test
    fun `seq rises once per changing write and not for a repeat`() {
        val dir = createTempDirectory("vpad_seq").toFile()
        val foreground = VpadForeground(active = true, packageName = "com.example.emu", displayId = 2)

        VpadConfig.writeSession(dir, foreground, null)
        val first = JSONObject(VpadConfig.read(dir)!!).getLong(VpadConfig.SEQ_KEY)
        VpadConfig.writeSession(dir, foreground, null)
        VpadConfig.writeSession(dir, foreground.copy(suspended = true), null)

        assertEquals(first + 1, JSONObject(VpadConfig.read(dir)!!).getLong(VpadConfig.SEQ_KEY))
        dir.deleteRecursively()
    }

    @Test
    fun `a pad remaps only while its session is in front and not suspended`() {
        val pads = VpadPadSession(null, 1L, mapOf(PAD to swapped))

        assertEquals(PadRemap(swapped, null), VpadSessionConfig(VpadForeground(active = true), pads).remapFor(PAD))
        assertNull(VpadSessionConfig(VpadForeground(active = true, suspended = true), pads).remapFor(PAD))
        assertNull(VpadSessionConfig(VpadForeground(active = false), pads).remapFor(PAD))
        assertNull(VpadSessionConfig(VpadForeground(active = true), pads).remapFor("1406:8201:other"))
    }

    @Test
    fun `a malformed session config reads as identity`() {
        assertEquals(VpadSessionConfig(), VpadSessionJson.parse(null))
        assertEquals(VpadSessionConfig(), VpadSessionJson.parse("not json"))
        val badMapping = """{"foreground":{"active":true},"mappings":{"$PAD":{"mappings":"x"}}}"""
        assertNull(VpadSessionJson.parse(badMapping).remapFor(PAD))
    }

    private companion object {
        const val PAD = "1406:8201:abc"
        val swapped = mapOf<InputSource, Int>(
            InputSource.Button(KeyEvent.KEYCODE_BUTTON_A) to RetroButton.B,
            InputSource.Button(KeyEvent.KEYCODE_BUTTON_B) to RetroButton.A
        )
    }
}
