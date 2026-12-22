package com.nendo.argosy.hardware.vpad

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class VpadRestartTest {

    private fun status(state: String, apk: String) =
        JSONObject().put("schema", 1).put("state", state).put("apk", apk).toString()

    @Test
    fun `a daemon running from an earlier APK is moved onto the installed one`() {
        assertEquals(NEW, VpadRestart.target(status(VpadState.RUNNING, OLD), NEW, gameLive = false))
    }

    @Test
    fun `a live game keeps the daemon where it is`() {
        assertNull(VpadRestart.target(status(VpadState.RUNNING, OLD), NEW, gameLive = true))
    }

    @Test
    fun `a daemon already on the installed APK, or one not running, is left alone`() {
        assertNull(VpadRestart.target(status(VpadState.RUNNING, NEW), NEW, gameLive = false))
        assertNull(VpadRestart.target(status(VpadState.STOPPED, OLD), NEW, gameLive = false))
        assertNull(VpadRestart.target(status(VpadState.RUNNING, ""), NEW, gameLive = false))
        assertNull(VpadRestart.target(null, NEW, gameLive = false))
    }

    @Test
    fun `the daemon restarts only for an APK other than its own`() {
        val config = JSONObject().put(VpadRestart.KEY, NEW).toString()
        assertEquals(NEW, VpadRestart.requested(config, OLD))
        assertNull(VpadRestart.requested(config, NEW))
        assertNull(VpadRestart.requested("{}", OLD))
        assertNull(VpadRestart.requested(null, OLD))
    }

    @Test
    fun `writing the request keeps the other config fields`() {
        val dir = createTempDirectory("vpad_restart").toFile()
        File(dir, VpadFiles.CONFIG).writeText(JSONObject().put("schema", 1).put("seq", 4).toString())

        VpadRestart.write(dir, NEW)

        val written = JSONObject(File(dir, VpadFiles.CONFIG).readText())
        assertEquals(NEW, written.getString(VpadRestart.KEY))
        assertEquals(1, written.getInt("schema"))
        assertEquals(5, written.getInt("seq"))
        dir.deleteRecursively()
    }

    private companion object {
        const val OLD = "/data/app/~~old==/com.nendo.argosy.debug-a==/base.apk"
        const val NEW = "/data/app/~~new==/com.nendo.argosy.debug-b==/base.apk"
    }
}
