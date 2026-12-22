package com.nendo.argosy.hardware.vpad

import org.json.JSONObject
import java.io.File

/**
 * Which pads the daemon serves. [NSO_ONLY] republishes Nintendo Switch Online pads and creates no
 * Argosy Pn; [GATEKEEPER] seats every pad, NSO pads included, on Argosy P1-P4. [token] is the
 * `mode` value in `config.json`.
 */
enum class VpadMode(val token: String) {
    NSO_ONLY("nso_only"),
    GATEKEEPER("gatekeeper");

    companion object {
        fun fromToken(token: String?): VpadMode = entries.firstOrNull { it.token == token } ?: NSO_ONLY
    }
}

/**
 * `config.json` in the vpad folder: written by the app, read by the daemon at start and once a
 * second. A daemon whose mode differs from the file's restarts into it.
 */
object VpadConfig {
    const val MODE_KEY = "mode"

    fun read(dir: File): String? = runCatching { File(dir, VpadFiles.CONFIG).readText() }.getOrNull()

    /**
     * The mode [configJson] asks for; a missing file, field or unknown token means [VpadMode.NSO_ONLY].
     */
    fun mode(configJson: String?): VpadMode =
        VpadMode.fromToken(configJson?.let { runCatching { JSONObject(it).optString(MODE_KEY) }.getOrNull() })

    fun writeMode(dir: File, mode: VpadMode) = update(dir) { it.put(MODE_KEY, mode.token) }

    /**
     * The saved controller order in [configJson], physical controller id to zero-based seat; empty
     * when the file or field is missing.
     */
    fun savedOrder(configJson: String?): Map<String, Int> {
        val order = configJson?.let { runCatching { JSONObject(it).optJSONObject(SAVED_ORDER_KEY) }.getOrNull() }
            ?: return emptyMap()
        return order.keys().asSequence()
            .mapNotNull { id -> order.optInt(id, -1).takeIf { it >= 0 }?.let { id to it } }
            .toMap()
    }

    fun writeSavedOrder(dir: File, order: Map<String, Int>) = update(dir) { config ->
        config.put(SAVED_ORDER_KEY, JSONObject().apply { order.forEach { (id, seat) -> put(id, seat) } })
    }

    private const val SAVED_ORDER_KEY = "savedOrder"

    /**
     * Applies [change] to the current config, keeping every other field, and replaces the file
     * through a temp file and rename. Writes nothing when [change] leaves the config as it was.
     */
    fun update(dir: File, change: (JSONObject) -> Unit) {
        val config = File(dir, VpadFiles.CONFIG)
        val current = runCatching { JSONObject(config.readText()) }.getOrNull() ?: JSONObject().put("schema", 1)
        val before = current.toString()
        change(current)
        val after = current.toString()
        if (after == before && config.isFile) return
        val tmp = File(dir, "${VpadFiles.CONFIG}.tmp")
        tmp.writeText(after)
        tmp.setReadable(true, false)
        tmp.renameTo(config)
    }
}
