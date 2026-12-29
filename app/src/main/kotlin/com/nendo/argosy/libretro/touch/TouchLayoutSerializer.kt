package com.nendo.argosy.libretro.touch

import com.nendo.argosy.data.local.entity.HotkeyAction
import org.json.JSONArray
import org.json.JSONObject

private const val CURRENT_SCHEMA_VERSION = 3
private const val SCHEMA_WITH_NEW_DEFAULTS = 3

object TouchLayoutSerializer {

    fun toJson(layout: ResolvedLayout): String = JSONObject()
        .put("schemaVersion", CURRENT_SCHEMA_VERSION)
        .put("groups", placementArray("group", layout.placements.mapKeys { it.key.name }))
        .put("buttons", placementArray("key", layout.buttonOverrides))
        .put("hotkeys", placementArray("action", layout.hotkeys.mapKeys { it.key.name }))
        .toString()

    /**
     * Reads a stored layout. In one older than schema 3, a group that sits where [schema2Default] has it
     * was never moved, and takes its place in [default].
     */
    fun fromJson(json: String, default: ResolvedLayout, schema2Default: ResolvedLayout = default): ResolvedLayout {
        return try {
            val root = JSONObject(json)
            val groups = root.optJSONArray("groups") ?: return default
            val hasOldDefaults = root.optInt("schemaVersion") < SCHEMA_WITH_NEW_DEFAULTS
            val stored = readPlacements(groups, "group", ::groupNamed).mapValues { (id, placement) ->
                if (hasOldDefaults) movedDefault(id, placement, default, schema2Default) else placement
            }
            ResolvedLayout(
                placements = default.placements + stored,
                buttonOverrides = readPlacements(root.optJSONArray("buttons"), "key") { it.ifEmpty { null } },
                hotkeys = readPlacements(root.optJSONArray("hotkeys"), "action", ::touchHotkeyNamed)
            )
        } catch (_: Exception) {
            default
        }
    }

    fun schemaVersion(): Int = CURRENT_SCHEMA_VERSION

    private fun movedDefault(
        id: GroupId,
        stored: GroupPlacement,
        default: ResolvedLayout,
        schema2Default: ResolvedLayout
    ): GroupPlacement {
        val before = schema2Default.get(id) ?: return stored
        val now = default.get(id) ?: return stored
        val untouched = stored.anchorX == before.anchorX && stored.anchorY == before.anchorY
        return if (untouched) stored.copy(anchorX = now.anchorX, anchorY = now.anchorY) else stored
    }

    private fun groupNamed(name: String): GroupId? = GroupId.entries.find { it.name == name }

    private fun touchHotkeyNamed(name: String): HotkeyAction? = TOUCH_HOTKEY_ACTIONS.find { it.name == name }

    private fun placementArray(nameField: String, placements: Map<String, GroupPlacement>): JSONArray {
        val array = JSONArray()
        placements.forEach { (name, placement) ->
            array.put(
                JSONObject()
                    .put(nameField, name)
                    .put("x", placement.anchorX.toDouble())
                    .put("y", placement.anchorY.toDouble())
                    .put("scale", placement.scale.toDouble())
                    .put("disabled", placement.disabled)
            )
        }
        return array
    }

    private fun <K : Any> readPlacements(
        array: JSONArray?,
        nameField: String,
        keyOf: (String) -> K?
    ): Map<K, GroupPlacement> {
        if (array == null) return emptyMap()
        return (0 until array.length())
            .mapNotNull { array.optJSONObject(it) }
            .mapNotNull { entry -> keyOf(entry.optString(nameField))?.let { it to placementOf(entry) } }
            .toMap()
    }

    private fun placementOf(entry: JSONObject) = GroupPlacement(
        anchorX = entry.optDouble("x", 0.5).toFloat(),
        anchorY = entry.optDouble("y", 0.5).toFloat(),
        scale = entry.optDouble("scale", 1.0).toFloat(),
        disabled = entry.optBoolean("disabled", false)
    )
}
