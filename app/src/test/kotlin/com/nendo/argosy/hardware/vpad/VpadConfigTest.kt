package com.nendo.argosy.hardware.vpad

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        assertEquals(7, written.getInt("seq"))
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
}
