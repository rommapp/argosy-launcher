package com.nendo.argosy.hardware.vpad

import com.nendo.argosy.data.repository.InputSource
import com.nendo.argosy.data.repository.MappingJson
import org.json.JSONArray
import org.json.JSONObject

/**
 * Whether a game session's mapping applies to the pads now. [active] holds while the session's
 * game is in front; [suspended] holds while an Argosy menu, capture or the companion takes the
 * keys. [packageName] and [displayId] name what is in front.
 */
data class VpadForeground(
    val active: Boolean = false,
    val suspended: Boolean = false,
    val packageName: String? = null,
    val displayId: Int = 0
) {
    val remaps: Boolean get() = active && !suspended
}

/**
 * The mapping of the session in front: physical controller id to its resolved mapping, for
 * [platformSlug].
 */
data class VpadPadSession(
    val platformSlug: String?,
    val gameId: Long?,
    val mappings: Map<String, Map<InputSource, Int>>
)

/**
 * What the daemon reads from `config.json` for remaps, raw hotkeys and the live combos whose
 * completing press stays off the Pn. While [seatScreenOpen], Joy-Cons go to the app ungrabbed.
 */
data class VpadSessionConfig(
    val foreground: VpadForeground = VpadForeground(),
    val pads: VpadPadSession? = null,
    val hotkeys: Set<Int> = emptySet(),
    val liveCombos: Map<String, List<EatenCombo>> = emptyMap(),
    val seatScreenOpen: Boolean = false
) {
    fun combosFor(controllerId: String): List<EatenCombo> = EatenCombos.forController(liveCombos, controllerId)

    /**
     * The remap for the pad with [controllerId], or null for identity.
     */
    fun remapFor(controllerId: String): PadRemap? {
        if (!foreground.remaps) return null
        val session = pads ?: return null
        return session.mappings[controllerId]?.let { PadRemap(it, session.platformSlug) }
    }
}

/**
 * The JSON forms of the session fields in `config.json`.
 */
object VpadSessionJson {
    fun hotkeys(keyCodes: Set<Int>): JSONArray = JSONArray(keyCodes.sorted())

    fun foreground(foreground: VpadForeground): JSONObject = JSONObject()
        .put("active", foreground.active)
        .put("suspended", foreground.suspended)
        .put("package", foreground.packageName.orEmpty())
        .put("display", foreground.displayId)

    fun mappings(pads: VpadPadSession): JSONObject = JSONObject().apply {
        pads.mappings.toSortedMap().forEach { (controllerId, mapping) -> put(controllerId, MappingJson.encode(mapping)) }
    }

    fun intent(pads: VpadPadSession): JSONObject = JSONObject()
        .put("platformSlug", pads.platformSlug.orEmpty())
        .put("gameId", pads.gameId ?: -1L)

    fun parse(configJson: String?): VpadSessionConfig {
        val root = configJson?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return VpadSessionConfig()
        return VpadSessionConfig(
            foreground = root.optJSONObject(VpadConfig.FOREGROUND_KEY)?.let(::parseForeground) ?: VpadForeground(),
            pads = parsePads(root),
            hotkeys = root.optJSONArray(VpadConfig.HOTKEYS_KEY)?.let { array ->
                (0 until array.length()).mapNotNull { array.optInt(it, -1).takeIf { code -> code > 0 } }.toSet()
            }.orEmpty(),
            liveCombos = EatenCombos.parse(root.optJSONObject(VpadConfig.LIVE_COMBOS_KEY)),
            seatScreenOpen = root.optBoolean(VpadConfig.SEAT_SCREEN_KEY)
        )
    }

    private fun parseForeground(json: JSONObject) = VpadForeground(
        active = json.optBoolean("active"),
        suspended = json.optBoolean("suspended"),
        packageName = json.optString("package").takeIf { it.isNotEmpty() },
        displayId = json.optInt("display")
    )

    private fun parsePads(root: JSONObject): VpadPadSession? {
        val mappings = root.optJSONObject(VpadConfig.MAPPINGS_KEY) ?: return null
        val intent = root.optJSONObject(VpadConfig.SESSION_INTENT_KEY)
        val parsed = mappings.keys().asSequence().mapNotNull { controllerId ->
            val mapping = mappings.optJSONObject(controllerId) ?: return@mapNotNull null
            runCatching { controllerId to MappingJson.decode(mapping) }.getOrNull()
        }.toMap()
        return VpadPadSession(
            platformSlug = intent?.optString("platformSlug")?.takeIf { it.isNotEmpty() },
            gameId = intent?.optLong("gameId", -1L)?.takeIf { it >= 0 },
            mappings = parsed
        )
    }
}
