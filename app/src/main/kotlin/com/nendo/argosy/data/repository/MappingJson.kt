package com.nendo.argosy.data.repository

import org.json.JSONArray
import org.json.JSONObject

/**
 * The stored form of an extended controller mapping, shared by the mapping tables and the pad
 * daemon's `config.json`. `type` is the token `button` or `analog`.
 */
object MappingJson {
    const val FORMAT_VERSION = 2
    const val TYPE_BUTTON = "button"
    const val TYPE_ANALOG = "analog"

    fun encode(mapping: Map<InputSource, Int>): JSONObject {
        val entries = JSONArray()
        mapping.forEach { (source, retroButton) ->
            val entry = JSONObject().put("retroButton", retroButton)
            when (source) {
                is InputSource.Button -> entry.put("type", TYPE_BUTTON).put("keyCode", source.keyCode)
                is InputSource.AnalogDirection -> entry.put("type", TYPE_ANALOG)
                    .put("axis", source.axis)
                    .put("positive", source.positive)
            }
            entries.put(entry)
        }
        return JSONObject().put("version", FORMAT_VERSION).put("mappings", entries)
    }

    /**
     * Reads the versioned object form, or the legacy array of `androidKeyCode`/`retroButton` pairs.
     * Throws [org.json.JSONException] on text that is neither.
     */
    fun decode(json: String): Map<InputSource, Int> {
        val trimmed = json.trim()
        return if (trimmed.startsWith("[")) decodeLegacy(JSONArray(trimmed)) else decode(JSONObject(trimmed))
    }

    fun decode(root: JSONObject): Map<InputSource, Int> {
        val result = mutableMapOf<InputSource, Int>()
        val mappings = root.getJSONArray("mappings")
        for (i in 0 until mappings.length()) {
            val entry = mappings.getJSONObject(i)
            val source = when (entry.getString("type")) {
                TYPE_BUTTON -> InputSource.Button(entry.getInt("keyCode"))
                TYPE_ANALOG -> InputSource.AnalogDirection(entry.getInt("axis"), entry.getBoolean("positive"))
                else -> continue
            }
            result[source] = entry.getInt("retroButton")
        }
        return result
    }

    private fun decodeLegacy(entries: JSONArray): Map<InputSource, Int> {
        val result = mutableMapOf<InputSource, Int>()
        for (i in 0 until entries.length()) {
            val entry = entries.getJSONObject(i)
            result[InputSource.Button(entry.getInt("androidKeyCode"))] = entry.getInt("retroButton")
        }
        return result
    }
}
