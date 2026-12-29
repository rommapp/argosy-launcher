package com.nendo.argosy.hardware.vpad

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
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

    private fun config(request: String?) = JSONObject().apply { request?.let { put(VpadRestart.KEY, it) } }.toString()

    @get:Rule
    val temp = TemporaryFolder()

    private fun env(apk: String): File = temp.newFolder().also {
        File(it, VpadFiles.LAUNCH_ENV).writeText("${VpadRestart.apkLine(apk)}\nLIB='/lib.so'\nAPP_PROCESS=app_process\n")
    }

    @Test
    fun `the daemon restarts only for an APK other than its own that its next start runs from`() {
        assertEquals(NEW, VpadRestart.requested(config(NEW), OLD, env(NEW)))
        assertNull(VpadRestart.requested(config(NEW), NEW, env(NEW)))
        assertNull(VpadRestart.requested(config(null), OLD, env(NEW)))
        assertNull(VpadRestart.requested(null, OLD, env(NEW)))
        assertNull(VpadRestart.requested(config(NEW), OLD, temp.newFolder()))
        val quoted = "/data/app/it's/base.apk"
        assertEquals(quoted, VpadRestart.requested(config(quoted), OLD, env(quoted)))
    }

    @Test
    fun `the loop is told whether a restart is for an update or for another mode`() {
        val dir = env(NEW)
        fun exitFor(request: String?, wanted: VpadMode, ownApk: String = OLD): Int? {
            val config = JSONObject(config(request)).put("mode", wanted.token).toString()
            return VpadRestart.due(config, ownApk, dir, VpadMode.NSO_ONLY)?.exit
        }
        assertEquals(VpadFiles.EXIT_UPDATED, exitFor(NEW, VpadMode.NSO_ONLY))
        assertEquals(VpadFiles.EXIT_RESTART, exitFor(null, VpadMode.GATEKEEPER))
        assertEquals(VpadFiles.EXIT_RESTART, exitFor(NEW, VpadMode.GATEKEEPER, ownApk = NEW))
        assertNull(exitFor(null, VpadMode.NSO_ONLY))
    }

    @Test
    fun `after two updates in a row the daemon settles on the installed APK, whatever the first asked for`() {
        assertNull(VpadRestart.requested(config(NEW), NEWEST, env(NEWEST)))
        assertNull(VpadRestart.requested(config(OLD), NEWEST, env(NEWEST)))
        assertTrue(VpadRestart.isOver(config(NEW), status(VpadState.STARTING, NEWEST), NEWEST))
        assertTrue(VpadRestart.isOver(config(NEW), statusJson = null, installedApk = NEWEST))
    }

    @Test
    fun `a request is over once the daemon runs from the installed APK, not while it still has to move`() {
        assertTrue(VpadRestart.isOver(config(NEW), status(VpadState.RUNNING, NEW), NEW))
        assertFalse(VpadRestart.isOver(config(NEW), status(VpadState.RUNNING, OLD), NEW))
        assertFalse(VpadRestart.isOver(config(null), status(VpadState.RUNNING, OLD), NEW))
        assertFalse(VpadRestart.isOver(null, null, NEW))
    }

    @Test
    fun `clearing the request keeps the other config fields`() {
        val dir = createTempDirectory("vpad_restart").toFile()
        File(dir, VpadFiles.CONFIG).writeText(JSONObject().put("mode", "gatekeeper").put(VpadRestart.KEY, OLD).toString())

        VpadRestart.clear(dir)

        val written = JSONObject(File(dir, VpadFiles.CONFIG).readText())
        assertFalse(written.has(VpadRestart.KEY))
        assertEquals("gatekeeper", written.getString("mode"))
        dir.deleteRecursively()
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
        const val NEWEST = "/data/app/~~newest==/com.nendo.argosy.debug-c==/base.apk"
    }
}
