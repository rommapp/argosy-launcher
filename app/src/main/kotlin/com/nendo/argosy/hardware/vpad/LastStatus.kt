package com.nendo.argosy.hardware.vpad

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * What the daemon leaves in the vpad [dir] when it exits from its supervisor thread.
 */
internal class LastStatus(private val dir: File, private val mode: VpadMode, private val apk: String) {

    fun write(state: String, error: String) {
        val json = JSONObject()
            .put("schema", 1)
            .put("state", state)
            .put("mode", mode.token)
            .put("pid", android.os.Process.myPid())
            .put("lastError", error)
            .put("apk", apk)
            .put("pads", JSONArray())
            .toString()
        replace(VpadFiles.STATUS, "${VpadFiles.STATUS}.final.tmp", json)
    }

    /**
     * Sets the parent loop's [state], unless a loop is running to set it itself.
     */
    fun writeLoopState(state: String) {
        val owner = runCatching { File(VpadFiles.OWNER).readText().trim().split(' ') }.getOrNull()
        val ownerPid = owner?.getOrNull(2)
        val liveLoop = ownerPid != null && runCatching {
            File("/proc/$ownerPid/cmdline").readText().contains("${VpadFiles.DIR}/${VpadFiles.LOOP_SCRIPT}")
        }.getOrDefault(false)
        if (!liveLoop) replace(VpadFiles.LOOP_STATE, "${VpadFiles.LOOP_STATE}.tmp", "$state\n")
    }

    private fun replace(name: String, tmpName: String, text: String) {
        runCatching {
            val tmp = File(dir, tmpName)
            tmp.writeText(text)
            tmp.setReadable(true, false)
            tmp.renameTo(File(dir, name))
        }
    }
}
