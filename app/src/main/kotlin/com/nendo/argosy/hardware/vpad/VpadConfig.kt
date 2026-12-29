package com.nendo.argosy.hardware.vpad

import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile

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
 * The writer a `config.json` field belongs to. Main owns the launcher-wide fields; a game slot
 * owns the mapping of the session it holds, which main writes on its behalf.
 */
enum class ConfigOwner(val keys: Set<String>) {
    MAIN(
        setOf(
            VpadConfig.MODE_KEY,
            VpadConfig.SAVED_ORDER_KEY,
            VpadRestart.KEY,
            VpadConfig.HOTKEYS_KEY,
            VpadConfig.FOREGROUND_KEY,
            VpadConfig.LIVE_COMBOS_KEY,
            VpadConfig.SEAT_SCREEN_KEY
        )
    ),
    SLOT(setOf(VpadConfig.MAPPINGS_KEY, VpadConfig.SESSION_INTENT_KEY))
}

/**
 * `config.json` in the vpad folder: written by the app, read by the daemon at start and whenever
 * it changes. A daemon whose mode differs from the file's restarts into it.
 */
object VpadConfig {
    const val MODE_KEY = "mode"
    const val SAVED_ORDER_KEY = "savedOrder"
    const val HOTKEYS_KEY = "hotkeys"
    const val FOREGROUND_KEY = "foreground"
    const val LIVE_COMBOS_KEY = "liveCombos"
    const val SEAT_SCREEN_KEY = "seatScreen"
    const val MAPPINGS_KEY = "mappings"
    const val SESSION_INTENT_KEY = "sessionIntent"
    const val SEQ_KEY = "seq"

    private val writeLock = Any()

    fun read(dir: File): String? = runCatching { File(dir, VpadFiles.CONFIG).readText() }.getOrNull()

    /**
     * The mode [configJson] asks for; a missing file, field or unknown token means [VpadMode.NSO_ONLY].
     */
    fun mode(configJson: String?): VpadMode =
        VpadMode.fromToken(configJson?.let { runCatching { JSONObject(it).optString(MODE_KEY) }.getOrNull() })

    fun writeMode(dir: File, mode: VpadMode) = update(dir) { merge(it, ConfigOwner.MAIN, mapOf(MODE_KEY to mode.token)) }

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
        merge(config, ConfigOwner.MAIN, mapOf(SAVED_ORDER_KEY to JSONObject().apply { order.forEach { (id, seat) -> put(id, seat) } }))
    }

    fun writeHotkeys(dir: File, keyCodes: Set<Int>) = update(dir) { config ->
        merge(config, ConfigOwner.MAIN, mapOf(HOTKEYS_KEY to VpadSessionJson.hotkeys(keyCodes)))
    }

    fun writeLiveCombos(dir: File, combos: Map<String, List<EatenCombo>>) = update(dir) { config ->
        merge(config, ConfigOwner.MAIN, mapOf(LIVE_COMBOS_KEY to EatenCombos.toJson(combos)))
    }

    fun writeSeatScreen(dir: File, open: Boolean) = update(dir) { config ->
        merge(config, ConfigOwner.MAIN, mapOf(SEAT_SCREEN_KEY to open))
    }

    /**
     * Writes [foreground], and [pads] when given; a null [pads] keeps the last session mapping.
     */
    fun writeSession(dir: File, foreground: VpadForeground, pads: VpadPadSession?) = update(dir) { config ->
        merge(config, ConfigOwner.MAIN, mapOf(FOREGROUND_KEY to VpadSessionJson.foreground(foreground)))
        if (pads != null) {
            merge(
                config,
                ConfigOwner.SLOT,
                mapOf(MAPPINGS_KEY to VpadSessionJson.mappings(pads), SESSION_INTENT_KEY to VpadSessionJson.intent(pads))
            )
        }
    }

    /**
     * Puts [fields] into [config] for [owner], removing a field whose value is null. Throws
     * [IllegalArgumentException] for a field [owner] does not own.
     */
    fun merge(config: JSONObject, owner: ConfigOwner, fields: Map<String, Any?>) {
        val foreign = fields.keys - owner.keys
        require(foreign.isEmpty()) { "${owner.name} does not own $foreign" }
        fields.forEach { (key, value) -> if (value == null) config.remove(key) else config.put(key, value) }
    }

    /**
     * Applies [change] to the current config, keeping every other field, under `config.lock`, and
     * replaces the file through a temp file and rename with [SEQ_KEY] one higher. Writes nothing
     * when [change] leaves the config as it was.
     */
    fun update(dir: File, change: (JSONObject) -> Unit) = synchronized(writeLock) {
        RandomAccessFile(File(dir, VpadFiles.CONFIG_LOCK), "rw").use { lockFile ->
            lockFile.channel.lock().use { replace(dir, change) }
        }
    }

    private fun replace(dir: File, change: (JSONObject) -> Unit) {
        val config = File(dir, VpadFiles.CONFIG)
        val current = runCatching { JSONObject(config.readText()) }.getOrNull() ?: JSONObject().put("schema", 1)
        val before = current.toString()
        change(current)
        if (current.toString() == before && config.isFile) return
        current.put(SEQ_KEY, current.optLong(SEQ_KEY) + 1)
        val tmp = File(dir, "${VpadFiles.CONFIG}.tmp")
        tmp.writeText(current.toString())
        tmp.setReadable(true, false)
        tmp.renameTo(config)
    }
}
