package com.nendo.argosy.hardware.vpad

import com.nendo.argosy.hardware.ComboCompletion
import org.json.JSONArray
import org.json.JSONObject

/**
 * How a live combo decides that a press completes it. [token] is the `kind` value in
 * `config.json`.
 */
enum class ComboKind(val token: String) {
    LAST_COMPLETES("last_completes"),
    ANY_ORDER("any_order"),
    SINGLE("single");

    companion object {
        fun fromToken(token: String?): ComboKind? = entries.firstOrNull { it.token == token }
    }
}

/**
 * A combo whose completing press fires an Argosy action and stays off the Pn. [keyCodes] are
 * physical Android keycodes before any remap, in the order the combo names them.
 */
data class EatenCombo(val kind: ComboKind, val keyCodes: List<Int>) {
    /**
     * Whether [keyCode] going down completes this combo while [heldBefore] are down on the same pad.
     */
    fun completedBy(keyCode: Int, heldBefore: Set<Int>): Boolean = when (kind) {
        ComboKind.LAST_COMPLETES -> ComboCompletion.lastKeyCompletes(keyCodes, keyCode, heldBefore + keyCode)
        ComboKind.ANY_ORDER -> ComboCompletion.anyOrderCompletes(keyCodes.toSet(), keyCode, heldBefore)
        ComboKind.SINGLE -> keyCodes.singleOrNull() == keyCode
    }
}

/**
 * The live combos in `config.json`, by physical controller id, with [ANY_CONTROLLER] for a pad
 * the file does not name.
 */
object EatenCombos {
    const val ANY_CONTROLLER = "*"

    fun forController(combos: Map<String, List<EatenCombo>>, controllerId: String): List<EatenCombo> =
        combos[controllerId] ?: combos[ANY_CONTROLLER].orEmpty()

    fun toJson(combos: Map<String, List<EatenCombo>>): JSONObject = JSONObject().apply {
        combos.toSortedMap().forEach { (controllerId, list) ->
            put(controllerId, JSONArray().apply {
                list.forEach { combo -> put(JSONObject().put("kind", combo.kind.token).put("keys", JSONArray(combo.keyCodes))) }
            })
        }
    }

    fun parse(json: JSONObject?): Map<String, List<EatenCombo>> {
        if (json == null) return emptyMap()
        return json.keys().asSequence().associateWith { controllerId ->
            val list = json.optJSONArray(controllerId) ?: JSONArray()
            (0 until list.length()).mapNotNull { list.optJSONObject(it)?.let(::parseCombo) }
        }
    }

    private fun parseCombo(json: JSONObject): EatenCombo? {
        val kind = ComboKind.fromToken(json.optString("kind")) ?: return null
        val keys = json.optJSONArray("keys") ?: return null
        val keyCodes = (0 until keys.length()).map { keys.optInt(it, -1) }
        if (keyCodes.isEmpty() || keyCodes.any { it <= 0 }) return null
        return EatenCombo(kind, keyCodes)
    }
}
